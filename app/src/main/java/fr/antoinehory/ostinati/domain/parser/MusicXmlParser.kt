package fr.antoinehory.ostinati.domain.parser

import fr.antoinehory.ostinati.domain.model.GraceType
import fr.antoinehory.ostinati.domain.model.ImportWarning
import fr.antoinehory.ostinati.domain.model.MeasureDirection
import fr.antoinehory.ostinati.domain.model.PitchValue
import fr.antoinehory.ostinati.domain.model.RehearsalSection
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
        var autoChannel = 1
        for (elem in partList.childElements("score-part")) {
            val id = elem.getAttribute("id").ifBlank { "P${result.size + 1}" }
            val name = elem.firstChildText("part-name")?.trim().orEmpty().ifBlank { id }
            val shortName = elem.firstChildText("part-abbreviation")?.trim().orEmpty().ifBlank { name }
            val midiInst = elem.firstChildElement("midi-instrument")
            val midiProgram = midiInst?.firstChildText("midi-program")?.toIntOrNull()?.minus(1)?.coerceIn(0, 127) ?: 0
            val explicitChannel = midiInst?.firstChildText("midi-channel")?.toIntOrNull()?.coerceIn(1, 16)
            val midiChannel = if (explicitChannel != null) {
                explicitChannel
            } else {
                val ch = autoChannel.coerceIn(1, 16)
                autoChannel++
                if (autoChannel == 10) autoChannel = 11
                if (autoChannel > 16) autoChannel = 1
                ch
            }
            val isExplicitPerc = explicitChannel == 10
            val instrumentSoundId = elem.firstChildElement("score-instrument")
                ?.firstChildText("instrument-sound")?.trim()?.takeIf { it.isNotEmpty() }
            result[id] = ScoreTrackInfo(
                partId = id,
                name = name,
                shortName = shortName,
                midiProgram = midiProgram,
                midiChannel = midiChannel,
                isPercussion = isExplicitPerc,
                instrumentSoundId = instrumentSoundId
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
            var clefOctaveChange = baseInfo.clefOctaveChange
            var staffLines = baseInfo.staffLines
            var transposeChromatic = baseInfo.transposeChromatic
            var transposeDiatonic = baseInfo.transposeDiatonic
            var initialClefSet = false
            var initialTransposeSet = false
            var maxStaves = baseInfo.staffCount.coerceAtLeast(1)
            var currentDivisions = 4

            val measures = partElem.childElements("measure").mapIndexed { mIdx, mElem ->
                val attrs = mElem.firstChildElement("attributes")
                attrs?.firstChildText("staves")?.toIntOrNull()?.let { staves ->
                    if (staves > maxStaves) maxStaves = staves
                }
                attrs?.firstChildElement("staff-details")?.firstChildText("staff-lines")?.toIntOrNull()?.let { lines ->
                    if (lines in 1..6) staffLines = lines
                }
                if (!initialClefSet) {
                    attrs?.firstChildElement("clef")?.let { clef ->
                        clef.firstChildText("sign")?.trim()?.takeIf { it.isNotEmpty() }?.let { clefSign = it }
                        clef.firstChildText("line")?.toIntOrNull()?.let { clefLine = it }
                        clef.firstChildText("clef-octave-change")?.toIntOrNull()?.let { clefOctaveChange = it }
                        initialClefSet = true
                    }
                }
                if (!initialTransposeSet) {
                    attrs?.firstChildElement("transpose")?.let { tr ->
                        tr.firstChildText("chromatic")?.toIntOrNull()?.let { transposeChromatic = it }
                        tr.firstChildText("diatonic")?.toIntOrNull()?.let { transposeDiatonic = it }
                        initialTransposeSet = true
                    }
                }
                val parsed = parseMeasureElement(mElem, mIdx + 1, currentDivisions)
                currentDivisions = parsed.divisions
                parsed
            }
            val hasUnpitched = measures.any { m ->
                m.voices.values.any { evs ->
                    evs.any { ev -> ev is ScoreEvent.NoteGroup && ev.notes.any { it.unpitched != null } }
                }
            }
            val isPerc = baseInfo.isPercussion ||
                clefSign.equals("percussion", ignoreCase = true) ||
                hasUnpitched
            ScorePart(
                info = baseInfo.copy(
                    clefSign = clefSign,
                    clefLine = clefLine,
                    clefOctaveChange = clefOctaveChange,
                    staffCount = maxStaves,
                    staffLines = staffLines,
                    transposeChromatic = transposeChromatic,
                    transposeDiatonic = transposeDiatonic,
                    isPercussion = isPerc,
                    midiChannel = if (isPerc) 10 else baseInfo.midiChannel
                ),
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
        val clefElem = attrs?.firstChildElement("clef")
        val clefSign = clefElem?.firstChildText("sign")?.trim()?.takeIf { it.isNotEmpty() }
        val clefLine = clefElem?.firstChildText("line")?.toIntOrNull()
        val clefOctaveChange = clefElem?.firstChildText("clef-octave-change")?.toIntOrNull()
        val transposeElem = attrs?.firstChildElement("transpose")
        val transposeChromatic = transposeElem?.firstChildText("chromatic")?.toIntOrNull()
        val transposeDiatonic = transposeElem?.firstChildText("diatonic")?.toIntOrNull()

        var tempoBpm: Int? = null
        var rehearsalMark: String? = null
        var startRepeat = false
        var endRepeat = false
        var endingStartNumber: String? = null
        var endingStopType: String? = null
        var endingText: String? = null
        var barStyleRight: String? = null
        val directions = mutableListOf<MeasureDirection>()
        val voices = linkedMapOf<Int, MutableList<ScoreEvent>>()

        var node: Node? = mElem.firstChild
        while (node != null) {
            if (node is Element) {
                when (node.tagName) {
                    "barline" -> {
                        val location = node.getAttribute("location").trim().lowercase()
                        val barStyle = node.firstChildText("bar-style")?.trim()?.lowercase()
                        if (!barStyle.isNullOrEmpty() && location != "left" && barStyle != "regular") {
                            barStyleRight = barStyle
                        }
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
                        val soundElem = node.firstChildElement("sound")
                        val soundTempo = soundElem?.getAttribute("tempo")?.toDoubleOrNull()
                        if (soundTempo != null && soundTempo > 0) {
                            tempoBpm = soundTempo.toInt()
                        }
                        val dirType = node.firstChildElement("direction-type")
                        dirType?.firstChildText("rehearsal")?.trim()?.takeIf { it.isNotEmpty() }?.let {
                            rehearsalMark = it
                        }
                        val beforeIdx = voices[1]?.size ?: 0
                        dirType?.firstChildElement("dynamics")?.let { dynElem ->
                            var dNode: Node? = dynElem.firstChild
                            while (dNode != null) {
                                if (dNode is Element) {
                                    directions += MeasureDirection(dynamic = dNode.tagName, beforeEventIndex = beforeIdx)
                                    break
                                }
                                dNode = dNode.nextSibling
                            }
                        }
                        dirType?.firstChildElement("wedge")?.getAttribute("type")?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let {
                            directions += MeasureDirection(wedgeType = it, beforeEventIndex = beforeIdx)
                        }
                        if (dirType?.firstChildElement("segno") != null) {
                            directions += MeasureDirection(markerType = "segno", beforeEventIndex = beforeIdx)
                        }
                        if (dirType?.firstChildElement("coda") != null) {
                            directions += MeasureDirection(markerType = "coda", beforeEventIndex = beforeIdx)
                        }
                        dirType?.firstChildText("words")?.trim()?.takeIf { it.isNotEmpty() }?.let { words ->
                            val lw = words.lowercase()
                            when {
                                lw.contains("d.c.") || lw.contains("da capo") ->
                                    directions += MeasureDirection(jumpText = words, jumpSoundAttr = "dacapo", beforeEventIndex = beforeIdx)
                                lw.contains("d.s.") || lw.contains("dal segno") ->
                                    directions += MeasureDirection(jumpText = words, jumpSoundAttr = "dalsegno", beforeEventIndex = beforeIdx)
                                lw == "fine" ->
                                    directions += MeasureDirection(markerType = "fine", beforeEventIndex = beforeIdx)
                                lw.contains("to coda") || lw.contains("al coda") ->
                                    directions += MeasureDirection(markerType = "tocoda", beforeEventIndex = beforeIdx)
                            }
                        }
                    }
                    "note" -> {
                        val voiceNum = node.firstChildText("voice")?.toIntOrNull() ?: 1
                        val graceElem = node.firstChildElement("grace")
                        val isGrace = graceElem != null
                        val graceType = if (isGrace) {
                            if (graceElem.getAttribute("slash").equals("yes", ignoreCase = true)) {
                                GraceType.ACCIACCATURA
                            } else {
                                GraceType.GRACE
                            }
                        } else null
                        val duration = if (isGrace) 0 else (node.firstChildText("duration")?.toIntOrNull() ?: divisions)
                        val type = node.firstChildText("type")?.trim().orEmpty().ifBlank { "quarter" }
                        val dots = node.childElements("dot").size
                        val isChord = node.firstChildElement("chord") != null
                        val isRest = node.firstChildElement("rest") != null
                        val list = voices.getOrPut(voiceNum) { mutableListOf() }

                        val tupletInfo = node.firstChildElement("time-modification")?.let { tm ->
                            val actual = tm.firstChildText("actual-notes")?.toIntOrNull()?.coerceAtLeast(1)
                            val normal = tm.firstChildText("normal-notes")?.toIntOrNull()?.coerceAtLeast(1)
                            val normalType = tm.firstChildText("normal-type")?.trim()?.takeIf { it.isNotEmpty() }
                            if (actual != null && normal != null) TupletInfo(actual, normal, normalType) else null
                        }

                        val notationsElem = node.firstChildElement("notations")
                        val tupletMarks = notationsElem?.childElements("tuplet")?.mapNotNull { t ->
                            val tType = t.getAttribute("type").trim().lowercase()
                            if (tType == "start" || tType == "stop") {
                                TupletMark(tType, t.getAttribute("number").toIntOrNull() ?: 1)
                            } else null
                        }.orEmpty()
                        val slurs = notationsElem?.childElements("slur")?.mapNotNull { s ->
                            val sType = s.getAttribute("type").trim().lowercase()
                            if (sType == "start" || sType == "stop") {
                                SlurMark(sType, s.getAttribute("number").toIntOrNull()?.coerceIn(1, 6) ?: 1)
                            } else null
                        }.orEmpty()
                        val hasFermata = notationsElem?.firstChildElement("fermata") != null
                        val glissandoType = notationsElem?.firstChildElement("glissando")
                            ?.getAttribute("type")?.trim()?.lowercase()?.takeIf { it == "start" || it == "stop" }
                        val articulations = notationsElem?.firstChildElement("articulations")?.let { artElem ->
                            val tags = mutableListOf<String>()
                            var aNode: Node? = artElem.firstChild
                            while (aNode != null) {
                                if (aNode is Element) tags += aNode.tagName
                                aNode = aNode.nextSibling
                            }
                            tags
                        }.orEmpty()
                        val ornamentsList = mutableListOf<String>()
                        var tremoloStrokes: Int? = null
                        notationsElem?.firstChildElement("ornaments")?.let { ornElem ->
                            var oNode: Node? = ornElem.firstChild
                            while (oNode != null) {
                                if (oNode is Element) {
                                    when (oNode.tagName) {
                                        "tremolo" -> tremoloStrokes = oNode.textContent?.trim()?.toIntOrNull() ?: 1
                                        "wavy-line" -> {
                                            val wt = oNode.getAttribute("type").trim().lowercase()
                                            ornamentsList += if (wt == "stop") "wavy-line-stop" else "wavy-line-start"
                                        }
                                        else -> ornamentsList += oNode.tagName
                                    }
                                }
                                oNode = oNode.nextSibling
                            }
                        }

                        if (isRest) {
                            val fullMeasure = node.firstChildElement("rest")?.getAttribute("measure") == "yes"
                            list += ScoreEvent.Rest(
                                durationTicks = duration,
                                noteType = type,
                                dots = dots,
                                isFullMeasure = fullMeasure,
                                tuplet = tupletInfo,
                                tupletMarks = tupletMarks,
                                hasFermata = hasFermata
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
                            val unpitchedSpec = if (unpitchedElem != null) {
                                UnpitchedSpec(
                                    displayStep = step,
                                    displayOctave = octave,
                                    notehead = node.firstChildText("notehead")?.trim()?.takeIf { it.isNotEmpty() },
                                    midiUnpitched = 38, // sera résolu via score-instrument si présent
                                    instrumentId = node.firstChildElement("instrument")?.getAttribute("id")?.takeIf { it.isNotBlank() },
                                    stemDirection = node.firstChildText("stem")?.trim()?.takeIf { it.isNotEmpty() }
                                )
                            } else null
                            val tiedElems = notationsElem?.childElements("tied").orEmpty()
                            val tieStart = node.childElements("tie").any { it.getAttribute("type") == "start" } ||
                                tiedElems.any { it.getAttribute("type") == "start" }
                            val tieStop = node.childElements("tie").any { it.getAttribute("type") == "stop" } ||
                                tiedElems.any { it.getAttribute("type") == "stop" }
                            val scoreNote = ScoreNote(
                                pitch = pitch,
                                tieStart = tieStart,
                                tieStop = tieStop,
                                unpitched = unpitchedSpec
                            )

                            if (isChord && list.isNotEmpty() && list.last() is ScoreEvent.NoteGroup) {
                                val prev = list.removeAt(list.lastIndex) as ScoreEvent.NoteGroup
                                list += prev.copy(
                                    notes = prev.notes + scoreNote,
                                    slurs = if (slurs.isEmpty()) prev.slurs else prev.slurs + slurs
                                )
                            } else {
                                list += ScoreEvent.NoteGroup(
                                    notes = listOf(scoreNote),
                                    durationTicks = duration,
                                    noteType = type,
                                    dots = dots,
                                    graceType = graceType,
                                    tuplet = tupletInfo,
                                    tupletMarks = tupletMarks,
                                    slurs = slurs,
                                    articulations = articulations,
                                    ornaments = ornamentsList,
                                    hasFermata = hasFermata,
                                    tremolo = tremoloStrokes,
                                    glissandoType = glissandoType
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
            barStyleRight = barStyleRight,
            rehearsalMark = rehearsalMark,
            directions = directions,
            voices = voices,
            clefSign = clefSign,
            clefLine = clefLine,
            clefOctaveChange = clefOctaveChange,
            transposeChromatic = transposeChromatic,
            transposeDiatonic = transposeDiatonic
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
