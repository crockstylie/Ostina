package fr.antoinehory.ostinati.domain

import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.domain.mixer.FocusModeState
import fr.antoinehory.ostinati.domain.mixer.MixerGainCalculator
import fr.antoinehory.ostinati.domain.mixer.TrackMixerState
import fr.antoinehory.ostinati.domain.model.ImportWarning
import fr.antoinehory.ostinati.domain.model.PitchValue
import fr.antoinehory.ostinati.domain.model.PracticePreset
import fr.antoinehory.ostinati.domain.model.PracticePresetCodec
import fr.antoinehory.ostinati.domain.model.ScoreEvent
import fr.antoinehory.ostinati.domain.model.ScoreMeasure
import fr.antoinehory.ostinati.domain.model.ScoreNote
import fr.antoinehory.ostinati.domain.model.ScorePart
import fr.antoinehory.ostinati.domain.model.ScoreTrackInfo
import fr.antoinehory.ostinati.domain.parser.MuseScoreParser
import fr.antoinehory.ostinati.domain.parser.ScoreArchiveExtractor
import fr.antoinehory.ostinati.domain.playback.AudioTrackDescriptor
import fr.antoinehory.ostinati.ui.components.GroupTagFilter
import fr.antoinehory.ostinati.ui.components.resolveIconRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.sqrt

class Lot10FeaturesTest {

    // --- 10.1 : Alignement pistes immuable + UTF-8 ---
    @Test
    fun `resolveMixerTracks preserves all canonical UTF-8 tracks when audio omits silent tracks`() {
        val docTracks = listOf(
            ScoreTrackInfo(partId = "P1", name = "Flûte 1"),
            ScoreTrackInfo(partId = "P2", name = "Mélodica"),
            ScoreTrackInfo(partId = "P3", name = "Saxophone Soprano 3"), // tacet
            ScoreTrackInfo(partId = "P4", name = "Trompette Si♭")
        )
        val audioTracks = listOf(
            AudioTrackDescriptor(trackIndex = 0, isDrum = false, midiTrackName = "Fl?te 1"),
            AudioTrackDescriptor(trackIndex = 1, isDrum = false, midiTrackName = "M?lodica"),
            AudioTrackDescriptor(trackIndex = 2, isDrum = false, midiTrackName = "Trompette Si?")
        )
        val resolved = MixerGainCalculator.resolveMixerTracks(docTracks, audioTracks)
        assertEquals(4, resolved.size)
        assertEquals("Flûte 1", resolved[0].name)
        assertEquals(0, resolved[0].audioTrackIndex)
        assertEquals("Mélodica", resolved[1].name)
        assertEquals(1, resolved[1].audioTrackIndex)
        assertEquals("Saxophone Soprano 3", resolved[2].name)
        assertNull(resolved[2].audioTrackIndex)
        assertEquals("Trompette Si♭", resolved[3].name)
        assertEquals(2, resolved[3].audioTrackIndex)
    }

    // --- 10.2 : sanitizeTies ---
    @Test
    fun `sanitizeTies cleans non-contiguous ties without losing notes and preserves valid ties`() {
        val c4 = PitchValue('C', 0, 4)
        val e4 = PitchValue('E', 0, 4)
        val part = ScorePart(
            info = ScoreTrackInfo(partId = "P1", name = "Trumpet"),
            measures = listOf(
                ScoreMeasure(
                    number = 1,
                    divisions = 480,
                    voices = mapOf(
                        1 to listOf(
                            // Valid tie C4 -> C4
                            ScoreEvent.NoteGroup(listOf(ScoreNote(c4, tieStart = true)), 480),
                            ScoreEvent.NoteGroup(listOf(ScoreNote(c4, tieStop = true)), 480),
                            // Invalid tie C4 -> E4 (cross-pitch)
                            ScoreEvent.NoteGroup(listOf(ScoreNote(c4, tieStart = true)), 480),
                            ScoreEvent.NoteGroup(listOf(ScoreNote(e4, tieStop = true)), 480)
                        )
                    )
                )
            )
        )
        val warnings = mutableListOf<ImportWarning>()
        val result = MuseScoreParser.sanitizeTies(listOf(part), warnings)
        val evs = result.first().measures.first().voices[1]!!.filterIsInstance<ScoreEvent.NoteGroup>()
        assertEquals("No note must be dropped", 4, evs.size)
        assertTrue(evs[0].notes.first().tieStart)
        assertTrue(evs[1].notes.first().tieStop)
        assertFalse(evs[2].notes.first().tieStart)
        assertFalse(evs[3].notes.first().tieStop)
        assertTrue(warnings.any { it.code == "SANITIZED_TIES" })
    }

    // --- 10.4 : Icônes percussions ---
    @Test
    fun `roto-toms and GM 117 resolve to percussion icon`() {
        val bySoundId = ScoreTrackInfo(
            partId = "P1",
            name = "Low Roto-toms",
            isPercussion = false,
            instrumentSoundId = "drum.rototom"
        )
        val byGm = ScoreTrackInfo(
            partId = "P2",
            name = "Melodic Tom",
            isPercussion = false,
            midiProgram = 117
        )
        val byName = ScoreTrackInfo(
            partId = "P3",
            name = "Marimba",
            isPercussion = false
        )
        assertEquals(R.drawable.ic_inst_percussion, bySoundId.resolveIconRes())
        assertEquals(R.drawable.ic_inst_percussion, byGm.resolveIconRes())
        assertEquals(R.drawable.ic_inst_percussion, byName.resolveIconRes())
    }

    // --- 10.5 : Multi-Focus & Multi-Solo DAW + rétro-compatibilité Preset ---
    @Test
    fun `Multi-Focus keeps relative fader and compensates background by 1 over sqrt(N)`() {
        val tracks = listOf(
            TrackMixerState(0, slider01 = 1.0f),
            TrackMixerState(1, slider01 = 0.75f), // -12 dB
            TrackMixerState(2, slider01 = 1.0f),
            TrackMixerState(3, slider01 = 1.0f)
        )
        val focus = FocusModeState.Focus(setOf(0, 1), duckDb = -14.0f)
        val cmds = MixerGainCalculator.computeEffectiveGains(tracks, focus)
        assertEquals(1.0f, cmds[0]!!.linearGain, 0.001f)
        assertEquals(MixerGainCalculator.sliderToLinearGain(0.75f), cmds[1]!!.linearGain, 0.001f)
        val expectedBg = (MixerGainCalculator.dbToLinearGain(-14.0) / sqrt(2.0)).toFloat()
        assertEquals(expectedBg, cmds[2]!!.linearGain, 0.001f)
        assertEquals(expectedBg, cmds[3]!!.linearGain, 0.001f)
    }

    @Test
    fun `Multi-Solo is additive and never overwrites manual muted flags`() {
        val state0 = MixerGainCalculator.toggleSoloState(FocusModeState.None, 0)
        val state02 = MixerGainCalculator.toggleSoloState(state0, 2)
        assertEquals(FocusModeState.Solo(setOf(0, 2)), state02)
        val tracks = listOf(
            TrackMixerState(0, muted = false),
            TrackMixerState(1, muted = true),
            TrackMixerState(2, muted = false)
        )
        val cmds = MixerGainCalculator.computeEffectiveGains(tracks, state02)
        assertFalse(cmds[0]!!.muted)
        assertTrue(cmds[1]!!.muted)
        assertFalse(cmds[2]!!.muted)
        // Désactiver les solos ne modifie pas track.muted
        val backToNone = MixerGainCalculator.toggleSoloState(
            MixerGainCalculator.toggleSoloState(state02, 0), 2
        )
        assertEquals(FocusModeState.None, backToNone)
    }

    @Test
    fun `PracticePresetCodec round-trips multi-focus and reads legacy focusTrackIndex`() {
        val preset = PracticePreset(
            focusModeType = "FOCUS",
            focusTrackIndices = listOf(1, 3)
        )
        val decoded = PracticePresetCodec.decode(PracticePresetCodec.encode(preset))
        assertEquals(listOf(1, 3), decoded.focusTrackIndices)

        val legacyJson = """{"version":1,"focusModeType":"SOLO","focusTrackIndex":2}"""
        val legacyDecoded = PracticePresetCodec.decode(legacyJson)
        assertEquals(listOf(2), legacyDecoded.focusTrackIndices)
        assertEquals(2, legacyDecoded.focusTrackIndex)
    }

    // --- 10.7 : GroupTagFilter ---
    @Test
    fun `GroupTagFilter is accent and case insensitive with prefix priority`() {
        val tags = listOf("Fanfare", "Médiéval", "Bal médiéval", "Bretagne")
        assertEquals(listOf("Médiéval", "Bal médiéval"), GroupTagFilter.filter(tags, "med"))
        assertEquals(listOf("Bretagne"), GroupTagFilter.filter(tags, "BRE"))
        assertTrue(GroupTagFilter.hasExactNormalizedMatch(tags, "medieval"))
        assertFalse(GroupTagFilter.hasExactNormalizedMatch(tags, "mediev"))
    }

    // --- 10.8 : Tests locaux conditionnels sur test_sample_scores/ (exclus de git) ---
    @Test
    fun `local sample scores parse cleanly when present`() {
        val dir = File("test_sample_scores").takeIf { it.isDirectory }
            ?: File("../test_sample_scores").takeIf { it.isDirectory }
        assumeTrue("test_sample_scores/ not present in this environment", dir != null)

        val expected = listOf(
            "LabrouettemalienneV2.1.mscz",
            "Le_triomphe_du_colosse.mscz",
            "Kas ha barh.mscz",
            "Rokatanc.mscz"
        )
        for (fileName in expected) {
            val file = File(dir!!, fileName)
            assumeTrue("Missing $fileName", file.exists())
            val extracted = ScoreArchiveExtractor.extractMainXml(file.readBytes(), setOf("mscx"))
            assertTrue("Extract failed for $fileName", extracted.isSuccess)
            val doc = MuseScoreParser.parseMscx(extracted.getOrThrow().second, fr.antoinehory.ostinati.domain.model.ScoreFormat.MSCZ)
            assertNotNull(doc)
            assertTrue("Empty parts in $fileName", doc.parts.isNotEmpty())
            if (fileName == "LabrouettemalienneV2.1.mscz") {
                assertEquals(22, doc.parts.size)
            }
            if (fileName == "Rokatanc.mscz") {
                val roto = doc.tracks.filter { it.name.lowercase().contains("roto") }
                assertTrue("Expected roto-toms in Rokatanc", roto.isNotEmpty())
                roto.forEach { assertEquals(R.drawable.ic_inst_percussion, it.resolveIconRes()) }
            }
        }
    }
}
