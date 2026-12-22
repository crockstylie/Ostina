package fr.antoinehory.ostinati.domain.parser

import fr.antoinehory.ostinati.domain.model.PitchValue
import fr.antoinehory.ostinati.domain.model.ScoreDocument
import fr.antoinehory.ostinati.domain.model.ScoreEvent
import fr.antoinehory.ostinati.domain.model.ScoreMeasure
import fr.antoinehory.ostinati.domain.model.ScorePart
import fr.antoinehory.ostinati.domain.model.ScoreTrackInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicXmlSerializerTest {

    @Test
    fun `round-trips ScoreDocument through canonical MusicXML`() {
        val original = ScoreDocument(
            title = "Ostinati RoundTrip",
            composer = "Antoine",
            defaultTempoBpm = 104,
            parts = listOf(
                ScorePart(
                    info = ScoreTrackInfo(partId = "P1", name = "Clarinette", midiProgram = 71, midiChannel = 1),
                    measures = listOf(
                        ScoreMeasure(
                            number = 1,
                            divisions = 4,
                            keyFifths = 1,
                            timeBeats = 4,
                            timeBeatType = 4,
                            tempoBpm = 104,
                            rehearsalMark = "A",
                            voices = mapOf(
                                1 to listOf(
                                    ScoreEvent.NoteGroup(
                                        pitches = listOf(PitchValue('G', 0, 4)),
                                        durationTicks = 4,
                                        noteType = "quarter"
                                    )
                                )
                            )
                        )
                    )
                )
            )
        )

        val xml = MusicXmlSerializer.serialize(original)
        val parsed = MusicXmlParser.parse(xml)

        assertEquals(original.title, parsed.title)
        assertEquals(original.composer, parsed.composer)
        assertEquals(original.defaultTempoBpm, parsed.defaultTempoBpm)
        assertEquals(1, parsed.parts.size)
        assertEquals(71, parsed.parts[0].info.midiProgram)
        assertEquals("A", parsed.sections.first().label)
    }

    @Test
    fun `emits backup between multiple voices and preserves both on round-trip`() {
        val doc = ScoreDocument(
            title = "MultiVoice",
            parts = listOf(
                ScorePart(
                    info = ScoreTrackInfo(partId = "P1", name = "Piano"),
                    measures = listOf(
                        ScoreMeasure(
                            number = 1,
                            divisions = 480,
                            keyFifths = 0,
                            timeBeats = 4,
                            timeBeatType = 4,
                            voices = mapOf(
                                2 to listOf(
                                    ScoreEvent.NoteGroup(listOf(PitchValue('C', 0, 4)), 1920, "whole")
                                ),
                                1 to listOf(
                                    ScoreEvent.NoteGroup(listOf(PitchValue('G', 0, 4)), 960, "half"),
                                    ScoreEvent.NoteGroup(listOf(PitchValue('E', 0, 4)), 960, "half")
                                )
                            )
                        )
                    )
                )
            )
        )

        val xml = MusicXmlSerializer.serialize(doc)
        assertTrue("Expected <backup><duration>1920</duration></backup>", xml.contains("<backup><duration>1920</duration></backup>"))

        val parsed = MusicXmlParser.parse(xml)
        val m1 = parsed.parts[0].measures[0]
        assertEquals(2, m1.voices.size)
        assertEquals(2, m1.voices[1]!!.size)
        assertEquals(1, m1.voices[2]!!.size)
    }
}
