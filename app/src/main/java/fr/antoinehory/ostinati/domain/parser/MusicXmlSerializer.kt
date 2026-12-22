package fr.antoinehory.ostinati.domain.parser

import fr.antoinehory.ostinati.domain.model.MeasureDirection
import fr.antoinehory.ostinati.domain.model.ScoreDocument
import fr.antoinehory.ostinati.domain.model.ScoreEvent

/**
 * Sérialiseur déterministe générant du MusicXML 3.1 `score-partwise` canonique
 * depuis un [ScoreDocument] pur Kotlin.
 */
object MusicXmlSerializer {

    fun serialize(document: ScoreDocument): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<score-partwise version="3.1">""")
        appendLine("""  <work><work-title>${escapeXml(document.title)}</work-title></work>""")
        if (document.composer.isNotBlank()) {
            appendLine("""  <identification><creator type="composer">${escapeXml(document.composer)}</creator></identification>""")
        }
        appendLine("""  <part-list>""")
        for (part in document.parts) {
            val info = part.info
            appendLine("""    <score-part id="${escapeXml(info.partId)}">""")
            appendLine("""      <part-name>${escapeXml(info.name)}</part-name>""")
            if (info.shortName != info.name) {
                appendLine("""      <part-abbreviation>${escapeXml(info.shortName)}</part-abbreviation>""")
            }
            if (info.isPercussion) {
                val mergedDrums = linkedMapOf<Int, fr.antoinehory.ostinati.domain.model.DrumInstrumentSpec>()
                info.drumInstruments.forEach { mergedDrums[it.midiPitch] = it }
                for (m in part.measures) {
                    for (evs in m.voices.values) {
                        for (ev in evs) {
                            if (ev is ScoreEvent.NoteGroup) {
                                for (note in ev.notes) {
                                    val unp = note.unpitched ?: continue
                                    val midi0 = (unp.midiUnpitched - 1).coerceIn(0, 127)
                                    if (midi0 !in mergedDrums) {
                                        mergedDrums[midi0] = DrumKitMapping.defaultGmDrum(midi0, info.staffLines)
                                    }
                                }
                            }
                        }
                    }
                }
                if (mergedDrums.isNotEmpty()) {
                    for (drum in mergedDrums.values) {
                        val instId = "${escapeXml(info.partId)}-D${drum.midiPitch}"
                        appendLine("""      <score-instrument id="$instId">""")
                        appendLine("""        <instrument-name>${escapeXml(drum.name)}</instrument-name>""")
                        appendLine("""      </score-instrument>""")
                    }
                    for (drum in mergedDrums.values) {
                        val instId = "${escapeXml(info.partId)}-D${drum.midiPitch}"
                        val midiUnpitched1Based = (drum.midiPitch + 1).coerceIn(1, 128)
                        appendLine("""      <midi-instrument id="$instId">""")
                        appendLine("""        <midi-channel>10</midi-channel>""")
                        appendLine("""        <midi-program>1</midi-program>""")
                        appendLine("""        <midi-unpitched>$midiUnpitched1Based</midi-unpitched>""")
                        appendLine("""      </midi-instrument>""")
                    }
                } else {
                    appendLine("""      <midi-instrument id="${escapeXml(info.partId)}-I1">""")
                    appendLine("""        <midi-channel>10</midi-channel>""")
                    appendLine("""        <midi-program>1</midi-program>""")
                    appendLine("""      </midi-instrument>""")
                }
            } else {
                appendLine("""      <midi-instrument id="${escapeXml(info.partId)}-I1">""")
                appendLine("""        <midi-channel>${info.midiChannel}</midi-channel>""")
                appendLine("""        <midi-program>${info.midiProgram + 1}</midi-program>""")
                appendLine("""      </midi-instrument>""")
            }
            appendLine("""    </score-part>""")
        }
        appendLine("""  </part-list>""")

        for (part in document.parts) {
            appendLine("""  <part id="${escapeXml(part.info.partId)}">""")
            var activeEndingNumber: String? = null
            for ((mIdx, measure) in part.measures.withIndex()) {
                val implicitAttr = if (mIdx == 0 && measure.actualDurationTicks != null) """ implicit="yes"""" else ""
                appendLine("""    <measure number="${measure.number}"$implicitAttr>""")
                if (measure.endingStartNumber != null) {
                    activeEndingNumber = measure.endingStartNumber
                }
                if (measure.startRepeat || measure.endingStartNumber != null) {
                    appendLine("""      <barline location="left">""")
                    if (measure.startRepeat) {
                        appendLine("""        <repeat direction="forward"/>""")
                    }
                    if (measure.endingStartNumber != null) {
                        val text = measure.endingText ?: "${measure.endingStartNumber}."
                        appendLine("""        <ending number="${escapeXml(measure.endingStartNumber)}" type="start">${escapeXml(text)}</ending>""")
                    }
                    appendLine("""      </barline>""")
                }
                val needsAttrs = mIdx == 0 || measure.keyFifths != null || measure.timeBeats != null ||
                    measure.clefSign != null || measure.transposeChromatic != null
                if (needsAttrs) {
                    appendLine("""      <attributes>""")
                    appendLine("""        <divisions>${measure.divisions}</divisions>""")
                    if (!part.info.isPercussion && (measure.keyFifths != null || mIdx == 0)) {
                        appendLine("""        <key><fifths>${measure.keyFifths ?: 0}</fifths></key>""")
                    }
                    if (measure.timeBeats != null && measure.timeBeatType != null) {
                        appendLine("""        <time><beats>${measure.timeBeats}</beats><beat-type>${measure.timeBeatType}</beat-type></time>""")
                    } else if (mIdx == 0) {
                        appendLine("""        <time><beats>4</beats><beat-type>4</beat-type></time>""")
                    }
                    if (mIdx == 0 || measure.clefSign != null) {
                        val sign = measure.clefSign ?: part.info.clefSign
                        val line = measure.clefLine ?: part.info.clefLine
                        val octChange = measure.clefOctaveChange ?: part.info.clefOctaveChange
                        appendLine("""        <clef>""")
                        appendLine("""          <sign>${escapeXml(sign)}</sign>""")
                        appendLine("""          <line>$line</line>""")
                        if (octChange != 0) {
                            appendLine("""          <clef-octave-change>$octChange</clef-octave-change>""")
                        }
                        appendLine("""        </clef>""")
                    }
                    if (mIdx == 0 && part.info.staffLines != 5) {
                        appendLine("""        <staff-details><staff-lines>${part.info.staffLines}</staff-lines></staff-details>""")
                    }
                    val trChromatic = measure.transposeChromatic ?: if (mIdx == 0) part.info.transposeChromatic else 0
                    val trDiatonic = measure.transposeDiatonic ?: if (mIdx == 0) part.info.transposeDiatonic else 0
                    if (!part.info.isPercussion && (trChromatic != 0 || trDiatonic != 0)) {
                        appendLine("""        <transpose>""")
                        appendLine("""          <diatonic>$trDiatonic</diatonic>""")
                        appendLine("""          <chromatic>$trChromatic</chromatic>""")
                        appendLine("""        </transpose>""")
                    }
                    appendLine("""      </attributes>""")
                }
                if (measure.rehearsalMark != null) {
                    appendLine("""      <direction placement="above"><direction-type><rehearsal>${escapeXml(measure.rehearsalMark)}</rehearsal></direction-type></direction>""")
                }
                if (measure.tempoBpm != null) {
                    appendLine("""      <direction placement="above"><sound tempo="${measure.tempoBpm}"/></direction>""")
                }

                val sortedVoices = measure.voices.toSortedMap()
                val dirsByEvent = measure.directions.groupBy { it.beforeEventIndex }
                var prevVoiceDuration = 0
                for ((voiceNum, events) in sortedVoices) {
                    if (prevVoiceDuration > 0) {
                        appendLine("""      <backup><duration>$prevVoiceDuration</duration></backup>""")
                    }
                    events.forEachIndexed { evIdx, event ->
                        if (voiceNum == 1) {
                            dirsByEvent[evIdx]?.forEach { appendDirection(it) }
                        }
                        when (event) {
                            is ScoreEvent.Rest -> {
                                if (event.isSpacer) {
                                    appendLine("""      <forward><duration>${event.durationTicks}</duration></forward>""")
                                } else {
                                    appendLine("""      <note>""")
                                    if (event.isFullMeasure) {
                                        appendLine("""        <rest measure="yes"/>""")
                                        appendLine("""        <duration>${event.durationTicks}</duration>""")
                                        appendLine("""        <voice>$voiceNum</voice>""")
                                    } else {
                                        appendLine("""        <rest/>""")
                                        appendLine("""        <duration>${event.durationTicks}</duration>""")
                                        appendLine("""        <voice>$voiceNum</voice>""")
                                        appendLine("""        <type>${event.noteType}</type>""")
                                    }
                                repeat(event.dots) { appendLine("""        <dot/>""") }
                                event.tuplet?.let { t ->
                                    appendLine("""        <time-modification>""")
                                    appendLine("""          <actual-notes>${t.actualNotes}</actual-notes>""")
                                    appendLine("""          <normal-notes>${t.normalNotes}</normal-notes>""")
                                    if (!t.normalType.isNullOrBlank()) {
                                        appendLine("""          <normal-type>${escapeXml(t.normalType)}</normal-type>""")
                                    }
                                    appendLine("""        </time-modification>""")
                                }
                                if (event.tupletMarks.isNotEmpty() || event.hasFermata) {
                                    appendLine("""        <notations>""")
                                    for (tm in event.tupletMarks) {
                                        appendLine("""          <tuplet type="${tm.type}" number="${tm.number}"/>""")
                                    }
                                    if (event.hasFermata) appendLine("""          <fermata/>""")
                                    appendLine("""        </notations>""")
                                }
                                appendLine("""      </note>""")
                                }
                            }
                            is ScoreEvent.NoteGroup -> {
                                val isGrace = event.graceType != null
                                event.notes.forEachIndexed { nIdx, scoreNote ->
                                    val pitch = scoreNote.pitch
                                    appendLine("""      <note>""")
                                    if (isGrace) {
                                        if (event.graceType.slash) {
                                            appendLine("""        <grace slash="yes"/>""")
                                        } else {
                                            appendLine("""        <grace/>""")
                                        }
                                    }
                                    if (nIdx > 0) appendLine("""        <chord/>""")
                                    val unp = scoreNote.unpitched
                                    if (unp != null) {
                                        appendLine("""        <unpitched>""")
                                        appendLine("""          <display-step>${unp.displayStep}</display-step>""")
                                        appendLine("""          <display-octave>${unp.displayOctave}</display-octave>""")
                                        appendLine("""        </unpitched>""")
                                    } else {
                                        appendLine("""        <pitch>""")
                                        appendLine("""          <step>${pitch.step}</step>""")
                                        if (pitch.alter != 0) appendLine("""          <alter>${pitch.alter}</alter>""")
                                        appendLine("""          <octave>${pitch.octave}</octave>""")
                                        appendLine("""        </pitch>""")
                                    }
                                    // Les petites notes (grace notes) ne doivent JAMAIS porter de <duration>
                                    if (!isGrace) {
                                        appendLine("""        <duration>${event.durationTicks}</duration>""")
                                    }
                                    if (unp?.instrumentId != null) {
                                        appendLine("""        <instrument id="${escapeXml(unp.instrumentId)}"/>""")
                                    }
                                    if (scoreNote.tieStop) appendLine("""        <tie type="stop"/>""")
                                    if (scoreNote.tieStart) appendLine("""        <tie type="start"/>""")
                                    appendLine("""        <voice>$voiceNum</voice>""")
                                    appendLine("""        <type>${event.noteType}</type>""")
                                    repeat(event.dots) { appendLine("""        <dot/>""") }
                                    if (unp?.stemDirection != null && unp.stemDirection != "auto") {
                                        appendLine("""        <stem>${escapeXml(unp.stemDirection)}</stem>""")
                                    }
                                    if (unp?.notehead != null) {
                                        appendLine("""        <notehead>${escapeXml(unp.notehead)}</notehead>""")
                                    }
                                    if (!isGrace) {
                                        event.tuplet?.let { t ->
                                            appendLine("""        <time-modification>""")
                                            appendLine("""          <actual-notes>${t.actualNotes}</actual-notes>""")
                                            appendLine("""          <normal-notes>${t.normalNotes}</normal-notes>""")
                                            if (!t.normalType.isNullOrBlank()) {
                                                appendLine("""          <normal-type>${escapeXml(t.normalType)}</normal-type>""")
                                            }
                                            appendLine("""        </time-modification>""")
                                        }
                                    }
                                    val isMainNote = nIdx == 0
                                    val hasTies = scoreNote.tieStop || scoreNote.tieStart
                                    val hasNotations = hasTies || (isMainNote && (
                                        event.slurs.isNotEmpty() ||
                                            event.tupletMarks.isNotEmpty() ||
                                            event.articulations.isNotEmpty() ||
                                            event.ornaments.isNotEmpty() ||
                                            event.hasFermata ||
                                            event.tremolo != null ||
                                            event.glissandoType != null
                                        ))
                                    if (hasNotations) {
                                        appendLine("""        <notations>""")
                                        if (scoreNote.tieStop) appendLine("""          <tied type="stop"/>""")
                                        if (scoreNote.tieStart) appendLine("""          <tied type="start"/>""")
                                        if (isMainNote) {
                                            for (slur in event.slurs) {
                                                appendLine("""          <slur type="${slur.type}" number="${slur.number}"/>""")
                                            }
                                            for (tm in event.tupletMarks) {
                                                appendLine("""          <tuplet type="${tm.type}" number="${tm.number}"/>""")
                                            }
                                            if (event.articulations.isNotEmpty()) {
                                                appendLine("""          <articulations>""")
                                                for (art in event.articulations) {
                                                    appendLine("""            <${escapeXml(art)}/>""")
                                                }
                                                appendLine("""          </articulations>""")
                                            }
                                            if (event.ornaments.isNotEmpty() || event.tremolo != null) {
                                                appendLine("""          <ornaments>""")
                                                for (orn in event.ornaments) {
                                                    when (orn) {
                                                        "wavy-line-start" -> appendLine("""            <wavy-line type="start"/>""")
                                                        "wavy-line-stop" -> appendLine("""            <wavy-line type="stop"/>""")
                                                        else -> appendLine("""            <${escapeXml(orn)}/>""")
                                                    }
                                                }
                                                event.tremolo?.let { strokes ->
                                                    appendLine("""            <tremolo>$strokes</tremolo>""")
                                                }
                                                appendLine("""          </ornaments>""")
                                            }
                                            if (event.hasFermata) appendLine("""          <fermata/>""")
                                            event.glissandoType?.let { gt ->
                                                appendLine("""          <glissando type="$gt"/>""")
                                            }
                                        }
                                        appendLine("""        </notations>""")
                                    }
                                    appendLine("""      </note>""")
                                }
                            }
                        }
                    }
                    if (voiceNum == 1) {
                        dirsByEvent.filterKeys { it >= events.size }.values.flatten().forEach { appendDirection(it) }
                    }
                    // Les petites notes (grace notes) ont une durée de 0 tick (exclues de <backup>)
                    prevVoiceDuration = events.sumOf { ev ->
                        if (ev is ScoreEvent.NoteGroup && ev.graceType != null) 0 else ev.durationTicks
                    }
                }
                if (measure.endRepeat || measure.endingStopType != null || measure.barStyleRight != null) {
                    appendLine("""      <barline location="right">""")
                    measure.barStyleRight?.let { style ->
                        appendLine("""        <bar-style>${escapeXml(style)}</bar-style>""")
                    }
                    if (measure.endingStopType != null) {
                        val endNum = activeEndingNumber ?: measure.endingStartNumber ?: "1"
                        appendLine("""        <ending number="${escapeXml(endNum)}" type="${escapeXml(measure.endingStopType)}"/>""")
                        activeEndingNumber = null
                    }
                    if (measure.endRepeat) {
                        appendLine("""        <repeat direction="backward"/>""")
                    }
                    appendLine("""      </barline>""")
                }
                appendLine("""    </measure>""")
            }
            appendLine("""  </part>""")
        }
        appendLine("""</score-partwise>""")
    }

    private fun StringBuilder.appendDirection(dir: MeasureDirection) {
        when {
            dir.dynamic != null -> {
                appendLine("""      <direction placement="below"><direction-type><dynamics><${escapeXml(dir.dynamic)}/></dynamics></direction-type></direction>""")
            }
            dir.wedgeType != null -> {
                appendLine("""      <direction placement="below"><direction-type><wedge type="${escapeXml(dir.wedgeType)}"/></direction-type></direction>""")
            }
            dir.markerType == "segno" -> {
                appendLine("""      <direction placement="above"><direction-type><segno/></direction-type></direction>""")
            }
            dir.markerType == "coda" -> {
                appendLine("""      <direction placement="above"><direction-type><coda/></direction-type></direction>""")
            }
            dir.markerType == "fine" -> {
                appendLine("""      <direction placement="above"><direction-type><words>Fine</words></direction-type><sound fine="yes"/></direction>""")
            }
            dir.markerType == "tocoda" -> {
                appendLine("""      <direction placement="above"><direction-type><words>To Coda</words></direction-type><sound tocoda="yes"/></direction>""")
            }
            dir.jumpText != null -> {
                val soundTag = when (dir.jumpSoundAttr) {
                    "dacapo" -> """<sound dacapo="yes"/>"""
                    "dalsegno" -> """<sound dalsegno="yes"/>"""
                    else -> ""
                }
                appendLine("""      <direction placement="above"><direction-type><words>${escapeXml(dir.jumpText)}</words></direction-type>$soundTag</direction>""")
            }
        }
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
