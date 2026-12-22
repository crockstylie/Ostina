package fr.antoinehory.ostinati.domain.music

import fr.antoinehory.ostinati.domain.model.PitchValue
import fr.antoinehory.ostinati.domain.parser.childElements
import fr.antoinehory.ostinati.domain.parser.firstChildElement
import fr.antoinehory.ostinati.domain.parser.firstChildText
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.io.StringWriter
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/** Mode de transposition supporté par [MusicXmlTransposer] (ADR-016). */
sealed interface TransposeMode {
    /**
     * Mode Instrument (par piste) : transforme l'écriture visuelle de [targetPartId]
     * (`<pitch>`, `<key>`, `<clef>`, `<accidental>`) et met à jour `<transpose>`
     * afin que Verovio `renderToMIDI()` continue de jouer les **sons réels (concert)**.
     */
    data class Instrument(
        val targetPartId: String,
        val sourceInstrument: InstrumentProfile,
        val targetInstrument: InstrumentProfile,
        val octaveShift: Int = 0
    ) : TransposeMode

    /**
     * Mode Global (`-12..+12` demi-tons) : transpose toutes les pistes mélodiques
     * (gravure + audio) et les accords `<harmony>`, en excluant automatiquement les percussions.
     */
    data class Global(
        val semitones: Int
    ) : TransposeMode
}

/** Résultat détaillé d'une transformation MusicXML *in-place*. */
data class TransposeResult(
    val xml: String,
    val deltaSemitones: Int,
    val deltaDiatonic: Int,
    val sourceKeyFifths: Int,
    val targetKeyFifths: Int,
    val sourceClef: ClefSpec? = null,
    val targetClef: ClefSpec? = null,
    val tessituraReport: TessituraReport? = null,
    val transposedPartsCount: Int = 0,
    val skippedPercussionPartsCount: Int = 0
)

/**
 * Transposeur MusicXML **DOM in-place SANS PERTE** (ADR-016).
 * Préserve intégralement les nuances, liaisons, articulations, paroles, doigtés et mise en page Verovio.
 */
object MusicXmlTransposer {

    fun transpose(
        xml: String,
        mode: TransposeMode,
        enharmonicPreference: EnharmonicPreference = EnharmonicPreference.AUTO
    ): TransposeResult {
        val doc = parseDom(xml)
        val root = doc.documentElement
        val percussionPartIds = findPercussionPartIds(root)
        val parts = root.childElements("part")

        var deltaSemitones = 0
        var deltaDiatonic = 0
        var sourceKeyFifths = 0
        var targetKeyFifths = 0
        var sourceClef: ClefSpec? = null
        var targetClef: ClefSpec? = null
        var transposedCount = 0
        var skippedPercCount = 0
        var tessituraReport: TessituraReport? = null

        when (mode) {
            is TransposeMode.Global -> {
                val interval = PitchMath.intervalForSemitones(mode.semitones, enharmonicPreference)
                deltaSemitones = interval.first
                deltaDiatonic = interval.second
                val baseFifthsDelta = PitchMath.fifthsDelta(deltaSemitones, deltaDiatonic)

                for (partElem in parts) {
                    val partId = partElem.getAttribute("id")
                    if (partId in percussionPartIds || partHasUnpitchedNotes(partElem)) {
                        skippedPercCount++
                        continue
                    }
                    val partResult = transposePartInPlace(
                        doc = doc,
                        partElem = partElem,
                        deltaSemitones = deltaSemitones,
                        deltaDiatonic = deltaDiatonic,
                        fifthsDelta = baseFifthsDelta,
                        enharmonicPreference = enharmonicPreference,
                        newClef = null,
                        writtenTransposeForConcertAudio = null,
                        transposeHarmony = true
                    )
                    if (transposedCount == 0) {
                        sourceKeyFifths = partResult.firstSourceKey
                        targetKeyFifths = partResult.firstTargetKey
                    }
                    transposedCount++
                }
            }

            is TransposeMode.Instrument -> {
                val targetPart = parts.firstOrNull { it.getAttribute("id") == mode.targetPartId }
                    ?: parts.firstOrNull { it.getAttribute("id") !in percussionPartIds }
                if (targetPart != null) {
                    deltaSemitones = mode.targetInstrument.writtenOffsetSemitones -
                        mode.sourceInstrument.writtenOffsetSemitones +
                        mode.octaveShift * 12
                    deltaDiatonic = mode.targetInstrument.writtenOffsetDiatonic -
                        mode.sourceInstrument.writtenOffsetDiatonic +
                        mode.octaveShift * 7
                    val rawFifthsDelta = PitchMath.fifthsDelta(deltaSemitones, deltaDiatonic)

                    sourceClef = readInitialClef(targetPart) ?: mode.sourceInstrument.defaultClef
                    targetClef = mode.targetInstrument.defaultClef

                    // Extrait les notes en MIDI concert pour le rapport de tessiture AVANT modification
                    val concertNotes = extractConcertNotes(targetPart, mode.sourceInstrument.writtenOffsetSemitones)
                    tessituraReport = TessituraAnalyzer.analyze(
                        concertNotes = concertNotes,
                        targetInstrument = mode.targetInstrument,
                        appliedOctaveShift = mode.octaveShift
                    )

                    // Pour garder l'audio concert juste avec les autres pistes :
                    // sounding = written + transpose => transpose = -(target.writtenOffset + octaveShift)
                    val concertAudioTranspose = if (
                        mode.targetInstrument.writtenOffsetSemitones != 0 ||
                        mode.targetInstrument.writtenOffsetDiatonic != 0 ||
                        mode.octaveShift != 0
                    ) {
                        (-mode.targetInstrument.writtenOffsetDiatonic - mode.octaveShift * 7) to
                            (-mode.targetInstrument.writtenOffsetSemitones - mode.octaveShift * 12)
                    } else {
                        0 to 0
                    }

                    val partResult = transposePartInPlace(
                        doc = doc,
                        partElem = targetPart,
                        deltaSemitones = deltaSemitones,
                        deltaDiatonic = deltaDiatonic,
                        fifthsDelta = rawFifthsDelta,
                        enharmonicPreference = enharmonicPreference,
                        newClef = targetClef,
                        writtenTransposeForConcertAudio = concertAudioTranspose,
                        transposeHarmony = false
                    )
                    sourceKeyFifths = partResult.firstSourceKey
                    targetKeyFifths = partResult.firstTargetKey
                    transposedCount = 1
                }
            }
        }

        return TransposeResult(
            xml = serializeDom(doc),
            deltaSemitones = deltaSemitones,
            deltaDiatonic = deltaDiatonic,
            sourceKeyFifths = sourceKeyFifths,
            targetKeyFifths = targetKeyFifths,
            sourceClef = sourceClef,
            targetClef = targetClef,
            tessituraReport = tessituraReport,
            transposedPartsCount = transposedCount,
            skippedPercussionPartsCount = skippedPercCount
        )
    }

    /** Extrait les notes concert `(measureNumber, concertMidi)` d'une piste par son ID. */
    fun extractConcertNotesForPart(
        xml: String,
        partId: String,
        fallbackWrittenOffsetSemitones: Int = 0
    ): List<Pair<Int, Int>> {
        val doc = parseDom(xml)
        val partElem = doc.documentElement.childElements("part")
            .firstOrNull { it.getAttribute("id") == partId }
            ?: return emptyList()
        return extractConcertNotes(partElem, fallbackWrittenOffsetSemitones)
    }

    /** Lit le `<transpose><chromatic>` initial d'une piste (0 si absent). */
    fun readInitialTransposeChromatic(xml: String, partId: String): Int {
        val doc = parseDom(xml)
        val partElem = doc.documentElement.childElements("part")
            .firstOrNull { it.getAttribute("id") == partId }
            ?: return 0
        for (m in partElem.childElements("measure")) {
            val ch = m.firstChildElement("attributes")
                ?.firstChildElement("transpose")
                ?.firstChildText("chromatic")
                ?.toIntOrNull()
            if (ch != null) return ch
        }
        return 0
    }

    private data class PartTransposeStats(
        val firstSourceKey: Int,
        val firstTargetKey: Int
    )

    private fun transposePartInPlace(
        doc: Document,
        partElem: Element,
        deltaSemitones: Int,
        deltaDiatonic: Int,
        fifthsDelta: Int,
        enharmonicPreference: EnharmonicPreference,
        newClef: ClefSpec?,
        writtenTransposeForConcertAudio: Pair<Int, Int>?,
        transposeHarmony: Boolean
    ): PartTransposeStats {
        var firstSourceKey = 0
        var firstTargetKey = 0
        var capturedKey = false
        var currentTargetKeyFifths = 0
        var effectiveDeltaDiatonic = deltaDiatonic
        val tracker = PitchMath.MeasureAccidentalTracker(0)
        var clefUpdated = false
        var transposeTagUpdated = false

        val measures = partElem.childElements("measure")
        for ((mIdx, mElem) in measures.withIndex()) {
            val attrs = mElem.firstChildElement("attributes")
            if (attrs != null) {
                // 1. Armure <key><fifths>
                val keyElem = attrs.firstChildElement("key")
                val fifthsElem = keyElem?.firstChildElement("fifths")
                if (fifthsElem != null) {
                    val srcFifths = fifthsElem.textContent?.trim()?.toIntOrNull() ?: 0
                    val (normFifths, enharmonicDiatonicShift) = PitchMath.normalizeKeyFifths(
                        srcFifths + fifthsDelta,
                        enharmonicPreference
                    )
                    effectiveDeltaDiatonic = deltaDiatonic + enharmonicDiatonicShift
                    currentTargetKeyFifths = normFifths
                    fifthsElem.textContent = normFifths.toString()
                    if (!capturedKey) {
                        firstSourceKey = srcFifths
                        firstTargetKey = normFifths
                        capturedKey = true
                    }
                } else if (mIdx == 0 && fifthsDelta != 0) {
                    val (normFifths, enharmonicDiatonicShift) = PitchMath.normalizeKeyFifths(
                        fifthsDelta,
                        enharmonicPreference
                    )
                    effectiveDeltaDiatonic = deltaDiatonic + enharmonicDiatonicShift
                    currentTargetKeyFifths = normFifths
                    val newKey = doc.createElement("key")
                    val newFifths = doc.createElement("fifths")
                    newFifths.textContent = normFifths.toString()
                    newKey.appendChild(newFifths)
                    val insertBefore = attrs.firstChildElement("time") ?: attrs.firstChildElement("clef")
                    if (insertBefore != null) attrs.insertBefore(newKey, insertBefore) else attrs.appendChild(newKey)
                    firstSourceKey = 0
                    firstTargetKey = normFifths
                    capturedKey = true
                }

                // 2. Clé <clef> (mode Instrument uniquement)
                if (newClef != null && !clefUpdated) {
                    val clefElem = attrs.firstChildElement("clef")
                    if (clefElem != null) {
                        updateClefElement(doc, clefElem, newClef)
                        clefUpdated = true
                    } else if (mIdx == 0) {
                        val created = doc.createElement("clef")
                        updateClefElement(doc, created, newClef)
                        attrs.appendChild(created)
                        clefUpdated = true
                    }
                }

                // 3. Balise <transpose> (mode Instrument uniquement -> garde l'audio concert juste)
                if (writtenTransposeForConcertAudio != null) {
                    val trElem = attrs.firstChildElement("transpose")
                    if (trElem != null) {
                        setOrAppendChildText(doc, trElem, "diatonic", writtenTransposeForConcertAudio.first.toString())
                        setOrAppendChildText(doc, trElem, "chromatic", writtenTransposeForConcertAudio.second.toString())
                        // Supprimer octave-change car déjà intégré dans chromatic/diatonic
                        trElem.firstChildElement("octave-change")?.let { trElem.removeChild(it) }
                        transposeTagUpdated = true
                    } else if (mIdx == 0 && (writtenTransposeForConcertAudio.first != 0 || writtenTransposeForConcertAudio.second != 0)) {
                        val created = doc.createElement("transpose")
                        setOrAppendChildText(doc, created, "diatonic", writtenTransposeForConcertAudio.first.toString())
                        setOrAppendChildText(doc, created, "chromatic", writtenTransposeForConcertAudio.second.toString())
                        attrs.appendChild(created)
                        transposeTagUpdated = true
                    }
                }
            } else if (mIdx == 0 && (fifthsDelta != 0 || newClef != null || writtenTransposeForConcertAudio != null)) {
                val createdAttrs = doc.createElement("attributes")
                if (fifthsDelta != 0) {
                    val (normFifths, enharmonicDiatonicShift) = PitchMath.normalizeKeyFifths(
                        fifthsDelta,
                        enharmonicPreference
                    )
                    effectiveDeltaDiatonic = deltaDiatonic + enharmonicDiatonicShift
                    currentTargetKeyFifths = normFifths
                    val k = doc.createElement("key")
                    setOrAppendChildText(doc, k, "fifths", normFifths.toString())
                    createdAttrs.appendChild(k)
                    firstSourceKey = 0
                    firstTargetKey = normFifths
                    capturedKey = true
                }
                if (newClef != null && !clefUpdated) {
                    val c = doc.createElement("clef")
                    updateClefElement(doc, c, newClef)
                    createdAttrs.appendChild(c)
                    clefUpdated = true
                }
                if (writtenTransposeForConcertAudio != null && !transposeTagUpdated &&
                    (writtenTransposeForConcertAudio.first != 0 || writtenTransposeForConcertAudio.second != 0)
                ) {
                    val t = doc.createElement("transpose")
                    setOrAppendChildText(doc, t, "diatonic", writtenTransposeForConcertAudio.first.toString())
                    setOrAppendChildText(doc, t, "chromatic", writtenTransposeForConcertAudio.second.toString())
                    createdAttrs.appendChild(t)
                    transposeTagUpdated = true
                }
                mElem.insertBefore(createdAttrs, mElem.firstChild)
            }

            // Réinitialise l'état des altérations accidentelles à chaque barre de mesure
            tracker.reset(currentTargetKeyFifths)

            // Parcours séquentiel des enfants directs pour préserver l'ordre temporel exact
            var node: Node? = mElem.firstChild
            while (node != null) {
                if (node is Element) {
                    when (node.tagName) {
                        "note" -> {
                            val pitchElem = node.firstChildElement("pitch")
                            if (pitchElem != null) {
                                val srcStep = pitchElem.firstChildText("step")?.firstOrNull()?.uppercaseChar() ?: 'C'
                                val srcAlter = pitchElem.firstChildText("alter")?.toDoubleOrNull()?.toInt() ?: 0
                                val srcOctave = pitchElem.firstChildText("octave")?.toIntOrNull() ?: 4
                                val transposed = PitchMath.transposePitch(
                                    pitch = PitchValue(srcStep, srcAlter, srcOctave),
                                    deltaSemitones = deltaSemitones,
                                    deltaDiatonic = effectiveDeltaDiatonic
                                )
                                setOrAppendChildText(doc, pitchElem, "step", transposed.step.toString())
                                if (transposed.alter != 0) {
                                    // Respecte l'ordre strict MusicXML : <step> <alter> <octave>
                                    val existingAlter = pitchElem.firstChildElement("alter")
                                    if (existingAlter != null) {
                                        existingAlter.textContent = transposed.alter.toString()
                                    } else {
                                        val alterElem = doc.createElement("alter")
                                        alterElem.textContent = transposed.alter.toString()
                                        val octaveElem = pitchElem.firstChildElement("octave")
                                        if (octaveElem != null) {
                                            pitchElem.insertBefore(alterElem, octaveElem)
                                        } else {
                                            pitchElem.appendChild(alterElem)
                                        }
                                    }
                                } else {
                                    pitchElem.firstChildElement("alter")?.let { pitchElem.removeChild(it) }
                                }
                                setOrAppendChildText(doc, pitchElem, "octave", transposed.octave.toString())

                                // Met à jour <accidental> de façon exacte selon l'armure cible et la mesure
                                val neededAcc = tracker.resolveAccidental(transposed)
                                val existingAcc = node.firstChildElement("accidental")
                                if (neededAcc != null) {
                                    if (existingAcc != null) {
                                        existingAcc.textContent = neededAcc
                                    } else {
                                        val accElem = doc.createElement("accidental")
                                        accElem.textContent = neededAcc
                                        val insertBefore = node.firstChildElement("time-modification")
                                            ?: node.firstChildElement("stem")
                                            ?: node.firstChildElement("notehead")
                                            ?: node.firstChildElement("beam")
                                            ?: node.firstChildElement("notations")
                                            ?: node.firstChildElement("lyric")
                                        if (insertBefore != null) {
                                            node.insertBefore(accElem, insertBefore)
                                        } else {
                                            node.appendChild(accElem)
                                        }
                                    }
                                } else if (existingAcc != null) {
                                    node.removeChild(existingAcc)
                                }
                            }
                        }

                        "harmony" -> if (transposeHarmony) {
                            transposeHarmonyElement(doc, node, deltaSemitones, effectiveDeltaDiatonic)
                        }
                    }
                }
                node = node.nextSibling
            }
        }

        return PartTransposeStats(firstSourceKey = firstSourceKey, firstTargetKey = firstTargetKey)
    }

    private fun transposeHarmonyElement(
        doc: Document,
        harmonyElem: Element,
        deltaSemitones: Int,
        deltaDiatonic: Int
    ) {
        harmonyElem.firstChildElement("root")?.let { rootElem ->
            val step = rootElem.firstChildText("root-step")?.firstOrNull()?.uppercaseChar() ?: return@let
            val alter = rootElem.firstChildText("root-alter")?.toDoubleOrNull()?.toInt() ?: 0
            val transposed = PitchMath.transposePitch(PitchValue(step, alter, 4), deltaSemitones, deltaDiatonic)
            setOrAppendChildText(doc, rootElem, "root-step", transposed.step.toString())
            if (transposed.alter != 0) {
                setOrAppendChildText(doc, rootElem, "root-alter", transposed.alter.toString())
            } else {
                rootElem.firstChildElement("root-alter")?.let { rootElem.removeChild(it) }
            }
        }
        harmonyElem.firstChildElement("bass")?.let { bassElem ->
            val step = bassElem.firstChildText("bass-step")?.firstOrNull()?.uppercaseChar() ?: return@let
            val alter = bassElem.firstChildText("bass-alter")?.toDoubleOrNull()?.toInt() ?: 0
            val transposed = PitchMath.transposePitch(PitchValue(step, alter, 3), deltaSemitones, deltaDiatonic)
            setOrAppendChildText(doc, bassElem, "bass-step", transposed.step.toString())
            if (transposed.alter != 0) {
                setOrAppendChildText(doc, bassElem, "bass-alter", transposed.alter.toString())
            } else {
                bassElem.firstChildElement("bass-alter")?.let { bassElem.removeChild(it) }
            }
        }
    }

    private fun updateClefElement(doc: Document, clefElem: Element, clef: ClefSpec) {
        setOrAppendChildText(doc, clefElem, "sign", clef.sign)
        setOrAppendChildText(doc, clefElem, "line", clef.line.toString())
        if (clef.octaveChange != 0) {
            setOrAppendChildText(doc, clefElem, "clef-octave-change", clef.octaveChange.toString())
        } else {
            clefElem.firstChildElement("clef-octave-change")?.let { clefElem.removeChild(it) }
        }
    }

    private fun readInitialClef(partElem: Element): ClefSpec? {
        for (m in partElem.childElements("measure")) {
            val clefElem = m.firstChildElement("attributes")?.firstChildElement("clef") ?: continue
            val sign = clefElem.firstChildText("sign")?.trim()?.ifBlank { "G" } ?: "G"
            val line = clefElem.firstChildText("line")?.toIntOrNull() ?: if (sign == "F") 4 else 2
            val oct = clefElem.firstChildText("clef-octave-change")?.toIntOrNull() ?: 0
            return ClefSpec(sign = sign, line = line, octaveChange = oct)
        }
        return null
    }

    private fun extractConcertNotes(partElem: Element, fallbackWrittenOffsetSemitones: Int): List<Pair<Int, Int>> {
        val result = mutableListOf<Pair<Int, Int>>()
        var activeTransposeChromatic: Int? = null

        for ((mIdx, mElem) in partElem.childElements("measure").withIndex()) {
            val mNum = mElem.getAttribute("number").toIntOrNull() ?: (mIdx + 1)
            mElem.firstChildElement("attributes")?.firstChildElement("transpose")?.let { tr ->
                val chrom = tr.firstChildText("chromatic")?.toIntOrNull() ?: 0
                val oct = tr.firstChildText("octave-change")?.toIntOrNull() ?: 0
                activeTransposeChromatic = chrom + oct * 12
            }
            val writtenToConcertDelta = activeTransposeChromatic ?: (-fallbackWrittenOffsetSemitones)

            for (noteElem in mElem.childElements("note")) {
                val pitchElem = noteElem.firstChildElement("pitch") ?: continue
                val step = pitchElem.firstChildText("step")?.firstOrNull()?.uppercaseChar() ?: continue
                val alter = pitchElem.firstChildText("alter")?.toDoubleOrNull()?.toInt() ?: 0
                val octave = pitchElem.firstChildText("octave")?.toIntOrNull() ?: 4
                val writtenMidi = PitchMath.toMidi(PitchValue(step, alter, octave))
                result.add(mNum to (writtenMidi + writtenToConcertDelta))
            }
        }
        return result
    }

    private fun findPercussionPartIds(root: Element): Set<String> {
        val partList = root.firstChildElement("part-list") ?: return emptySet()
        val result = mutableSetOf<String>()
        for (sp in partList.childElements("score-part")) {
            val id = sp.getAttribute("id")
            val channel = sp.firstChildElement("midi-instrument")?.firstChildText("midi-channel")?.toIntOrNull()
            if (channel == 10) result.add(id)
        }
        return result
    }

    private fun partHasUnpitchedNotes(partElem: Element): Boolean {
        for (m in partElem.childElements("measure")) {
            for (note in m.childElements("note")) {
                if (note.firstChildElement("unpitched") != null) return true
            }
        }
        return false
    }

    private fun setOrAppendChildText(doc: Document, parent: Element, tagName: String, value: String) {
        val existing = parent.firstChildElement(tagName)
        if (existing != null) {
            existing.textContent = value
        } else {
            val created = doc.createElement(tagName)
            created.textContent = value
            parent.appendChild(created)
        }
    }

    private fun parseDom(xml: String): Document {
        val clean = xml.trimStart('\uFEFF')
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val builder = factory.newDocumentBuilder().apply {
            setEntityResolver { _, _ -> InputSource(StringReader("")) }
        }
        return builder.parse(InputSource(StringReader(clean)))
    }

    private fun serializeDom(doc: Document): String {
        val transformer = TransformerFactory.newInstance().newTransformer().apply {
            setOutputProperty(OutputKeys.ENCODING, "UTF-8")
            setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no")
            setOutputProperty(OutputKeys.INDENT, "no")
        }
        val sw = StringWriter()
        transformer.transform(DOMSource(doc), StreamResult(sw))
        return sw.toString()
    }
}
