package fr.antoinehory.ostina.domain.parser

import fr.antoinehory.ostina.domain.model.ImportWarning
import fr.antoinehory.ostina.domain.model.PitchValue
import fr.antoinehory.ostina.domain.model.RehearsalSection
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

/**
 * Parseur MusicXML pur Kotlin (partwise & timewise) sans dépendance Android.
 * Propage `divisions` entre mesures, stabilise la clé initiale, gère `<sound tempo>`
 * direct et les notes `<unpitched>` (percussions).
 */
object MusicXmlParser {

    fun parse(xml: String, sourceFormat: ScoreFormat = ScoreFormat.MUSIC_XML): ScoreDocument {
        val cleanXml = xml.trimStart('\uFEFF')
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val builder = factory.newDocumentBuilder().apply {
            // Bloque toute résolution réseau sur les DTD MusicXML externes (100 % offline)
            setEntityResolver { _, _ -> InputSource(StringReader("")) }
        }
        val doc = builder.parse(InputSource(StringReader(cleanXml)))
        val root = doc.documentElement
        val warnings = mutableListOf<ImportWarning>()

        val title = root.firstChildElement("work")?.firstChildText("work-title")
            ?: root.firstChildText("movement-title")
            ?: "Untitled Score"
        val composer = root.firstChildElement("identification")
            ?.childElements("creator")
            ?.firstOrNull { it.getAttribute("type").equals("composer", ignoreCase = true) }
            ?.textContent
            ?.trim()
            .orEmpty()

        val trackMetaById = parsePartList(root)
        val parts = if (root.tagName == "score-timewise") {
            parseTimewiseParts(root, trackMetaById)
        } else {
            parsePartwiseParts(root, trackMetaById)
        }

        val defaultTempo = parts.asSequence()
            .flatMap { it.measures.asSequence() }
            .mapNotNull { it.tempoBpm }
            .firstOrNull() ?: 120

        val sections = buildSections(parts.firstOrNull()?.measures.orEmpty())

        if (parts.isEmpty()) {
            warnings += ImportWarning("EMPTY_PARTS", "No instrumental parts found in MusicXML.")
        }

        return ScoreDocument(
            title = title.trim(),
            composer = composer,
            sourceFormat = sourceFormat,
            defaultTempoBpm = defaultTempo,
            parts = parts,
            sections = sections,
            warnings = warnings
        )
    }

    private fun parsePartList(root: Element): Map<String, ScoreTrackInfo> {
        val partList = root.firstChildElement("part-list") ?: return emptyMap()
        val result = linkedMapOf<String, ScoreTrackInfo>()
        for (elem in partList.childElements("score-part")) {
            val id = elem.getAttribute("id").ifBlank { "P${result.size + 1}" }
            val name = elem.firstChildText("part-name")?.trim().orEmpty().ifBlank { id }
            val shortName = elem.firstChildText("part-abbreviation")?.trim().orEmpty().ifBlank { name }
            val midiInst = elem.firstChildElement("midi-instrument")
            val midiProgram = midiInst?.firstChildText("midi-program")?.toIntOrNull()?.minus(1)?.coerceIn(0, 127) ?: 0
            val midiChannel = midiInst?.firstChildText("midi-channel")?.toIntOrNull()?.coerceIn(1, 16)
                ?: (result.size + 1).coerceAtMost(16)
            result[id] = ScoreTrackInfo(
                partId = id,
                name = name,
                shortName = shortName,
                midiProgram = midiProgram,
                midiChannel = midiChannel,
                isPercussion = midiChannel == 10
            )
        }
        return result
    }

    private fun parsePartwiseParts(root: Element, trackMetaById: Map<String, ScoreTrackInfo>): List<ScorePart> {
        return root.childElements("part").mapIndexed { idx, partElem ->
            val partId = partElem.getAttribute("id").ifBlank { "P${idx + 1}" }
            val baseInfo = trackMetaById[partId] ?: ScoreTrackInfo(partId = partId, name = partId)
            var clefSign = baseInfo.clefSign
            var clefLine = baseInfo.clefLine
            var initialClefSet = false
            var maxStaves = baseInfo.staffCount.coerceAtLeast(1)
            var currentDivisions = 4

            val measures = partElem.childElements("measure").mapIndexed { mIdx, mElem ->
                val attrs = mElem.firstChildElement("attributes")
                attrs?.firstChildText("staves")?.toIntOrNull()?.let { staves ->
                    if (staves > maxStaves) maxStaves = staves
                }
                if (!initialClefSet) {
                    attrs?.firstChildElement("clef")?.let { clef ->
                        clef.firstChildText("sign")?.trim()?.takeIf { it.isNotEmpty() }?.let { clefSign = it }
                        clef.firstChildText("line")?.toIntOrNull()?.let { clefLine = it }
                        initialClefSet = true
                    }
                }
                val parsed = parseMeasureElement(mElem, mIdx + 1, currentDivisions)
                currentDivisions = parsed.divisions
                parsed
            }
            ScorePart(
                info = baseInfo.copy(clefSign = clefSign, clefLine = clefLine, staffCount = maxStaves),
                measures = measures
            )
        }
    }

    private fun parseTimewiseParts(root: Element, trackMetaById: Map<String, ScoreTrackInfo>): List<ScorePart> {
        val partMeasures = linkedMapOf<String, MutableList<ScoreMeasure>>()
        val partDivisions = mutableMapOf<String, Int>()
        val partClefs = mutableMapOf<String, Pair<String, Int>>()
        val partMaxStaves = mutableMapOf<String, Int>()

        root.childElements("measure").forEachIndexed { mIdx, mElem ->
            val measureNumber = mElem.getAttribute("number").toIntOrNull() ?: (mIdx + 1)
            for (partElem in mElem.childElements("part")) {
                val partId = partElem.getAttribute("id").ifBlank { "P1" }
                val attrs = partElem.firstChildElement("attributes")
                attrs?.firstChildText("staves")?.toIntOrNull()?.let { staves ->
                    val prev = partMaxStaves[partId] ?: 1
                    if (staves > prev) partMaxStaves[partId] = staves
                }
                if (partId !in partClefs) {
                    attrs?.firstChildElement("clef")?.let { clef ->
                        val sign = clef.firstChildText("sign")?.trim()?.takeIf { it.isNotEmpty() } ?: "G"
                        val line = clef.firstChildText("line")?.toIntOrNull() ?: 2
                        partClefs[partId] = sign to line
                    }
                }
                val currentDivisions = partDivisions[partId] ?: 4
                val parsed = parseMeasureElement(partElem, measureNumber, currentDivisions)
                partDivisions[partId] = parsed.divisions
                partMeasures.getOrPut(partId) { mutableListOf() } += parsed
            }
        }
        return partMeasures.entries.map { (partId, measures) ->
            val baseInfo = trackMetaById[partId] ?: ScoreTrackInfo(partId = partId, name = partId)
            val clef = partClefs[partId]
            val maxStaves = (partMaxStaves[partId] ?: baseInfo.staffCount).coerceAtLeast(1)
            ScorePart(
                info = if (clef != null) {
                    baseInfo.copy(clefSign = clef.first, clefLine = clef.second, staffCount = maxStaves)
                } else {
                    baseInfo.copy(staffCount = maxStaves)
                },
                measures = measures
            )
        }
    }

    private fun parseMeasureElement(mElem: Element, fallbackNumber: Int, inheritedDivisions: Int): ScoreMeasure {
        val number = mElem.getAttribute("number").toIntOrNull() ?: fallbackNumber
        val attrs = mElem.firstChildElement("attributes")
        val divisions = attrs?.firstChildText("divisions")?.toIntOrNull()?.coerceAtLeast(1) ?: inheritedDivisions
        val keyFifths = attrs?.firstChildElement("key")?.firstChildText("fifths")?.toIntOrNull()
        val timeElem = attrs?.firstChildElement("time")
        val timeBeats = timeElem?.firstChildText("beats")?.toIntOrNull()
        val timeBeatType = timeElem?.firstChildText("beat-type")?.toIntOrNull()

        var tempoBpm: Int? = null
        var rehearsalMark: String? = null
        var startRepeat = false
        var endRepeat = false
        var endingStartNumber: String? = null
        var endingStopType: String? = null
        var endingText: String? = null
        val voices = linkedMapOf<Int, MutableList<ScoreEvent>>()

        var node: Node? = mElem.firstChild
        while (node != null) {
            if (node is Element) {
                when (node.tagName) {
                    "barline" -> {
                        val repeat = node.firstChildElement("repeat")
                        when (repeat?.getAttribute("direction")) {
                            "forward" -> startRepeat = true
                            "backward" -> endRepeat = true
                        }
                        val ending = node.firstChildElement("ending")
                        if (ending != null) {
                            val type = ending.getAttribute("type").trim().lowercase()
                            val num = ending.getAttribute("number").trim()
                            val text = ending.textContent?.trim()?.takeIf { it.isNotEmpty() }
                            when (type) {
                                "start" -> {
                                    endingStartNumber = num.ifBlank { "1" }
                                    endingText = text ?: "$endingStartNumber."
                                }
                                "stop", "discontinue" -> {
                                    endingStopType = type
                                }
                            }
                        }
                    }
                    "sound" -> {
                        val soundTempo = node.getAttribute("tempo").toDoubleOrNull()
                        if (soundTempo != null && soundTempo > 0) {
                            tempoBpm = soundTempo.toInt()
                        }
                    }
                    "direction" -> {
                        val soundTempo = node.firstChildElement("sound")?.getAttribute("tempo")?.toDoubleOrNull()
                        if (soundTempo != null && soundTempo > 0) {
                            tempoBpm = soundTempo.toInt()
                        }
                        val dirType = node.firstChildElement("direction-type")
                        dirType?.firstChildText("rehearsal")?.trim()?.takeIf { it.isNotEmpty() }?.let {
                            rehearsalMark = it
                        }
                    }
                    "note" -> {
                        val voiceNum = node.firstChildText("voice")?.toIntOrNull() ?: 1
                        val duration = node.firstChildText("duration")?.toIntOrNull() ?: divisions
                        val type = node.firstChildText("type")?.trim().orEmpty().ifBlank { "quarter" }
                        val dots = node.childElements("dot").size
                        val isChord = node.firstChildElement("chord") != null
                        val isRest = node.firstChildElement("rest") != null
                        val list = voices.getOrPut(voiceNum) { mutableListOf() }

                        if (isRest) {
                            val fullMeasure = node.firstChildElement("rest")?.getAttribute("measure") == "yes"
                            list += ScoreEvent.Rest(
                                durationTicks = duration,
                                noteType = type,
                                dots = dots,
                                isFullMeasure = fullMeasure
                            )
                        } else {
                            val pitchElem = node.firstChildElement("pitch")
                            val unpitchedElem = node.firstChildElement("unpitched")
                            val step = when {
                                pitchElem != null -> pitchElem.firstChildText("step")?.firstOrNull()?.uppercaseChar() ?: 'C'
                                unpitchedElem != null -> unpitchedElem.firstChildText("display-step")?.firstOrNull()?.uppercaseChar() ?: 'B'
                                else -> 'C'
                            }
                            val alter = pitchElem?.firstChildText("alter")?.toDoubleOrNull()?.toInt() ?: 0
                            val octave = when {
                                pitchElem != null -> pitchElem.firstChildText("octave")?.toIntOrNull() ?: 4
                                unpitchedElem != null -> unpitchedElem.firstChildText("display-octave")?.toIntOrNull() ?: 4
                                else -> 4
                            }
                            val pitch = PitchValue(step = step, alter = alter, octave = octave)
                            val tieStart = node.childElements("tie").any { it.getAttribute("type") == "start" }
                            val tieStop = node.childElements("tie").any { it.getAttribute("type") == "stop" }

                            if (isChord && list.isNotEmpty() && list.last() is ScoreEvent.NoteGroup) {
                                val prev = list.removeAt(list.lastIndex) as ScoreEvent.NoteGroup
                                list += prev.copy(pitches = prev.pitches + pitch)
                            } else {
                                list += ScoreEvent.NoteGroup(
                                    pitches = listOf(pitch),
                                    durationTicks = duration,
                                    noteType = type,
                                    dots = dots,
                                    tieStart = tieStart,
                                    tieStop = tieStop
                                )
                            }
                        }
                    }
                }
            }
            node = node.nextSibling
        }

        return ScoreMeasure(
            number = number,
            divisions = divisions,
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

    internal fun buildSections(measures: List<ScoreMeasure>): List<RehearsalSection> {
        if (measures.isEmpty()) return emptyList()
        val starts = measures.mapIndexedNotNull { idx, m ->
            m.rehearsalMark?.let { it to idx }
        }
        return starts.mapIndexed { i, (label, startIdx) ->
            val endIdx = if (i + 1 < starts.size) starts[i + 1].second - 1 else measures.lastIndex
            RehearsalSection(label = label, startMeasureIndex = startIdx, endMeasureIndex = endIdx.coerceAtLeast(startIdx))
        }
    }
}

internal fun Element.firstChildElement(tag: String): Element? {
    var node: Node? = firstChild
    while (node != null) {
        if (node is Element && node.tagName == tag) return node
        node = node.nextSibling
    }
    return null
}

internal fun Element.childElements(tag: String): List<Element> {
    val list = mutableListOf<Element>()
    var node: Node? = firstChild
    while (node != null) {
        if (node is Element && node.tagName == tag) list += node
        node = node.nextSibling
    }
    return list
}

internal fun Element.firstChildText(tag: String): String? =
    firstChildElement(tag)?.textContent
