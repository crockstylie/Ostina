package fr.antoinehory.ostinati.domain.playback

import fr.antoinehory.ostinati.domain.model.GraceType
import fr.antoinehory.ostinati.domain.model.PitchValue
import fr.antoinehory.ostinati.domain.model.ScoreDocument
import fr.antoinehory.ostinati.domain.model.ScoreEvent
import fr.antoinehory.ostinati.domain.model.ScorePart
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Post-processeur MIDI d'expression pur Kotlin (Lot 10.3).
 *
 * Transforme le flux SMF généré par Verovio `renderToMIDI()` **sans jamais déplacer** les
 * `NOTE_ON` des notes principales ni la durée totale du fichier MIDI (la synchronisation
 * `timemap`/curseur reste ainsi strictement bit-exacte) :
 * - **Articulations** (actif par défaut, désactivable via Préférences) :
 *   - `staccato` → gate `50%` borné `[40..180 ms]`
 *   - `staccatissimo` → gate `30%` borné `[30..110 ms]`
 *   - `strong-accent` (marcato) → gate `75%` + vélocité `+28`
 *   - `accent` → vélocité `+20`
 *   - `tenuto` → gate `98%`
 * - **Ornements brefs (`grace32`/`grace16`/`grace8`/`acciaccatura`)** :
 *   - Recale la petite note immédiatement avant la note du thème avec une durée quasi fixe
 *     `~30 ms` (compensée face à `tempoRatio`), gestion propre du bord mesure 1 tick 0.
 *
 * Zéro dépendance Android — 100 % testable sur JVM.
 */
object MidiExpressionProcessor {

    const val DEFAULT_GRACE_DURATION_MS = 30.0
    const val STACCATO_GATE_RATIO = 0.50
    const val STACCATO_MIN_MS = 40.0
    const val STACCATO_MAX_MS = 180.0
    const val STACCATISSIMO_GATE_RATIO = 0.30
    const val STACCATISSIMO_MIN_MS = 30.0
    const val STACCATISSIMO_MAX_MS = 110.0
    const val MARCATO_GATE_RATIO = 0.75
    const val MARCATO_VELOCITY_BOOST = 28
    const val ACCENT_VELOCITY_BOOST = 20
    const val TENUTO_GATE_RATIO = 0.98

    data class Options(
        val articulationsEnabled: Boolean = true,
        val ornamentsEnabled: Boolean = true,
        val tempoRatio: Float = 1.0f,
        val graceDurationMs: Double = DEFAULT_GRACE_DURATION_MS
    )

    internal data class NoteExpression(
        val absTick: Long,
        val midiPitch: Int,
        val articulations: Set<String>,
        val isShortGrace: Boolean,
        val graceGroupSize: Int = 1,
        val graceIndexInGroup: Int = 0
    )

    private class RawSmfEvent(
        var absTick: Long,
        val orderIndex: Int,
        val kind: Kind,
        val status: Int = 0,
        val data1: Int = 0,
        var data2: Int = 0,
        val metaType: Int = 0,
        val payload: ByteArray = EMPTY_BYTES
    ) {
        enum class Kind { CHANNEL, META, SYSEX }

        val isNoteOn: Boolean get() = kind == Kind.CHANNEL && (status and 0xF0) == 0x90 && data2 > 0
        val isNoteOff: Boolean
            get() = kind == Kind.CHANNEL && (
                (status and 0xF0) == 0x80 ||
                    ((status and 0xF0) == 0x90 && data2 == 0)
                )
        val channel: Int get() = status and 0x0F
    }

    private data class TempoSegment(val startTick: Long, val usPerQuarter: Long)

    private data class NotePair(
        val onEvent: RawSmfEvent,
        val offEvent: RawSmfEvent,
        val pitch: Int,
        val channel: Int
    )

    private val EMPTY_BYTES = ByteArray(0)

    /**
     * Applique le post-traitement d'expression sur [midiBytes] à partir de [document].
     * Retourne [midiBytes] inchangé en cas d'entrée vide, invalide ou si aucune option n'est active.
     */
    fun process(
        midiBytes: ByteArray,
        document: ScoreDocument?,
        options: Options = Options()
    ): ByteArray {
        if (document == null || midiBytes.size < 14) return midiBytes
        if (!options.articulationsEnabled && !options.ornamentsEnabled) return midiBytes
        if (document.parts.isEmpty()) return midiBytes

        val smf = parseSmf(midiBytes) ?: return midiBytes
        if (smf.tracks.isEmpty() || smf.division <= 0) return midiBytes

        val tempoSegments = buildTempoSegments(smf.tracks)
        val partExpressions = document.parts.map { extractPartExpressions(it, smf.division) }
        val totalMaxTick = smf.tracks.maxOfOrNull { tr -> tr.maxOfOrNull { it.absTick } ?: 0L } ?: 0L

        // Détermine quelles pistes SMF contiennent des notes
        val musicalTrackIndices = smf.tracks.indices.filter { idx ->
            smf.tracks[idx].any { it.isNoteOn }
        }
        if (musicalTrackIndices.isEmpty()) return midiBytes

        var anyModified = false
        val safeTempoRatio = options.tempoRatio.coerceIn(0.25f, 2.0f).toDouble()
        val effectiveGraceMs = (options.graceDurationMs * safeTempoRatio).coerceIn(18.0, 90.0)

        musicalTrackIndices.forEachIndexed { musicPos, trackIdx ->
            val exprs = partExpressions.getOrNull(musicPos) ?: return@forEachIndexed
            if (exprs.isEmpty()) return@forEachIndexed

            val trackEvents = smf.tracks[trackIdx]
            val pairs = pairNotes(trackEvents)
            if (pairs.isEmpty()) return@forEachIndexed

            val modified = applyExpressionsToTrack(
                pairs = pairs,
                expressions = exprs,
                tempoSegments = tempoSegments,
                division = smf.division,
                options = options,
                effectiveGraceMs = effectiveGraceMs,
                totalMaxTick = totalMaxTick
            )
            if (modified) {
                anyModified = true
                // Trie de façon stable en gardant END_OF_TRACK en dernier
                trackEvents.sortWith(compareBy<RawSmfEvent>(
                    { if (it.kind == RawSmfEvent.Kind.META && it.metaType == 0x2F) Long.MAX_VALUE else it.absTick },
                    { eventSortPriority(it) },
                    { it.orderIndex }
                ))
            }
        }

        if (!anyModified) return midiBytes
        return writeSmf(smf)
    }

    private fun applyExpressionsToTrack(
        pairs: List<NotePair>,
        expressions: List<NoteExpression>,
        tempoSegments: List<TempoSegment>,
        division: Int,
        options: Options,
        effectiveGraceMs: Double,
        totalMaxTick: Long
    ): Boolean {
        var modified = false
        val tickTol = (division / 8).coerceAtLeast(30).toLong()

        // 1. Articulations (raccourcissement NOTE_OFF & accent vélocité) — NOTE_ON inchangé
        if (options.articulationsEnabled) {
            val artExprs = expressions.filter { !it.isShortGrace && it.articulations.isNotEmpty() }
            if (artExprs.isNotEmpty()) {
                val usedPairs = BooleanArray(pairs.size)
                for (expr in artExprs) {
                    val pIdx = findMatchingPairIndex(pairs, usedPairs, expr.absTick, expr.midiPitch, tickTol)
                        ?: continue
                    usedPairs[pIdx] = true
                    val pair = pairs[pIdx]
                    val startTick = pair.onEvent.absTick
                    val endTick = pair.offEvent.absTick
                    val durTicks = (endTick - startTick).coerceAtLeast(1L)
                    val usPerQ = tempoAt(tempoSegments, startTick)
                    val msPerTick = usPerQ.toDouble() / (1000.0 * division.toDouble())
                    val durMs = durTicks.toDouble() * msPerTick

                    // Vélocité (accent / marcato)
                    val velocityDelta = when {
                        "strong-accent" in expr.articulations -> MARCATO_VELOCITY_BOOST
                        "accent" in expr.articulations -> ACCENT_VELOCITY_BOOST
                        else -> 0
                    }
                    if (velocityDelta != 0) {
                        val nextVel = (pair.onEvent.data2 + velocityDelta).coerceIn(1, 127)
                        if (nextVel != pair.onEvent.data2) {
                            pair.onEvent.absTick = startTick // invariant explicite
                            pair.onEvent.data2 = nextVel
                            modified = true
                        }
                    }

                    // Durée (staccatissimo / staccato / marcato / tenuto)
                    val targetMs: Double? = when {
                        "staccatissimo" in expr.articulations ->
                            min(durMs, (durMs * STACCATISSIMO_GATE_RATIO).coerceIn(STACCATISSIMO_MIN_MS, STACCATISSIMO_MAX_MS))
                        "staccato" in expr.articulations ->
                            min(durMs, (durMs * STACCATO_GATE_RATIO).coerceIn(STACCATO_MIN_MS, STACCATO_MAX_MS))
                        "strong-accent" in expr.articulations ->
                            min(durMs, max(35.0, durMs * MARCATO_GATE_RATIO))
                        "tenuto" in expr.articulations ->
                            min(durMs, durMs * TENUTO_GATE_RATIO)
                        else -> null
                    }
                    if (targetMs != null) {
                        val targetTicks = (targetMs / msPerTick).roundToInt().toLong().coerceIn(1L, durTicks)
                        val newOffTick = (startTick + targetTicks).coerceAtMost(max(startTick + 1L, totalMaxTick))
                        if (newOffTick < endTick) {
                            pair.offEvent.absTick = newOffTick
                            modified = true
                        }
                    }
                }
            }
        }

        // 2. Ornements brefs avant le temps (`grace32`/`grace16`/`grace8`/`acciaccatura`)
        if (options.ornamentsEnabled) {
            val graceExprs = expressions.filter { it.isShortGrace }
            if (graceExprs.isNotEmpty()) {
                val usedPairs = BooleanArray(pairs.size)
                for (expr in graceExprs) {
                    val pIdx = findMatchingPairIndex(pairs, usedPairs, expr.absTick, expr.midiPitch, tickTol)
                        ?: continue
                    usedPairs[pIdx] = true
                    val pair = pairs[pIdx]
                    val anchorTick = expr.absTick
                    val usPerQ = tempoAt(tempoSegments, anchorTick)
                    val msPerTick = usPerQ.toDouble() / (1000.0 * division.toDouble())
                    val graceTicks = (effectiveGraceMs / msPerTick).roundToInt().toLong().coerceAtLeast(1L)

                    val reverseIdx = (expr.graceGroupSize - expr.graceIndexInGroup).coerceAtLeast(1)
                    val desiredStart = anchorTick - (graceTicks * reverseIdx)
                    val newStartTick = desiredStart.coerceAtLeast(0L)
                    val newEndTick = if (desiredStart >= 0L) {
                        (newStartTick + graceTicks).coerceAtLeast(newStartTick + 1L)
                    } else {
                        // Cas bord mesure 1 tick 0 : mini-attaque immédiate sans retarder le temps suivant
                        (newStartTick + min(graceTicks, (division / 16).coerceAtLeast(8).toLong()))
                            .coerceAtLeast(newStartTick + 1L)
                    }
                    if (pair.onEvent.absTick != newStartTick || pair.offEvent.absTick != newEndTick) {
                        pair.onEvent.absTick = newStartTick
                        pair.offEvent.absTick = newEndTick
                        modified = true
                    }
                }
            }
        }

        return modified
    }

    private fun findMatchingPairIndex(
        pairs: List<NotePair>,
        used: BooleanArray,
        targetTick: Long,
        midiPitch: Int,
        tickTolerance: Long
    ): Int? {
        var bestIdx: Int? = null
        var bestDist = Long.MAX_VALUE
        for (i in pairs.indices) {
            if (used[i]) continue
            val pair = pairs[i]
            if (pair.pitch != midiPitch) continue
            val dist = abs(pair.onEvent.absTick - targetTick)
            if (dist <= tickTolerance && dist < bestDist) {
                bestDist = dist
                bestIdx = i
            }
        }
        return bestIdx
    }

    private fun pairNotes(events: List<RawSmfEvent>): List<NotePair> {
        val active = HashMap<Int, ArrayDeque<RawSmfEvent>>()
        val pairs = mutableListOf<NotePair>()
        for (ev in events) {
            val key = (ev.channel shl 8) or (ev.data1 and 0x7F)
            if (ev.isNoteOn) {
                active.getOrPut(key) { ArrayDeque() }.addLast(ev)
            } else if (ev.isNoteOff) {
                val q = active[key]
                val on = q?.removeFirstOrNull()
                if (on != null) {
                    pairs += NotePair(
                        onEvent = on,
                        offEvent = ev,
                        pitch = ev.data1 and 0x7F,
                        channel = ev.channel
                    )
                }
            }
        }
        return pairs
    }

    internal fun extractPartExpressions(part: ScorePart, smfDivision: Int): List<NoteExpression> {
        val result = mutableListOf<NoteExpression>()
        var measureStartTick = 0L
        for (measure in part.measures) {
            val scoreDiv = measure.divisions.coerceAtLeast(1)
            val scale = smfDivision.toDouble() / scoreDiv.toDouble()
            var maxVoiceTicks = 0L

            for ((_, events) in measure.voices) {
                var cursorTicks = 0L
                val pendingShortGraces = mutableListOf<ScoreEvent.NoteGroup>()

                for (ev in events) {
                    when (ev) {
                        is ScoreEvent.NoteGroup -> {
                            val isShortGrace = ev.graceType == GraceType.ACCIACCATURA ||
                                ev.graceType == GraceType.GRACE_SHORT
                            if (ev.graceType != null) {
                                if (isShortGrace) {
                                    pendingShortGraces += ev
                                }
                            } else {
                                val absSmfTick = (measureStartTick + (cursorTicks * scale).roundToInt().toLong())
                                if (pendingShortGraces.isNotEmpty()) {
                                    val gSize = pendingShortGraces.size
                                    pendingShortGraces.forEachIndexed { gIdx, gEv ->
                                        for (note in gEv.notes) {
                                            val midi = note.unpitched?.midiUnpitched?.minus(1)
                                                ?: pitchToMidi(note.pitch)
                                            result += NoteExpression(
                                                absTick = absSmfTick,
                                                midiPitch = midi.coerceIn(0, 127),
                                                articulations = emptySet(),
                                                isShortGrace = true,
                                                graceGroupSize = gSize,
                                                graceIndexInGroup = gIdx
                                            )
                                        }
                                    }
                                    pendingShortGraces.clear()
                                }
                                if (ev.articulations.isNotEmpty()) {
                                    val artSet = ev.articulations.map { it.lowercase() }.toSet()
                                    for (note in ev.notes) {
                                        if (note.tieStop) continue
                                        val midi = note.unpitched?.midiUnpitched?.minus(1)
                                            ?: pitchToMidi(note.pitch)
                                        result += NoteExpression(
                                            absTick = absSmfTick,
                                            midiPitch = midi.coerceIn(0, 127),
                                            articulations = artSet,
                                            isShortGrace = false
                                        )
                                    }
                                }
                                cursorTicks += ev.durationTicks.coerceAtLeast(0).toLong()
                            }
                        }
                        is ScoreEvent.Rest -> {
                            pendingShortGraces.clear()
                            cursorTicks += ev.durationTicks.coerceAtLeast(0).toLong()
                        }
                    }
                }
                val scaledVoice = (cursorTicks * scale).roundToInt().toLong()
                if (scaledVoice > maxVoiceTicks) maxVoiceTicks = scaledVoice
            }
            measureStartTick += maxVoiceTicks
        }
        return result
    }

    private fun pitchToMidi(p: PitchValue): Int {
        val base = when (p.step.uppercaseChar()) {
            'C' -> 0
            'D' -> 2
            'E' -> 4
            'F' -> 5
            'G' -> 7
            'A' -> 9
            'B' -> 11
            else -> 0
        }
        return (p.octave + 1) * 12 + base + p.alter
    }

    private fun eventSortPriority(ev: RawSmfEvent): Int = when {
        ev.kind == RawSmfEvent.Kind.META && ev.metaType == 0x51 -> 0
        ev.kind == RawSmfEvent.Kind.META && ev.metaType == 0x2F -> 4
        ev.isNoteOff -> 1
        ev.isNoteOn -> 3
        else -> 2
    }

    private fun buildTempoSegments(tracks: List<MutableList<RawSmfEvent>>): List<TempoSegment> {
        val raw = mutableListOf<TempoSegment>()
        for (tr in tracks) {
            for (ev in tr) {
                if (ev.kind == RawSmfEvent.Kind.META && ev.metaType == 0x51 && ev.payload.size == 3) {
                    val us = ((ev.payload[0].toInt() and 0xFF) shl 16) or
                        ((ev.payload[1].toInt() and 0xFF) shl 8) or
                        (ev.payload[2].toInt() and 0xFF)
                    if (us > 0) {
                        raw += TempoSegment(ev.absTick, us.toLong())
                    }
                }
            }
        }
        if (raw.isEmpty()) return listOf(TempoSegment(0L, 500_000L))
        raw.sortBy { it.startTick }
        return raw
    }

    private fun tempoAt(segments: List<TempoSegment>, tick: Long): Long {
        var current = 500_000L
        for (seg in segments) {
            if (seg.startTick <= tick) {
                current = seg.usPerQuarter
            } else break
        }
        return current
    }

    private class ParsedSmf(
        val format: Int,
        val division: Int,
        val tracks: List<MutableList<RawSmfEvent>>
    )

    private fun parseSmf(data: ByteArray): ParsedSmf? {
        if (data.size < 14) return null
        if (data[0] != 'M'.code.toByte() || data[1] != 'T'.code.toByte() ||
            data[2] != 'h'.code.toByte() || data[3] != 'd'.code.toByte()
        ) return null

        val headerLen = readBe32(data, 4)
        if (headerLen < 6 || 8 + headerLen > data.size) return null
        val format = readBe16(data, 8)
        val numTracks = readBe16(data, 10)
        val division = readBe16(data, 12)
        if (format > 2 || numTracks <= 0 || (division and 0x8000) != 0 || division == 0) return null

        val tracks = mutableListOf<MutableList<RawSmfEvent>>()
        var offset = 8 + headerLen

        var parsedTrackCount = 0
        while (parsedTrackCount < numTracks) {
            if (offset + 8 > data.size) break
            parsedTrackCount++
            if (data[offset] != 'M'.code.toByte() || data[offset + 1] != 'T'.code.toByte() ||
                data[offset + 2] != 'r'.code.toByte() || data[offset + 3] != 'k'.code.toByte()
            ) break
            val trackLen = readBe32(data, offset + 4)
            offset += 8
            if (trackLen < 0 || offset + trackLen > data.size) break

            val events = mutableListOf<RawSmfEvent>()
            var cur = offset
            val end = offset + trackLen
            offset = end

            var absTick = 0L
            var runningStatus = 0
            var orderIdx = 0

            while (cur < end) {
                val deltaRes = readVlq(data, cur, end) ?: break
                absTick += deltaRes.first
                cur = deltaRes.second
                if (cur >= end) break

                var status = data[cur].toInt() and 0xFF
                if ((status and 0x80) != 0) {
                    cur++
                    if (status < 0xF0) runningStatus = status
                } else {
                    if ((runningStatus and 0x80) == 0) break
                    status = runningStatus
                }

                when (status) {
                    0xF0, 0xF7 -> {
                        val lenRes = readVlq(data, cur, end) ?: break
                        val len = lenRes.first.toInt()
                        cur = lenRes.second
                        if (cur + len > end) break
                        val payload = data.copyOfRange(cur, cur + len)
                        cur += len
                        events += RawSmfEvent(
                            absTick = absTick,
                            orderIndex = orderIdx++,
                            kind = RawSmfEvent.Kind.SYSEX,
                            status = status,
                            payload = payload
                        )
                    }
                    0xFF -> {
                        if (cur >= end) break
                        val metaType = data[cur++].toInt() and 0xFF
                        val lenRes = readVlq(data, cur, end) ?: break
                        val len = lenRes.first.toInt()
                        cur = lenRes.second
                        if (cur + len > end) break
                        val payload = data.copyOfRange(cur, cur + len)
                        cur += len
                        events += RawSmfEvent(
                            absTick = absTick,
                            orderIndex = orderIdx++,
                            kind = RawSmfEvent.Kind.META,
                            metaType = metaType,
                            payload = payload
                        )
                        if (metaType == 0x2F) break
                    }
                    else -> {
                        val msgType = status and 0xF0
                        if (cur >= end) break
                        val d1 = data[cur++].toInt() and 0x7F
                        val d2 = when (msgType) {
                            0xC0, 0xD0 -> 0
                            else -> {
                                if (cur >= end) break
                                data[cur++].toInt() and 0x7F
                            }
                        }
                        events += RawSmfEvent(
                            absTick = absTick,
                            orderIndex = orderIdx++,
                            kind = RawSmfEvent.Kind.CHANNEL,
                            status = status,
                            data1 = d1,
                            data2 = d2
                        )
                    }
                }
            }
            tracks += events
        }

        return ParsedSmf(format, division, tracks)
    }

    private fun writeSmf(smf: ParsedSmf): ByteArray {
        val out = ByteArrayOutputStream()
        // Header MThd
        out.write(byteArrayOf('M'.code.toByte(), 'T'.code.toByte(), 'h'.code.toByte(), 'd'.code.toByte()))
        writeBe32(out, 6)
        writeBe16(out, smf.format)
        writeBe16(out, smf.tracks.size)
        writeBe16(out, smf.division)

        for (events in smf.tracks) {
            val trOut = ByteArrayOutputStream()
            var lastTick = 0L
            for (ev in events) {
                val delta = (ev.absTick - lastTick).coerceAtLeast(0L)
                lastTick = max(lastTick, ev.absTick)
                writeVlq(trOut, delta)
                when (ev.kind) {
                    RawSmfEvent.Kind.META -> {
                        trOut.write(0xFF)
                        trOut.write(ev.metaType and 0xFF)
                        writeVlq(trOut, ev.payload.size.toLong())
                        trOut.write(ev.payload)
                    }
                    RawSmfEvent.Kind.SYSEX -> {
                        trOut.write(ev.status and 0xFF)
                        writeVlq(trOut, ev.payload.size.toLong())
                        trOut.write(ev.payload)
                    }
                    RawSmfEvent.Kind.CHANNEL -> {
                        trOut.write(ev.status and 0xFF)
                        trOut.write(ev.data1 and 0x7F)
                        val msgType = ev.status and 0xF0
                        if (msgType != 0xC0 && msgType != 0xD0) {
                            trOut.write(ev.data2 and 0x7F)
                        }
                    }
                }
            }
            val trackBytes = trOut.toByteArray()
            out.write(byteArrayOf('M'.code.toByte(), 'T'.code.toByte(), 'r'.code.toByte(), 'k'.code.toByte()))
            writeBe32(out, trackBytes.size)
            out.write(trackBytes)
        }
        return out.toByteArray()
    }

    private fun readBe16(d: ByteArray, o: Int): Int =
        ((d[o].toInt() and 0xFF) shl 8) or (d[o + 1].toInt() and 0xFF)

    private fun readBe32(d: ByteArray, o: Int): Int =
        ((d[o].toInt() and 0xFF) shl 24) or
            ((d[o + 1].toInt() and 0xFF) shl 16) or
            ((d[o + 2].toInt() and 0xFF) shl 8) or
            (d[o + 3].toInt() and 0xFF)

    private fun readVlq(d: ByteArray, start: Int, end: Int): Pair<Long, Int>? {
        var cur = start
        var value = 0L
        repeat(4) {
            if (cur >= end) return null
            val b = d[cur++].toInt() and 0xFF
            value = (value shl 7) or (b and 0x7F).toLong()
            if ((b and 0x80) == 0) return value to cur
        }
        return null
    }

    private fun writeBe16(out: ByteArrayOutputStream, v: Int) {
        out.write((v shr 8) and 0xFF)
        out.write(v and 0xFF)
    }

    private fun writeBe32(out: ByteArrayOutputStream, v: Int) {
        out.write((v shr 24) and 0xFF)
        out.write((v shr 16) and 0xFF)
        out.write((v shr 8) and 0xFF)
        out.write(v and 0xFF)
    }

    private fun writeVlq(out: ByteArrayOutputStream, v: Long) {
        var value = v.coerceAtLeast(0L)
        val buf = IntArray(4)
        var count = 0
        buf[count++] = (value and 0x7F).toInt()
        value = value shr 7
        while (value > 0 && count < 4) {
            buf[count++] = ((value and 0x7F).toInt()) or 0x80
            value = value shr 7
        }
        for (i in count - 1 downTo 0) {
            out.write(buf[i])
        }
    }
}
