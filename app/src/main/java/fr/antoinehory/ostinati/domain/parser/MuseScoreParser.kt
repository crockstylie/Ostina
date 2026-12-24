package fr.antoinehory.ostinati.domain.parser

import fr.antoinehory.ostinati.domain.model.DrumInstrumentSpec
import fr.antoinehory.ostinati.domain.model.GraceType
import fr.antoinehory.ostinati.domain.model.ImportWarning
import fr.antoinehory.ostinati.domain.model.MeasureDirection
import fr.antoinehory.ostinati.domain.model.PitchValue
import fr.antoinehory.ostinati.domain.model.ScoreDocument
import fr.antoinehory.ostinati.domain.model.ScoreEvent
import fr.antoinehory.ostinati.domain.model.ScoreFormat
import fr.antoinehory.ostinati.domain.model.ScoreMeasure
import fr.antoinehory.ostinati.domain.model.ScoreNote
import fr.antoinehory.ostinati.domain.model.ScorePart
import fr.antoinehory.ostinati.domain.model.ScoreTrackInfo
import fr.antoinehory.ostinati.domain.model.SlurMark
import fr.antoinehory.ostinati.domain.model.TupletInfo
import fr.antoinehory.ostinati.domain.model.TupletMark
import fr.antoinehory.ostinati.domain.model.UnpitchedSpec
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToInt

/**
 * Convertisseur MuseScore 3 & 4 (`.mscx` XML) en [ScoreDocument] Kotlin pur.
 * Gère `DIVISIONS = 480` (32nd, 64th, pointées, triolets/quintolets), la table officielle TPC
 * (enharmonie), le multi-portées par `<Part>`, le fallback titre/compositeur `<VBox>`,
 * les liaisons `<Spanner type="Tie">`, le tempo noires/sec, les silences de mesure,
 * le saut du canal 10 (percussions), les reprises et repères `RehearsalMark`.
 */
object MuseScoreParser {

    /** 480 ticks = 1 noire : exact pour 32nd (60), 64th (30), pointées, triolets et quintolets. */
    const val DIVISIONS = 480

    fun parseMscx(xml: String, sourceFormat: ScoreFormat = ScoreFormat.MSCX): ScoreDocument {
        val cleanXml = xml.trimStart('\uFEFF')
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
        val builder = factory.newDocumentBuilder().apply {
            setEntityResolver { _, _ -> InputSource(StringReader("")) }
        }
        val doc = builder.parse(InputSource(StringReader(cleanXml)))
        val root = doc.documentElement
        val warnings = mutableListOf<ImportWarning>()

        val scoreElem = root.firstChildElement("Score") ?: root
        val metaTags = scoreElem.childElements("metaTag").associate {
            it.getAttribute("name") to (it.textContent?.trim().orEmpty())
        }
        val staffElements = scoreElem.childElements("Staff")
        val vboxText = extractVBoxMetadata(staffElements.firstOrNull())

        val title = metaTags["workTitle"].orEmpty()
            .ifBlank { vboxText.first }
            .ifBlank { "Untitled Score" }
        val composer = metaTags["composer"].orEmpty()
            .ifBlank { vboxText.second }

        val partsMeta = parsePartsMeta(scoreElem)

        var refTimeByMeasure: List<Triple<Int?, Int?, Int?>> = emptyList()

        val parts = staffElements.mapIndexed { idx, staffElem ->
            val staffId = staffElem.getAttribute("id").ifBlank { "${idx + 1}" }
            val meta = partsMeta[staffId] ?: ScoreTrackInfo(
                partId = "P$staffId",
                name = "Staff $staffId"
            )
            var currentBeats = 4
            var currentBeatType = 4

            val rawMeasures = staffElem.childElements("Measure")
            val pendingVoltaStops = mutableMapOf<Int, Pair<String, String>>() // endIdx -> (number, stopType)
            val openSlurNumbers = mutableSetOf<Int>()
            val openTieIds = mutableSetOf<String>()
            val measures = rawMeasures.mapIndexed { mIdx, mElem ->
                val refMeasure = if (idx > 0) refTimeByMeasure.getOrNull(mIdx) else null
                parseMeasure(
                    mElem = mElem,
                    measureNumber = mIdx + 1,
                    trackMeta = meta,
                    currentBeats = currentBeats,
                    currentBeatType = currentBeatType,
                    refTimeBeats = refMeasure?.first,
                    refTimeBeatType = refMeasure?.second,
                    refActualDurationTicks = refMeasure?.third,
                    pendingVoltaStops = pendingVoltaStops,
                    totalMeasures = rawMeasures.size,
                    openSlurNumbers = openSlurNumbers,
                    openTieIds = openTieIds
                ).also { parsed ->
                    (parsed.timeBeats ?: refMeasure?.first)?.let { currentBeats = it }
                    (parsed.timeBeatType ?: refMeasure?.second)?.let { currentBeatType = it }
                }
            }
            if (idx == 0) {
                refTimeByMeasure = measures.map { m ->
                    Triple(m.timeBeats, m.timeBeatType, m.actualDurationTicks)
                }
            }
            val measuresWithStops = measures.mapIndexed { mIdx, m ->
                val stop = pendingVoltaStops[mIdx]
                if (stop != null && m.endingStopType == null) {
                    m.copy(endingStopType = stop.second)
                } else {
                    m
                }
            }
            ScorePart(info = meta, measures = measuresWithStops)
        }

        // Propage les barres de reprise / voltas / bar-style depuis Staff 1 vers les autres parties si absents
        val firstMeasures = parts.firstOrNull()?.measures.orEmpty()
        val propagatedParts = if (parts.size > 1 && firstMeasures.isNotEmpty()) {
            parts.mapIndexed { pIdx, part ->
                if (pIdx == 0) part else part.copy(
                    measures = part.measures.mapIndexed { mIdx, m ->
                        val ref = firstMeasures.getOrNull(mIdx) ?: return@mapIndexed m
                        m.copy(
                            startRepeat = m.startRepeat || ref.startRepeat,
                            endRepeat = m.endRepeat || ref.endRepeat,
                            endingStartNumber = m.endingStartNumber ?: ref.endingStartNumber,
                            endingStopType = m.endingStopType ?: ref.endingStopType,
                            endingText = m.endingText ?: ref.endingText,
                            barStyleRight = m.barStyleRight ?: ref.barStyleRight
                        )
                    }
                )
            }
        } else {
            parts
        }

        val sanitizedParts = sanitizeTies(propagatedParts, warnings)

        val defaultTempo = sanitizedParts.asSequence()
            .flatMap { it.measures.asSequence() }
            .mapNotNull { it.tempoBpm }
            .firstOrNull() ?: 120

        val sections = MusicXmlParser.buildSections(sanitizedParts.firstOrNull()?.measures.orEmpty())

        if (sanitizedParts.isEmpty()) {
            warnings += ImportWarning("EMPTY_STAVES", "No staves found in MuseScore file.")
        }

        return ScoreDocument(
            title = title,
            composer = composer,
            sourceFormat = sourceFormat,
            defaultTempoBpm = defaultTempo,
            parts = sanitizedParts,
            sections = sections,
            warnings = warnings
        )
    }

    /**
     * Lot 10.2 : Nettoie par partie et par voix les liaisons de prolongation (`tieStart`/`tieStop`)
     * non contiguës ou orphelines héritées de MuseScore (sauts sur silence ou sur une autre hauteur,
     * croisements multi-mesures) sans jamais supprimer de notes.
     */
    internal fun sanitizeTies(
        parts: List<ScorePart>,
        warnings: MutableList<ImportWarning>
    ): List<ScorePart> {
        var removedCount = 0
        val sanitized = parts.map { part ->
            val voiceIds = part.measures.flatMap { it.voices.keys }.distinct().sorted()
            if (voiceIds.isEmpty()) return@map part

            // Index linéaire mutable des événements non-grace par voix (part, voice)
            data class EventLoc(val mIdx: Int, val eIdx: Int, val absTick: Int, val event: ScoreEvent)

            val updatedMeasures = part.measures.map { m ->
                m.copy(voices = m.voices.mapValues { (_, list) -> list.toMutableList() })
            }

            for (voiceId in voiceIds) {
                val timeline = mutableListOf<EventLoc>()
                var measureStartTick = 0
                updatedMeasures.forEachIndexed { mIdx, measure ->
                    val events = measure.voices[voiceId].orEmpty()
                    var tickInMeasure = 0
                    events.forEachIndexed { eIdx, ev ->
                        val isGrace = ev is ScoreEvent.NoteGroup && ev.graceType != null
                        if (!isGrace) {
                            timeline += EventLoc(mIdx, eIdx, measureStartTick + tickInMeasure, ev)
                            tickInMeasure += ev.durationTicks.coerceAtLeast(0)
                        }
                    }
                    val expectedMeasureTicks = measure.actualDurationTicks
                        ?: ((measure.timeBeats ?: 4) * (DIVISIONS * 4) / (measure.timeBeatType ?: 4).coerceAtLeast(1))
                    measureStartTick += maxOf(tickInMeasure, expectedMeasureTicks)
                }

                // Vérifie chaque paire d'événements consécutifs dans la voix
                val newStartFlags = Array(timeline.size) { BooleanArray(0) }
                val newStopFlags = Array(timeline.size) { BooleanArray(0) }
                for (i in timeline.indices) {
                    val ev = timeline[i].event
                    if (ev is ScoreEvent.NoteGroup) {
                        newStartFlags[i] = BooleanArray(ev.notes.size) { false }
                        newStopFlags[i] = BooleanArray(ev.notes.size) { false }
                    }
                }

                for (i in timeline.indices) {
                    val curLoc = timeline[i]
                    val curEv = curLoc.event as? ScoreEvent.NoteGroup ?: continue
                    val nextLoc = timeline.getOrNull(i + 1)
                    val nextEv = nextLoc?.event as? ScoreEvent.NoteGroup
                    val isAdjacent = nextLoc != null &&
                        nextEv != null &&
                        (curLoc.absTick + curEv.durationTicks.coerceAtLeast(0)) == nextLoc.absTick

                    curEv.notes.forEachIndexed { nIdx, note ->
                        if (note.tieStart) {
                            if (isAdjacent && nextEv != null) {
                                val srcMidi = pitchToMidi(note.pitch)
                                val matchingNextIdx = nextEv.notes.indexOfFirst { nextNote ->
                                    pitchToMidi(nextNote.pitch) == srcMidi && nextNote.tieStop
                                }
                                if (matchingNextIdx >= 0) {
                                    newStartFlags[i][nIdx] = true
                                    newStopFlags[i + 1][matchingNextIdx] = true
                                } else {
                                    removedCount++
                                }
                            } else {
                                removedCount++
                            }
                        }
                    }
                }

                // Compte les tieStop orphelins qui n'ont pas été validés par un tieStart précédent
                for (i in timeline.indices) {
                    val ev = timeline[i].event as? ScoreEvent.NoteGroup ?: continue
                    ev.notes.forEachIndexed { nIdx, note ->
                        if (note.tieStop && !newStopFlags[i][nIdx]) {
                            removedCount++
                        }
                    }
                }

                // Réinjecte uniquement les flags validés
                for (i in timeline.indices) {
                    val loc = timeline[i]
                    val ev = loc.event as? ScoreEvent.NoteGroup ?: continue
                    var changed = false
                    val newNotes = ev.notes.mapIndexed { nIdx, note ->
                        val s = newStartFlags[i][nIdx]
                        val e = newStopFlags[i][nIdx]
                        if (s != note.tieStart || e != note.tieStop) {
                            changed = true
                            note.copy(tieStart = s, tieStop = e)
                        } else note
                    }
                    if (changed) {
                        val list = updatedMeasures[loc.mIdx].voices[voiceId] as MutableList<ScoreEvent>
                        list[loc.eIdx] = ev.copy(notes = newNotes)
                    }
                }
            }

            part.copy(measures = updatedMeasures)
        }

        if (removedCount > 0) {
            warnings += ImportWarning(
                code = "SANITIZED_TIES",
                message = "Cleaned $removedCount non-contiguous or orphan tie(s) to preserve notes."
            )
        }
        return sanitized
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

    /** Fallback MuseScore 4 : lit titre/compositeur depuis `<VBox><Text>` si `metaTag` est vide. */
    private fun extractVBoxMetadata(firstStaff: Element?): Pair<String, String> {
        val vbox = firstStaff?.firstChildElement("VBox") ?: return "" to ""
        var title = ""
        var composer = ""
        for (textElem in vbox.childElements("Text")) {
            val style = textElem.firstChildText("style")?.trim()?.lowercase().orEmpty()
            val text = textElem.firstChildText("text")?.trim().orEmpty()
            if (text.isEmpty()) continue
            when (style) {
                "title" -> if (title.isEmpty()) title = text
                "composer" -> if (composer.isEmpty()) composer = text
            }
        }
        return title to composer
    }

    private fun parsePartsMeta(scoreElem: Element): Map<String, ScoreTrackInfo> {
        val result = linkedMapOf<String, ScoreTrackInfo>()
        var autoChannel = 1
        for (partElem in scoreElem.childElements("Part")) {
            val staffElems = partElem.childElements("Staff")
            val effectiveStaves = if (staffElems.isNotEmpty()) staffElems else listOf(null)
            val trackName = partElem.firstChildText("trackName")?.trim().orEmpty()
            val instrument = partElem.firstChildElement("Instrument")
            val longName = instrument?.firstChildText("longName")?.trim().orEmpty()
            val shortName = instrument?.firstChildText("shortName")?.trim().orEmpty()
            val instrumentId = instrument?.firstChildText("instrumentId")?.trim()?.takeIf { it.isNotEmpty() }
            val useDrumset = instrument?.firstChildText("useDrumset")?.trim() == "1"
            val channelElem = instrument?.firstChildElement("Channel")
            val program = channelElem?.firstChildElement("program")
                ?.getAttribute("value")?.toIntOrNull()?.coerceIn(0, 127) ?: 0
            val baseDisplayName = longName.ifBlank { trackName }

            effectiveStaves.forEachIndexed { staffIdx, staffElem ->
                val staffId = staffElem?.getAttribute("id").orEmpty().ifBlank { "${result.size + 1}" }
                val defaultClef = staffElem?.firstChildText("defaultClef")?.trim().orEmpty()
                val staffTypeElem = staffElem?.firstChildElement("StaffType")
                val staffTypeGroup = staffTypeElem?.getAttribute("group")?.trim()?.lowercase().orEmpty()
                val staffLines = staffTypeElem?.firstChildText("lines")?.toIntOrNull()?.coerceIn(1, 6) ?: 5
                val isPerc = useDrumset ||
                    defaultClef.equals("PERC", ignoreCase = true) ||
                    staffTypeGroup == "percussion"
                val (clefSign, clefLine, clefOctChange) = clefFromMuseScore(
                    code = defaultClef,
                    isPerc = isPerc,
                    secondaryPianoStaff = staffIdx > 0 && effectiveStaves.size == 2 && defaultClef.isEmpty()
                )
                val drumInstruments = if (isPerc && instrument != null) {
                    instrument.childElements("Drum").mapNotNull { drumElem ->
                        val pitch = drumElem.getAttribute("pitch").toIntOrNull() ?: return@mapNotNull null
                        val line = drumElem.firstChildText("line")?.toIntOrNull() ?: 4
                        val head = drumElem.firstChildText("head")?.trim().orEmpty().ifBlank { "normal" }
                        val stemDir = drumElem.firstChildText("stemDirection")?.trim().orEmpty().ifBlank { "auto" }
                        val name = drumElem.firstChildText("name")?.trim().orEmpty()
                            .ifBlank { DrumKitMapping.gmDrumName(pitch) }
                        val (dStep, dOct) = DrumKitMapping.lineToDisplayPosition(line, staffLines)
                        DrumInstrumentSpec(
                            midiPitch = pitch,
                            line = line,
                            head = head,
                            stemDirection = stemDir,
                            name = name,
                            displayStep = dStep,
                            displayOctave = dOct
                        )
                    }
                } else emptyList()

                val channel = if (isPerc) {
                    10
                } else {
                    val assigned = autoChannel.coerceIn(1, 16)
                    autoChannel++
                    if (autoChannel == 10) autoChannel = 11
                    if (autoChannel > 16) autoChannel = 1
                    assigned
                }
                val displayName = when {
                    baseDisplayName.isEmpty() -> "Staff $staffId"
                    effectiveStaves.size > 1 -> "$baseDisplayName (${staffIdx + 1})"
                    else -> baseDisplayName
                }
                val abbr = if (shortName.isNotBlank()) {
                    if (effectiveStaves.size > 1) "$shortName ${staffIdx + 1}" else shortName
                } else {
                    displayName
                }
                result[staffId] = ScoreTrackInfo(
                    partId = "P$staffId",
                    name = displayName,
                    shortName = abbr,
                    midiProgram = program,
                    midiChannel = channel,
                    clefSign = clefSign,
                    clefLine = clefLine,
                    clefOctaveChange = clefOctChange,
                    isPercussion = isPerc,
                    staffLines = staffLines,
                    // Dans MuseScore, <Note><pitch> et <tpc> sont déjà en son réel (concert pitch) :
                    // ne jamais émettre <transpose> par-dessus, sous peine de double transposition dans Verovio.
                    transposeChromatic = 0,
                    transposeDiatonic = 0,
                    drumInstruments = drumInstruments,
                    instrumentSoundId = instrumentId
                )
            }
        }
        return result
    }

    private fun clefFromMuseScore(
        code: String,
        isPerc: Boolean = false,
        secondaryPianoStaff: Boolean = false
    ): Triple<String, Int, Int> {
        if (isPerc) return Triple("percussion", 2, 0)
        return when (code.uppercase()) {
            "F" -> Triple("F", 4, 0)
            "F8VB", "F8V" -> Triple("F", 4, -1)
            "F8VA" -> Triple("F", 4, 1)
            "C3" -> Triple("C", 3, 0)
            "C4" -> Triple("C", 4, 0)
            "G8VB", "G8V" -> Triple("G", 2, -1)
            "G8VA" -> Triple("G", 2, 1)
            "PERC" -> Triple("percussion", 2, 0)
            "" -> if (secondaryPianoStaff) Triple("F", 4, 0) else Triple("G", 2, 0)
            else -> Triple("G", 2, 0)
        }
    }

    private fun parseMeasure(
        mElem: Element,
        measureNumber: Int,
        trackMeta: ScoreTrackInfo,
        currentBeats: Int,
        currentBeatType: Int,
        refTimeBeats: Int?,
        refTimeBeatType: Int?,
        refActualDurationTicks: Int?,
        pendingVoltaStops: MutableMap<Int, Pair<String, String>>,
        totalMeasures: Int,
        openSlurNumbers: MutableSet<Int>,
        openTieIds: MutableSet<String>
    ): ScoreMeasure {
        var keyFifths: Int? = null
        var timeBeats: Int? = null
        var timeBeatType: Int? = null
        var tempoBpm: Int? = null
        var clefSign: String? = null
        var clefLine: Int? = null
        var clefOctaveChange: Int? = null
        val actualDurationTicks = parseSignedFractionToTicks(mElem.getAttribute("len"))?.takeIf { it > 0 }
            ?: refActualDurationTicks
        val drumByPitch = trackMeta.drumInstruments.associateBy { it.midiPitch }
        var startRepeat = mElem.firstChildElement("startRepeat") != null
        var endRepeat = mElem.firstChildElement("endRepeat") != null
        var endingStartNumber: String? = null
        var endingStopType: String? = null
        var endingText: String? = null
        var barStyleRight: String? = null
        var rehearsalMark: String? = null
        val directions = mutableListOf<MeasureDirection>()
        val voices = linkedMapOf<Int, List<ScoreEvent>>()

        var voiceIdx = 1
        var node: Node? = mElem.firstChild
        while (node != null) {
            if (node is Element && node.tagName == "voice") {
                val events = mutableListOf<ScoreEvent>()
                val tupletStack = mutableListOf<Pair<TupletInfo, Boolean>>() // (info, startedEmitted)
                var pendingFermata = false
                var voiceTickCursor = 0
                var emittedTickCursor = 0
                var vNode: Node? = node.firstChild
                while (vNode != null) {
                    if (vNode is Element) {
                        when (vNode.tagName) {
                            "KeySig" -> {
                                // MuseScore 4 utilise <concertKey>, MuseScore 3 utilise <accidental>
                                val value = vNode.firstChildText("concertKey")?.toIntOrNull()
                                    ?: vNode.firstChildText("accidental")?.toIntOrNull()
                                if (value != null) keyFifths = value
                            }
                            "TimeSig" -> {
                                timeBeats = vNode.firstChildText("sigN")?.toIntOrNull()
                                timeBeatType = vNode.firstChildText("sigD")?.toIntOrNull()
                            }
                            "Tempo" -> {
                                // MuseScore exprime le tempo en noires par seconde (ex: 2.0 -> 120 BPM)
                                val qps = vNode.firstChildText("tempo")?.toDoubleOrNull()
                                if (qps != null && qps > 0.0) {
                                    tempoBpm = (qps * 60.0).roundToInt()
                                }
                            }
                            "RehearsalMark" -> {
                                val text = vNode.firstChildText("text")?.trim()
                                if (!text.isNullOrEmpty()) rehearsalMark = text
                            }
                            "Dynamic" -> {
                                val subtype = vNode.firstChildText("subtype")?.trim()?.lowercase()
                                if (!subtype.isNullOrEmpty() && subtype in VALID_MUSICXML_DYNAMICS) {
                                    directions += MeasureDirection(
                                        dynamic = subtype,
                                        beforeEventIndex = events.size
                                    )
                                }
                            }
                            "Jump" -> {
                                val text = vNode.firstChildText("text")?.trim().orEmpty()
                                val jumpTo = vNode.firstChildText("jumpTo")?.trim()?.lowercase().orEmpty()
                                val playUntil = vNode.firstChildText("playUntil")?.trim()?.lowercase().orEmpty()
                                val soundAttr = when {
                                    jumpTo.contains("start") || text.contains("D.C.", ignoreCase = true) -> "dacapo"
                                    jumpTo.contains("segno") || text.contains("D.S.", ignoreCase = true) -> "dalsegno"
                                    playUntil == "fine" -> "fine"
                                    else -> null
                                }
                                if (text.isNotEmpty() || soundAttr != null) {
                                    directions += MeasureDirection(
                                        jumpText = text.ifBlank {
                                            if (soundAttr == "dacapo") "D.C." else "D.S."
                                        },
                                        jumpSoundAttr = soundAttr,
                                        beforeEventIndex = events.size
                                    )
                                }
                            }
                            "Marker" -> {
                                val subtype = vNode.firstChildText("subtype")?.trim()?.lowercase().orEmpty()
                                val markerType = when {
                                    subtype.contains("segno") -> "segno"
                                    subtype.contains("coda") && subtype.contains("to") -> "tocoda"
                                    subtype.contains("coda") -> "coda"
                                    subtype == "fine" -> "fine"
                                    else -> null
                                }
                                if (markerType != null) {
                                    directions += MeasureDirection(
                                        markerType = markerType,
                                        beforeEventIndex = events.size
                                    )
                                }
                            }
                            "BarLine" -> {
                                when (vNode.firstChildText("subtype")?.trim()?.lowercase()) {
                                    "end" -> barStyleRight = "light-heavy"
                                    "double" -> barStyleRight = "light-light"
                                    "start-repeat" -> startRepeat = true
                                    "end-repeat" -> endRepeat = true
                                }
                            }
                            "Fermata" -> {
                                if (events.isNotEmpty()) {
                                    val last = events.removeAt(events.lastIndex)
                                    events += when (last) {
                                        is ScoreEvent.NoteGroup -> last.copy(hasFermata = true)
                                        is ScoreEvent.Rest -> last.copy(hasFermata = true)
                                    }
                                } else {
                                    pendingFermata = true
                                }
                            }
                            "Tuplet" -> {
                                val normal = vNode.firstChildText("normalNotes")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                val actual = vNode.firstChildText("actualNotes")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                val baseNote = vNode.firstChildText("baseNote")?.trim()?.takeIf { it.isNotEmpty() }
                                    ?.let { toMusicXmlNoteType(it) }
                                if (actual != normal) {
                                    tupletStack.add(TupletInfo(actual, normal, baseNote) to false)
                                }
                            }
                            "endTuplet" -> {
                                if (tupletStack.isNotEmpty()) {
                                    val closedNumber = tupletStack.size
                                    tupletStack.removeAt(tupletStack.lastIndex)
                                    if (events.isNotEmpty()) {
                                        val last = events.removeAt(events.lastIndex)
                                        val stopMark = TupletMark("stop", closedNumber)
                                        events += when (last) {
                                            is ScoreEvent.NoteGroup -> last.copy(tupletMarks = last.tupletMarks + stopMark)
                                            is ScoreEvent.Rest -> last.copy(tupletMarks = last.tupletMarks + stopMark)
                                        }
                                    }
                                }
                            }
                            "Clef" -> {
                                val clefCode = vNode.firstChildText("concertClefType")?.trim().orEmpty()
                                    .ifBlank { vNode.firstChildText("transposingClefType")?.trim().orEmpty() }
                                if (clefCode.isNotEmpty()) {
                                    val (s, l, oct) = clefFromMuseScore(clefCode, isPerc = trackMeta.isPercussion)
                                    clefSign = s
                                    clefLine = l
                                    clefOctaveChange = oct
                                }
                            }
                            "location" -> {
                                val fracTicks = parseSignedFractionToTicks(vNode.firstChildText("fractions"))
                                val absTicks = vNode.firstChildText("ticks")?.toIntOrNull()
                                val deltaTicks = fracTicks ?: absTicks
                                if (deltaTicks != null && deltaTicks != 0) {
                                    voiceTickCursor = (voiceTickCursor + deltaTicks).coerceAtLeast(0)
                                }
                            }
                            "Rest" -> {
                                if (voiceTickCursor > emittedTickCursor) {
                                    events += ScoreEvent.Rest(
                                        durationTicks = voiceTickCursor - emittedTickCursor,
                                        noteType = "quarter",
                                        isSpacer = true
                                    )
                                    emittedTickCursor = voiceTickCursor
                                }
                                val durType = vNode.firstChildText("durationType")?.trim().orEmpty().ifBlank { "quarter" }
                                val dots = vNode.firstChildText("dots")?.toIntOrNull() ?: 0
                                val isMeasure = durType == "measure"
                                val activeTuplet = tupletStack.lastOrNull()?.first
                                val b = timeBeats ?: refTimeBeats ?: currentBeats
                                val bt = timeBeatType ?: refTimeBeatType ?: currentBeatType
                                val expectedMeasureTicks = ((DIVISIONS * 4 * b) / bt.coerceAtLeast(1)).coerceAtLeast(1)
                                val fracDurationTicks = parseSignedFractionToTicks(vNode.firstChildText("duration"))
                                    ?.takeIf { it > 0 }
                                val tMarks = consumeTupletStarts(tupletStack)
                                if (isMeasure) {
                                    val ticks = fracDurationTicks ?: actualDurationTicks ?: expectedMeasureTicks
                                    if (ticks == expectedMeasureTicks) {
                                        events += ScoreEvent.Rest(
                                            durationTicks = ticks,
                                            noteType = "whole",
                                            dots = 0,
                                            isFullMeasure = true,
                                            tuplet = null,
                                            tupletMarks = tMarks,
                                            hasFermata = pendingFermata
                                        )
                                    } else {
                                        val decomposed = decomposeTicksToRests(ticks)
                                        decomposed.forEachIndexed { rIdx, restEv ->
                                            events += restEv.copy(
                                                tupletMarks = if (rIdx == 0) tMarks else emptyList(),
                                                hasFermata = if (rIdx == decomposed.lastIndex) pendingFermata else false
                                            )
                                        }
                                    }
                                    voiceTickCursor += ticks
                                    emittedTickCursor += ticks
                                } else {
                                    val ticks = scaleForTupletStack(durationTicks(durType, dots), tupletStack)
                                    events += ScoreEvent.Rest(
                                        durationTicks = ticks,
                                        noteType = toMusicXmlNoteType(durType),
                                        dots = dots,
                                        isFullMeasure = false,
                                        tuplet = activeTuplet,
                                        tupletMarks = tMarks,
                                        hasFermata = pendingFermata
                                    )
                                    voiceTickCursor += ticks
                                    emittedTickCursor += ticks
                                }
                                pendingFermata = false
                            }
                            "Chord" -> {
                                val durType = vNode.firstChildText("durationType")?.trim().orEmpty().ifBlank { "quarter" }
                                val dots = vNode.firstChildText("dots")?.toIntOrNull() ?: 0
                                val graceType = detectGraceType(vNode)
                                val isGrace = graceType != null
                                val activeTuplet = if (!isGrace) tupletStack.lastOrNull()?.first else null
                                val chordSlurs = mutableListOf<SlurMark>()
                                val chordArticulations = mutableListOf<String>()
                                val chordOrnaments = mutableListOf<String>()
                                var chordFermata = pendingFermata
                                var tremoloStrokes: Int? = null
                                var glissandoType: String? = null
                                pendingFermata = false

                                for (artElem in vNode.childElements("Articulation")) {
                                    val sub = artElem.firstChildText("subtype")?.trim()?.lowercase().orEmpty()
                                    if (sub.contains("fermata")) {
                                        chordFermata = true
                                    } else {
                                        mapArticulationOrOrnament(sub, chordArticulations, chordOrnaments)
                                    }
                                }
                                for (ornElem in vNode.childElements("Ornament")) {
                                    val sub = ornElem.firstChildText("subtype")?.trim()?.lowercase().orEmpty()
                                    mapArticulationOrOrnament(sub, chordArticulations, chordOrnaments)
                                }
                                vNode.firstChildElement("Tremolo")?.let { tr ->
                                    val sub = tr.firstChildText("subtype")?.trim()?.lowercase().orEmpty()
                                    tremoloStrokes = when {
                                        sub.contains("64") -> 4
                                        sub.contains("32") -> 3
                                        sub.contains("16") -> 2
                                        else -> 1
                                    }
                                }
                                for (sp in vNode.childElements("Spanner")) {
                                    val spType = sp.getAttribute("type")
                                    when (spType) {
                                        "Slur" -> {
                                            if (sp.firstChildElement("prev") != null) {
                                                val num = openSlurNumbers.maxOrNull() ?: 1
                                                openSlurNumbers.remove(num)
                                                chordSlurs += SlurMark("stop", num)
                                            }
                                            if (sp.firstChildElement("next") != null) {
                                                val num = (1..6).firstOrNull { it !in openSlurNumbers } ?: 1
                                                openSlurNumbers.add(num)
                                                chordSlurs += SlurMark("start", num)
                                            }
                                        }
                                        "Trill" -> {
                                            if (sp.firstChildElement("next") != null) {
                                                chordOrnaments += "trill-mark"
                                                chordOrnaments += "wavy-line-start"
                                            }
                                            if (sp.firstChildElement("prev") != null) {
                                                chordOrnaments += "wavy-line-stop"
                                            }
                                        }
                                        "Glissando" -> {
                                            if (sp.firstChildElement("next") != null) glissandoType = "start"
                                            if (sp.firstChildElement("prev") != null) glissandoType = "stop"
                                        }
                                    }
                                }

                                val parsedNotes = vNode.childElements("Note").mapNotNull { noteElem ->
                                    val midi = noteElem.firstChildText("pitch")?.toIntOrNull() ?: return@mapNotNull null
                                    val tpc = noteElem.firstChildText("tpc")?.toIntOrNull()
                                    var noteTieStart = false
                                    var noteTieStop = false
                                    // Syntaxe MS3/MS4 : <Spanner type="Tie"><next>/<prev>
                                    for (sp in noteElem.childElements("Spanner")) {
                                        if (sp.getAttribute("type") == "Tie") {
                                            if (sp.firstChildElement("next") != null) noteTieStart = true
                                            if (sp.firstChildElement("prev") != null) noteTieStop = true
                                        }
                                    }
                                    // Syntaxe MS2/MS3 : <Tie id="..."/> et <endSpanner id="..."/>
                                    for (tieElem in noteElem.childElements("Tie")) {
                                        val id = tieElem.getAttribute("id").trim()
                                        if (id.isNotEmpty()) {
                                            openTieIds.add(id)
                                            noteTieStart = true
                                        }
                                    }
                                    for (endSp in noteElem.childElements("endSpanner")) {
                                        val id = endSp.getAttribute("id").trim()
                                        if (id.isNotEmpty() && openTieIds.remove(id)) {
                                            noteTieStop = true
                                        }
                                    }
                                    for (sp in noteElem.childElements("Spanner")) {
                                        if (sp.getAttribute("type") == "Glissando") {
                                            if (sp.firstChildElement("next") != null) glissandoType = "start"
                                            if (sp.firstChildElement("prev") != null) glissandoType = "stop"
                                        }
                                    }
                                    if (trackMeta.isPercussion) {
                                        val drumSpec = drumByPitch[midi]
                                            ?: DrumKitMapping.defaultGmDrum(midi, trackMeta.staffLines)
                                        val unp = UnpitchedSpec(
                                            displayStep = drumSpec.displayStep,
                                            displayOctave = drumSpec.displayOctave,
                                            notehead = DrumKitMapping.mapNotehead(drumSpec.head),
                                            midiUnpitched = (midi + 1).coerceIn(1, 128),
                                            instrumentId = "${trackMeta.partId}-D$midi",
                                            stemDirection = drumSpec.stemDirection.takeIf { it != "auto" }
                                        )
                                        ScoreNote(
                                            pitch = PitchValue(drumSpec.displayStep, 0, drumSpec.displayOctave),
                                            tieStart = noteTieStart,
                                            tieStop = noteTieStop,
                                            unpitched = unp
                                        )
                                    } else {
                                        ScoreNote(
                                            pitch = PitchMathTpc.toPitchValue(midi, tpc),
                                            tieStart = noteTieStart,
                                            tieStop = noteTieStop
                                        )
                                    }
                                }
                                if (parsedNotes.isNotEmpty()) {
                                    if (!isGrace && voiceTickCursor > emittedTickCursor) {
                                        events += ScoreEvent.Rest(
                                            durationTicks = voiceTickCursor - emittedTickCursor,
                                            noteType = "quarter",
                                            isSpacer = true
                                        )
                                        emittedTickCursor = voiceTickCursor
                                    }
                                    val ticks = if (isGrace) {
                                        0
                                    } else {
                                        scaleForTupletStack(durationTicks(durType, dots), tupletStack)
                                    }
                                    val tMarks = if (isGrace) emptyList() else consumeTupletStarts(tupletStack)
                                    events += ScoreEvent.NoteGroup(
                                        notes = parsedNotes,
                                        durationTicks = ticks,
                                        noteType = toMusicXmlNoteType(durType),
                                        dots = dots,
                                        graceType = graceType,
                                        tuplet = activeTuplet,
                                        tupletMarks = tMarks,
                                        slurs = chordSlurs,
                                        articulations = chordArticulations.distinct(),
                                        ornaments = chordOrnaments.distinct(),
                                        hasFermata = chordFermata,
                                        tremolo = tremoloStrokes,
                                        glissandoType = glissandoType
                                    )
                                    if (!isGrace) {
                                        voiceTickCursor += ticks
                                        emittedTickCursor += ticks
                                    }
                                }
                            }
                            "startRepeat" -> startRepeat = true
                            "endRepeat" -> endRepeat = true
                            "Spanner" -> {
                                val type = vNode.getAttribute("type")
                                if (type == "HairPin") {
                                    val hpElem = vNode.firstChildElement("HairPin")
                                    if (hpElem != null) {
                                        val subtype = hpElem.firstChildText("subtype")?.toIntOrNull() ?: 0
                                        val wedgeType = if (subtype == 1) "diminuendo" else "crescendo"
                                        directions += MeasureDirection(
                                            wedgeType = wedgeType,
                                            beforeEventIndex = events.size
                                        )
                                    } else if (vNode.firstChildElement("prev") != null) {
                                        directions += MeasureDirection(
                                            wedgeType = "stop",
                                            beforeEventIndex = events.size
                                        )
                                    }
                                } else if (type == "Volta") {
                                    val voltaElem = vNode.firstChildElement("Volta")
                                    if (voltaElem != null) {
                                        val beginText = voltaElem.firstChildText("beginText")?.trim().orEmpty()
                                        val endingsRaw = voltaElem.firstChildText("endings")?.trim().orEmpty()
                                        val number = endingsRaw.ifBlank {
                                            beginText.trimEnd('.', ' ', ':').ifBlank { "1" }
                                        }
                                        val displayText = beginText.ifBlank { "$number." }
                                        val endHookType = voltaElem.firstChildText("endHookType")?.toIntOrNull()
                                        val spanMeasures = vNode.firstChildElement("next")
                                            ?.firstChildElement("location")
                                            ?.firstChildText("measures")
                                            ?.toIntOrNull()
                                            ?.coerceAtLeast(1)
                                            ?: 1
                                        val stopType = when (endHookType) {
                                            0 -> "discontinue"
                                            1 -> "stop"
                                            else -> if (number.split(',', ' ').any { it.trim() == "1" }) "stop" else "discontinue"
                                        }
                                        endingStartNumber = number
                                        endingText = displayText
                                        val endMeasureIdx = (measureNumber - 1 + spanMeasures - 1)
                                            .coerceAtMost((totalMeasures - 1).coerceAtLeast(measureNumber - 1))
                                        if (endMeasureIdx == measureNumber - 1) {
                                            endingStopType = stopType
                                        } else {
                                            pendingVoltaStops[endMeasureIdx] = number to stopType
                                        }
                                    } else {
                                        // Fermeture <prev> d'une volta ouverte précédemment
                                        val prevLocMeasures = vNode.firstChildElement("prev")
                                            ?.firstChildElement("location")
                                            ?.firstChildText("measures")
                                            ?.toIntOrNull()
                                        if (prevLocMeasures == 0 && endingStopType == null) {
                                            endingStopType = "stop"
                                        }
                                    }
                                }
                            }
                        }
                    }
                    vNode = vNode.nextSibling
                }
                if (events.isNotEmpty()) {
                    voices[voiceIdx] = events
                }
                voiceIdx++
            }
            node = node.nextSibling
        }

        // Si un crochet 1. couvre une mesure marquée endRepeat et n'a pas encore de stop explicite
        if (endingStartNumber != null && endingStopType == null && endRepeat &&
            (measureNumber - 1) !in pendingVoltaStops.keys
        ) {
            endingStopType = "stop"
        }

        return ScoreMeasure(
            number = measureNumber,
            divisions = DIVISIONS,
            keyFifths = keyFifths,
            timeBeats = timeBeats,
            timeBeatType = timeBeatType,
            tempoBpm = tempoBpm,
            startRepeat = startRepeat,
            endRepeat = endRepeat,
            endingStartNumber = endingStartNumber,
            endingStopType = endingStopType,
            endingText = endingText,
            barStyleRight = barStyleRight,
            rehearsalMark = rehearsalMark,
            directions = directions,
            voices = voices,
            clefSign = clefSign,
            clefLine = clefLine,
            clefOctaveChange = clefOctaveChange,
            actualDurationTicks = actualDurationTicks
        )
    }

    private fun parseSignedFractionToTicks(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.trim().split('/')
        if (parts.size != 2) return null
        val num = parts[0].trim().toLongOrNull() ?: return null
        val den = parts[1].trim().toLongOrNull() ?: return null
        if (den <= 0L) return null
        if (num == 0L) return 0
        return ((num * DIVISIONS * 4L) / den).toInt()
    }

    /** Décompose une durée partielle (ex. anacrouse ou silence de mesure incomplète) en silences MusicXML valides. */
    private fun decomposeTicksToRests(totalTicks: Int): List<ScoreEvent.Rest> {
        val result = mutableListOf<ScoreEvent.Rest>()
        var remaining = totalTicks.coerceAtLeast(1)
        for ((stepTicks, noteType, dots) in REST_DECOMPOSITION_TABLE) {
            while (remaining >= stepTicks) {
                result += ScoreEvent.Rest(
                    durationTicks = stepTicks,
                    noteType = noteType,
                    dots = dots,
                    isFullMeasure = false
                )
                remaining -= stepTicks
            }
        }
        if (remaining > 0) {
            result += ScoreEvent.Rest(
                durationTicks = remaining,
                noteType = "128th",
                dots = 0,
                isFullMeasure = false
            )
        }
        return result
    }

    private val REST_DECOMPOSITION_TABLE = listOf(
        Triple(1920, "whole", 0),
        Triple(1440, "half", 1),
        Triple(960, "half", 0),
        Triple(720, "quarter", 1),
        Triple(480, "quarter", 0),
        Triple(360, "eighth", 1),
        Triple(240, "eighth", 0),
        Triple(180, "16th", 1),
        Triple(120, "16th", 0),
        Triple(60, "32nd", 0),
        Triple(30, "64th", 0),
        Triple(15, "128th", 0)
    )

    private fun detectGraceType(chordElem: Element): GraceType? {
        var child: Node? = chordElem.firstChild
        while (child != null) {
            if (child is Element) {
                val tag = child.tagName.lowercase()
                when {
                    tag.startsWith("acciaccatura") -> return GraceType.ACCIACCATURA
                    tag.startsWith("appoggiatura") -> return GraceType.APPOGGIATURA
                    tag == "grace32" || tag == "grace16" || tag == "grace8" ||
                        tag == "grace32after" || tag == "grace16after" || tag == "grace8after" ->
                        return GraceType.GRACE_SHORT
                    tag.startsWith("grace") -> return GraceType.GRACE
                }
            }
            child = child.nextSibling
        }
        return null
    }

    private fun mapArticulationOrOrnament(
        rawSubtype: String,
        articulations: MutableList<String>,
        ornaments: MutableList<String>
    ) {
        val sub = rawSubtype.lowercase()
        when {
            sub.contains("staccatissimo") -> articulations += "staccatissimo"
            sub.contains("staccato") -> articulations += "staccato"
            sub.contains("tenuto") -> articulations += "tenuto"
            sub.contains("marcato") -> articulations += "strong-accent"
            sub.contains("sforzato") || sub.contains("accent") -> articulations += "accent"
            sub.contains("trill") -> ornaments += "trill-mark"
            sub.contains("invertedmordent") || sub.contains("prall") -> ornaments += "inverted-mordent"
            sub.contains("mordent") -> ornaments += "mordent"
            sub.contains("turn") && sub.contains("inverted") -> ornaments += "inverted-turn"
            sub.contains("turn") -> ornaments += "turn"
        }
    }

    private fun consumeTupletStarts(tupletStack: MutableList<Pair<TupletInfo, Boolean>>): List<TupletMark> {
        val marks = mutableListOf<TupletMark>()
        for (i in tupletStack.indices) {
            val (info, started) = tupletStack[i]
            if (!started) {
                marks += TupletMark("start", i + 1)
                tupletStack[i] = info to true
            }
        }
        return marks
    }

    private fun scaleForTupletStack(ticks: Int, tupletStack: List<Pair<TupletInfo, Boolean>>): Int {
        var acc = ticks.toLong()
        for ((info, _) in tupletStack) {
            if (info.actualNotes > 0) {
                acc = (acc * info.normalNotes) / info.actualNotes
            }
        }
        return acc.toInt().coerceAtLeast(1)
    }

    private fun durationTicks(durationType: String, dots: Int): Int {
        val base = when (durationType) {
            "whole" -> DIVISIONS * 4      // 1920
            "half" -> DIVISIONS * 2       // 960
            "quarter" -> DIVISIONS        // 480
            "eighth" -> DIVISIONS / 2     // 240
            "16th" -> DIVISIONS / 4       // 120
            "32nd" -> DIVISIONS / 8       // 60
            "64th" -> DIVISIONS / 16      // 30
            "128th" -> (DIVISIONS / 32).coerceAtLeast(1) // 15
            else -> DIVISIONS
        }
        return when (dots) {
            1 -> base + base / 2
            2 -> base + base / 2 + base / 4
            3 -> base + base / 2 + base / 4 + base / 8
            else -> base
        }
    }

    private fun toMusicXmlNoteType(msType: String): String = when (msType) {
        "whole", "half", "quarter", "eighth", "16th", "32nd", "64th", "128th" -> msType
        else -> "quarter"
    }

    private val VALID_MUSICXML_DYNAMICS = setOf(
        "pppppp", "ppppp", "pppp", "ppp", "pp", "p", "mp", "mf",
        "f", "ff", "fff", "ffff", "fffff", "ffffff",
        "fp", "sf", "sfp", "sfpp", "sfz", "sffz", "fz", "rf", "rfz"
    )
}
