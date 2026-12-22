package fr.antoinehory.ostina.domain.parser

import fr.antoinehory.ostina.domain.model.ScoreDocument
import fr.antoinehory.ostina.domain.model.ScoreEvent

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
            appendLine("""      <midi-instrument id="${escapeXml(info.partId)}-I1">""")
            appendLine("""        <midi-channel>${info.midiChannel}</midi-channel>""")
            appendLine("""        <midi-program>${info.midiProgram + 1}</midi-program>""")
            appendLine("""      </midi-instrument>""")
            appendLine("""    </score-part>""")
        }
        appendLine("""  </part-list>""")

        for (part in document.parts) {
            appendLine("""  <part id="${escapeXml(part.info.partId)}">""")
            for ((mIdx, measure) in part.measures.withIndex()) {
                appendLine("""    <measure number="${measure.number}">""")
                if (measure.startRepeat) {
                    appendLine("""      <barline location="left"><repeat direction="forward"/></barline>""")
                }
                val needsAttrs = mIdx == 0 || measure.keyFifths != null || measure.timeBeats != null
                if (needsAttrs) {
                    appendLine("""      <attributes>""")
                    appendLine("""        <divisions>${measure.divisions}</divisions>""")
                    if (measure.keyFifths != null || mIdx == 0) {
                        appendLine("""        <key><fifths>${measure.keyFifths ?: 0}</fifths></key>""")
                    }
                    if (measure.timeBeats != null && measure.timeBeatType != null) {
                        appendLine("""        <time><beats>${measure.timeBeats}</beats><beat-type>${measure.timeBeatType}</beat-type></time>""")
                    } else if (mIdx == 0) {
                        appendLine("""        <time><beats>4</beats><beat-type>4</beat-type></time>""")
                    }
                    if (mIdx == 0) {
                        appendLine("""        <clef><sign>${escapeXml(part.info.clefSign)}</sign><line>${part.info.clefLine}</line></clef>""")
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
                var prevVoiceDuration = 0
                for ((voiceNum, events) in sortedVoices) {
                    if (prevVoiceDuration > 0) {
                        appendLine("""      <backup><duration>$prevVoiceDuration</duration></backup>""")
                    }
                    for (event in events) {
                        when (event) {
                            is ScoreEvent.Rest -> {
                                appendLine("""      <note>""")
                                if (event.isFullMeasure) {
                                    appendLine("""        <rest measure="yes"/>""")
                                } else {
                                    appendLine("""        <rest/>""")
                                }
                                appendLine("""        <duration>${event.durationTicks}</duration>""")
                                appendLine("""        <voice>$voiceNum</voice>""")
                                appendLine("""        <type>${event.noteType}</type>""")
                                repeat(event.dots) { appendLine("""        <dot/>""") }
                                appendLine("""      </note>""")
                            }
                            is ScoreEvent.NoteGroup -> {
                                event.pitches.forEachIndexed { pIdx, pitch ->
                                    appendLine("""      <note>""")
                                    if (pIdx > 0) appendLine("""        <chord/>""")
                                    appendLine("""        <pitch>""")
                                    appendLine("""          <step>${pitch.step}</step>""")
                                    if (pitch.alter != 0) appendLine("""          <alter>${pitch.alter}</alter>""")
                                    appendLine("""          <octave>${pitch.octave}</octave>""")
                                    appendLine("""        </pitch>""")
                                    appendLine("""        <duration>${event.durationTicks}</duration>""")
                                    if (event.tieStart) appendLine("""        <tie type="start"/>""")
                                    if (event.tieStop) appendLine("""        <tie type="stop"/>""")
                                    appendLine("""        <voice>$voiceNum</voice>""")
                                    appendLine("""        <type>${event.noteType}</type>""")
                                    repeat(event.dots) { appendLine("""        <dot/>""") }
                                    appendLine("""      </note>""")
                                }
                            }
                        }
                    }
                    prevVoiceDuration = events.sumOf { it.durationTicks }
                }
                if (measure.endRepeat) {
                    appendLine("""      <barline location="right"><repeat direction="backward"/></barline>""")
                }
                appendLine("""    </measure>""")
            }
            appendLine("""  </part>""")
        }
        appendLine("""</score-partwise>""")
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
