package fr.antoinehory.ostina.domain.parser

import fr.antoinehory.ostina.domain.model.ImportWarning
import fr.antoinehory.ostina.domain.model.ScoreDocument
import fr.antoinehory.ostina.domain.model.ScoreEvent
import fr.antoinehory.ostina.domain.model.ScoreFormat
import fr.antoinehory.ostina.domain.model.ScoreMeasure
import fr.antoinehory.ostina.domain.model.ScorePart
import fr.antoinehory.ostina.domain.model.ScoreTrackInfo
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
            val measures = rawMeasures.mapIndexed { mIdx, mElem ->
                parseMeasure(
                    mElem = mElem,
                    measureNumber = mIdx + 1,
                    currentBeats = currentBeats,
                    currentBeatType = currentBeatType,
                    pendingVoltaStops = pendingVoltaStops,
                    totalMeasures = rawMeasures.size
                ).also { parsed ->
                    parsed.timeBeats?.let { currentBeats = it }
                    parsed.timeBeatType?.let { currentBeatType = it }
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

        val defaultTempo = parts.asSequence()
            .flatMap { it.measures.asSequence() }
            .mapNotNull { it.tempoBpm }
            .firstOrNull() ?: 120

        val sections = MusicXmlParser.buildSections(parts.firstOrNull()?.measures.orEmpty())

        if (parts.isEmpty()) {
            warnings += ImportWarning("EMPTY_STAVES", "No staves found in MuseScore file.")
        }

        return ScoreDocument(
            title = title,
            composer = composer,
            sourceFormat = sourceFormat,
            defaultTempoBpm = defaultTempo,
            parts = parts,
            sections = sections,
            warnings = warnings
        )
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
            val useDrumset = instrument?.firstChildText("useDrumset")?.trim() == "1"
            val channelElem = instrument?.firstChildElement("Channel")
            val program = channelElem?.firstChildElement("program")
                ?.getAttribute("value")?.toIntOrNull()?.coerceIn(0, 127) ?: 0
            val baseDisplayName = longName.ifBlank { trackName }

            effectiveStaves.forEachIndexed { staffIdx, staffElem ->
                val staffId = staffElem?.getAttribute("id").orEmpty().ifBlank { "${result.size + 1}" }
                val defaultClef = staffElem?.firstChildText("defaultClef")?.trim().orEmpty()
                val isPerc = useDrumset || defaultClef.equals("PERC", ignoreCase = true)
                val (clefSign, clefLine) = clefFromMuseScore(
                    code = defaultClef,
                    isPerc = isPerc,
                    secondaryPianoStaff = staffIdx > 0 && effectiveStaves.size == 2 && defaultClef.isEmpty()
                )
                val channel = if (isPerc) {
                    10
                } else {
                    val assigned = autoChannel.coerceIn(1, 16)
                    autoChannel++
                    if (autoChannel == 10) autoChannel = 11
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
                    isPercussion = isPerc
                )
            }
        }
        return result
    }

    private fun clefFromMuseScore(
        code: String,
        isPerc: Boolean = false,
        secondaryPianoStaff: Boolean = false
    ): Pair<String, Int> {
        if (isPerc) return "percussion" to 2
        return when (code.uppercase()) {
            "F" -> "F" to 4
            "C3" -> "C" to 3
            "C4" -> "C" to 4
            "PERC" -> "percussion" to 2
            "" -> if (secondaryPianoStaff) "F" to 4 else "G" to 2
            else -> "G" to 2
        }
    }

    private fun parseMeasure(
        mElem: Element,
        measureNumber: Int,
        currentBeats: Int,
        currentBeatType: Int,
        pendingVoltaStops: MutableMap<Int, Pair<String, String>>,
        totalMeasures: Int
    ): ScoreMeasure {
        var keyFifths: Int? = null
        var timeBeats: Int? = null
        var timeBeatType: Int? = null
        var tempoBpm: Int? = null
        var startRepeat = mElem.firstChildElement("startRepeat") != null
        var endRepeat = mElem.firstChildElement("endRepeat") != null
        var endingStartNumber: String? = null
        var endingStopType: String? = null
        var endingText: String? = null
        var rehearsalMark: String? = null
        val voices = linkedMapOf<Int, List<ScoreEvent>>()

        var voiceIdx = 1
        var node: Node? = mElem.firstChild
        while (node != null) {
            if (node is Element && node.tagName == "voice") {
                val events = mutableListOf<ScoreEvent>()
                var tupletNormal = 1
                var tupletActual = 1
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
                            "Tuplet" -> {
                                tupletNormal = vNode.firstChildText("normalNotes")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                tupletActual = vNode.firstChildText("actualNotes")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                            }
                            "endTuplet" -> {
                                tupletNormal = 1
                                tupletActual = 1
                            }
                            "Rest" -> {
                                val durType = vNode.firstChildText("durationType")?.trim().orEmpty().ifBlank { "quarter" }
                                val dots = vNode.firstChildText("dots")?.toIntOrNull() ?: 0
                                val isMeasure = durType == "measure"
                                val ticks = if (isMeasure) {
                                    val b = timeBeats ?: currentBeats
                                    val bt = timeBeatType ?: currentBeatType
                                    ((DIVISIONS * 4 * b) / bt.coerceAtLeast(1)).coerceAtLeast(1)
                                } else {
                                    scaleForTuplet(durationTicks(durType, dots), tupletNormal, tupletActual)
                                }
                                events += ScoreEvent.Rest(
                                    durationTicks = ticks,
                                    noteType = if (isMeasure) "whole" else toMusicXmlNoteType(durType),
                                    dots = dots,
                                    isFullMeasure = isMeasure
                                )
                            }
                            "Chord" -> {
                                val durType = vNode.firstChildText("durationType")?.trim().orEmpty().ifBlank { "quarter" }
                                val dots = vNode.firstChildText("dots")?.toIntOrNull() ?: 0
                                var tieStart = false
                                var tieStop = false
                                val pitches = vNode.childElements("Note").mapNotNull { noteElem ->
                                    val midi = noteElem.firstChildText("pitch")?.toIntOrNull() ?: return@mapNotNull null
                                    val tpc = noteElem.firstChildText("tpc")?.toIntOrNull()
                                    for (sp in noteElem.childElements("Spanner")) {
                                        if (sp.getAttribute("type") == "Tie") {
                                            if (sp.firstChildElement("next") != null) tieStart = true
                                            if (sp.firstChildElement("prev") != null) tieStop = true
                                        }
                                    }
                                    PitchMathTpc.toPitchValue(midi, tpc)
                                }
                                if (pitches.isNotEmpty()) {
                                    events += ScoreEvent.NoteGroup(
                                        pitches = pitches,
                                        durationTicks = scaleForTuplet(durationTicks(durType, dots), tupletNormal, tupletActual),
                                        noteType = toMusicXmlNoteType(durType),
                                        dots = dots,
                                        tieStart = tieStart,
                                        tieStop = tieStop
                                    )
                                }
                            }
                            "startRepeat" -> startRepeat = true
                            "endRepeat" -> endRepeat = true
                            "Spanner" -> {
                                val type = vNode.getAttribute("type")
                                if (type == "Volta") {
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
            rehearsalMark = rehearsalMark,
            voices = voices
        )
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
            else -> DIVISIONS
        }
        return when (dots) {
            1 -> base + base / 2
            2 -> base + base / 2 + base / 4
            3 -> base + base / 2 + base / 4 + base / 8
            else -> base
        }
    }

    private fun scaleForTuplet(ticks: Int, normalNotes: Int, actualNotes: Int): Int {
        if (normalNotes == actualNotes || actualNotes <= 0) return ticks
        return ((ticks.toLong() * normalNotes) / actualNotes).toInt().coerceAtLeast(1)
    }

    private fun toMusicXmlNoteType(msType: String): String = when (msType) {
        "whole", "half", "quarter", "eighth", "16th", "32nd", "64th" -> msType
        else -> "quarter"
    }
}
