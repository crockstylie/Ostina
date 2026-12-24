package fr.antoinehory.ostinati.domain.mixer

import fr.antoinehory.ostinati.domain.model.ScoreTrackInfo
import fr.antoinehory.ostinati.domain.playback.AudioTrackDescriptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.log10

class MixerGainCalculatorTest {

    @Test
    fun sliderCurve_matchesLogarithmicDecibels() {
        assertEquals(0.0f, MixerGainCalculator.sliderToDb(1.0f), 0.01f)
        assertEquals(1.0f, MixerGainCalculator.sliderToLinearGain(1.0f), 0.001f)

        assertEquals(-12.0f, MixerGainCalculator.sliderToDb(0.75f), 0.01f)
        assertEquals(0.2512f, MixerGainCalculator.sliderToLinearGain(0.75f), 0.002f)

        assertEquals(-24.0f, MixerGainCalculator.sliderToDb(0.50f), 0.01f)
        assertEquals(0.0631f, MixerGainCalculator.sliderToLinearGain(0.50f), 0.002f)

        assertEquals(Float.NEGATIVE_INFINITY, MixerGainCalculator.sliderToDb(0.0f), 0.0f)
        assertEquals(0.0f, MixerGainCalculator.sliderToLinearGain(0.0f), 0.0f)
        assertEquals(0.0f, MixerGainCalculator.sliderToLinearGain(0.0005f), 0.0f)
    }

    @Test
    fun focusMode_maintainsConstantBackgroundEnergy_from1To16Tracks() {
        val duckDb = -14.0f
        for (bgCount in 1..16) {
            val totalTracks = bgCount + 1
            val tracks = (0 until totalTracks).map { idx ->
                TrackMixerState(trackIndex = idx, slider01 = 1.0f, muted = false)
            }
            val effective = MixerGainCalculator.computeEffectiveGains(
                tracks = tracks,
                focusState = FocusModeState.Focus(trackIndex = 0, duckDb = duckDb)
            )

            // Piste Focus à 0 dB (1.0)
            val focusCmd = effective.getValue(0)
            assertEquals(1.0f, focusCmd.linearGain, 0.0001f)
            assertFalse(focusCmd.muted)

            // Somme énergétique des N pistes de fond : 10 * log10(sum(g_i^2)) == -14.0 dB
            val sumPower = (1 until totalTracks).sumOf { idx ->
                val g = effective.getValue(idx).linearGain.toDouble()
                g * g
            }
            val sumEnergyDb = 10.0 * log10(sumPower)
            assertEquals(
                "Background energy mismatch for N=$bgCount",
                duckDb.toDouble(),
                sumEnergyDb,
                0.02
            )
        }
    }

    @Test
    fun focusMode_keepsRelativeFaderAndUnmutesFocusedTrack() {
        val tracks = listOf(
            TrackMixerState(trackIndex = 0, slider01 = 0.5f, muted = true),
            TrackMixerState(trackIndex = 1, slider01 = 1.0f, muted = false),
            TrackMixerState(trackIndex = 2, slider01 = 0.0f, muted = false)
        )
        val effective = MixerGainCalculator.computeEffectiveGains(
            tracks = tracks,
            focusState = FocusModeState.Focus(trackIndex = 0, duckDb = -14.0f)
        )

        assertEquals(MixerGainCalculator.sliderToLinearGain(0.5f), effective.getValue(0).linearGain, 0.0001f)
        assertFalse(effective.getValue(0).muted)
        // Seule la piste 1 est active en fond (N = 1, piste 2 est à 0)
        assertEquals(MixerGainCalculator.dbToLinearGain(-14.0), effective.getValue(1).linearGain, 0.001f)
        assertEquals(0.0f, effective.getValue(2).linearGain, 0.0001f)
        assertTrue(effective.getValue(2).muted)
    }

    @Test
    fun focusCycle_isAdditiveMultiFocus() {
        val s1 = MixerGainCalculator.nextFocusState(FocusModeState.None, tappedTrackIndex = 2, duckDb = -14f)
        assertEquals(FocusModeState.Focus(setOf(2), -14f), s1)

        // Tap sur une autre piste l'ajoute au Multi-Focus
        val s2 = MixerGainCalculator.nextFocusState(s1, tappedTrackIndex = 4, duckDb = -14f)
        assertEquals(FocusModeState.Focus(setOf(2, 4), -14f), s2)

        // Retirer 2 laisse 4
        val s3 = MixerGainCalculator.nextFocusState(s2, tappedTrackIndex = 2, duckDb = -14f)
        assertEquals(FocusModeState.Focus(setOf(4), -14f), s3)

        // Retirer la dernière piste revient à None
        val s4 = MixerGainCalculator.nextFocusState(s3, tappedTrackIndex = 4, duckDb = -14f)
        assertEquals(FocusModeState.None, s4)
    }

    @Test
    fun soloMode_mutesAllOtherTracksAndKeepsRelativeFader() {
        val tracks = listOf(
            TrackMixerState(trackIndex = 0, slider01 = 1.0f),
            TrackMixerState(trackIndex = 1, slider01 = 0.8f),
            TrackMixerState(trackIndex = 2, slider01 = 1.0f)
        )
        val effective = MixerGainCalculator.computeEffectiveGains(
            tracks = tracks,
            focusState = FocusModeState.Solo(trackIndex = 1)
        )
        assertTrue(effective.getValue(0).muted)
        assertEquals(0.0f, effective.getValue(0).linearGain, 0.0f)
        assertFalse(effective.getValue(1).muted)
        assertEquals(MixerGainCalculator.sliderToLinearGain(0.8f), effective.getValue(1).linearGain, 0.0001f)
        assertTrue(effective.getValue(2).muted)
        assertEquals(0.0f, effective.getValue(2).linearGain, 0.0f)
    }

    @Test
    fun resolveMixerTracks_expandsPianoGrandStaffToTwoIndexedTracks() {
        val scoreTracks = listOf(
            ScoreTrackInfo(partId = "P1", name = "Piano", shortName = "Pno", staffCount = 2)
        )
        val audioTracks = listOf(
            AudioTrackDescriptor(trackIndex = 0, midiTrackName = "Piano RH"),
            AudioTrackDescriptor(trackIndex = 1, midiTrackName = "Piano LH")
        )

        val resolved = MixerGainCalculator.resolveMixerTracks(scoreTracks, audioTracks)
        assertEquals(2, resolved.size)
        assertEquals("Piano (1)", resolved[0].name)
        assertEquals("Piano (2)", resolved[1].name)
    }

    @Test
    fun resolveMixerTracks_expandsPianoPlusViolinToThreeTracks() {
        val scoreTracks = listOf(
            ScoreTrackInfo(partId = "P1", name = "Piano", shortName = "Pno", staffCount = 2),
            ScoreTrackInfo(partId = "P2", name = "Violin", shortName = "Vln", staffCount = 1)
        )
        val audioTracks = listOf(
            AudioTrackDescriptor(trackIndex = 0),
            AudioTrackDescriptor(trackIndex = 1),
            AudioTrackDescriptor(trackIndex = 2)
        )

        val resolved = MixerGainCalculator.resolveMixerTracks(scoreTracks, audioTracks)
        assertEquals(3, resolved.size)
        assertEquals("Piano (1)", resolved[0].name)
        assertEquals("Piano (2)", resolved[1].name)
        assertEquals("Violin", resolved[2].name)
    }

    @Test
    fun resolveMixerTracks_onMismatch_preservesCanonicalTracksWithExplicitAudioIndex() {
        val scoreTracks = listOf(
            ScoreTrackInfo(partId = "P1", name = "Flute"),
            ScoreTrackInfo(partId = "P2", name = "Oboe"),
            ScoreTrackInfo(partId = "P3", name = "Drums", isPercussion = false)
        )
        val audioTracks = listOf(
            AudioTrackDescriptor(trackIndex = 0, midiTrackName = "Flute"),
            AudioTrackDescriptor(trackIndex = 1, midiTrackName = "Kit", isDrum = true)
        )

        val resolved = MixerGainCalculator.resolveMixerTracks(scoreTracks, audioTracks)
        assertEquals(3, resolved.size)
        assertEquals("Flute", resolved[0].name)
        assertEquals(0, resolved[0].audioTrackIndex)
        assertFalse(resolved[0].isPercussion)
        assertEquals("Oboe", resolved[1].name)
        assertEquals(1, resolved[1].audioTrackIndex)
        assertTrue(resolved[1].isPercussion)
        assertEquals("Drums", resolved[2].name)
        assertEquals(null, resolved[2].audioTrackIndex)
    }
}
