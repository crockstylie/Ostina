package fr.antoinehory.ostinati.domain.storage

import fr.antoinehory.ostinati.domain.mixer.TrackMixerState
import fr.antoinehory.ostinati.domain.model.LoopRange
import fr.antoinehory.ostinati.domain.model.PracticePreset
import fr.antoinehory.ostinati.domain.model.ScoreDocument
import fr.antoinehory.ostinati.domain.model.ScoreFormat
import fr.antoinehory.ostinati.domain.model.ScoreMeasure
import fr.antoinehory.ostinati.domain.model.ScorePart
import fr.antoinehory.ostinati.domain.model.ScoreSummaryCalculator
import fr.antoinehory.ostinati.domain.model.ScoreTrackInfo
import fr.antoinehory.ostinati.domain.model.SheetThemeMode
import fr.antoinehory.ostinati.domain.music.EnharmonicPreference
import fr.antoinehory.ostinati.domain.playback.NamedLoop
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OstinatiPackageTest {

    @Test
    fun packAndUnpack_singleScore_preservesBytesAndPreset() {
        val sampleXml = "<score-partwise version=\"4.0\"><part id=\"P1\"/></score-partwise>".toByteArray()
        val preset = PracticePreset(
            trackMixerStates = listOf(
                TrackMixerState(trackIndex = 0, slider01 = 0.85f, muted = false, pan = -0.25f),
                TrackMixerState(trackIndex = 1, slider01 = 0.50f, muted = true, pan = 0.30f)
            ),
            focusModeType = "FOCUS",
            focusTrackIndex = 0,
            focusDuckDb = -16f,
            autoHideOtherTracksOnFocus = true,
            hiddenTrackIndices = setOf(1, 3),
            zoomScale = 1.25f,
            tempoRatio = 0.80f,
            metronomeVolume = 0.6f,
            countInBars = 2,
            activeLoopStart = 4,
            activeLoopEnd = 11,
            namedLoops = listOf(NamedLoop("l1", "Chorus", LoopRange(4, 11, "Chorus"))),
            sheetTheme = SheetThemeMode.NIGHT,
            lastMeasureIndex = 6,
            transposePartId = "P1",
            transposeTargetInstrumentId = "euphonium_bb_treble",
            transposeOctaveShift = 1,
            transposeGlobalSemitones = 0,
            transposeEnharmonic = EnharmonicPreference.FLAT,
            transposeActive = true
        )

        val manifest = OstinatiPackageManifest(
            type = OstinatiPackageType.SCORE,
            title = "Fanfare Demo",
            groupTag = "Fanfare",
            exportedAtEpochMs = 1700000000000L,
            scores = listOf(
                OstinatiPackageScoreEntry(
                    id = "s1",
                    title = "Fanfare Demo",
                    composer = "Anon",
                    groupTag = "Fanfare",
                    format = ScoreFormat.MUSIC_XML,
                    entryPath = "scores/fanfare.musicxml",
                    preset = preset
                )
            )
        )

        val zipBytes = OstinatiPackageZip.pack(manifest, mapOf("scores/fanfare.musicxml" to sampleXml))
        val extracted = OstinatiPackageZip.unpack(zipBytes).getOrThrow()

        assertEquals(OstinatiPackageType.SCORE, extracted.manifest.type)
        assertEquals("Fanfare Demo", extracted.manifest.title)
        assertEquals(1, extracted.scores.size)
        assertArrayEquals(sampleXml, extracted.scores.first().fileBytes)

        val restored = extracted.scores.first().entry.preset
        assertEquals("FOCUS", restored.focusModeType)
        assertEquals(0, restored.focusTrackIndex)
        assertEquals(true, restored.autoHideOtherTracksOnFocus)
        assertEquals(setOf(1, 3), restored.hiddenTrackIndices)
        assertEquals(1.25f, restored.zoomScale, 0.001f)
        assertEquals(0.80f, restored.tempoRatio, 0.001f)
        assertEquals(2, restored.countInBars)
        assertEquals(SheetThemeMode.NIGHT, restored.sheetTheme)
        assertEquals(EnharmonicPreference.FLAT, restored.transposeEnharmonic)
        assertEquals(1, restored.namedLoops.size)
        assertEquals("Chorus", restored.namedLoops.first().name)
    }

    @Test
    fun packAndUnpack_playlist_preservesOrder() {
        val b1 = "<score-partwise id=\"1\"/>".toByteArray()
        val b2 = "<score-partwise id=\"2\"/>".toByteArray()
        val manifest = OstinatiPackageManifest(
            type = OstinatiPackageType.PLAYLIST,
            title = "Concert Setlist",
            groupTag = "Medieval",
            scores = listOf(
                OstinatiPackageScoreEntry("1", "Branle", "", "Medieval", ScoreFormat.MUSIC_XML, "scores/01.musicxml", PracticePreset()),
                OstinatiPackageScoreEntry("2", "Tourdion", "", "Medieval", ScoreFormat.MUSIC_XML, "scores/02.musicxml", PracticePreset())
            )
        )
        val zip = OstinatiPackageZip.pack(manifest, mapOf("scores/01.musicxml" to b1, "scores/02.musicxml" to b2))
        val extracted = OstinatiPackageZip.unpack(zip).getOrThrow()
        assertEquals(OstinatiPackageType.PLAYLIST, extracted.manifest.type)
        assertEquals(listOf("Branle", "Tourdion"), extracted.scores.map { it.entry.title })
    }

    @Test
    fun scoreSummaryCalculator_computesMeasureCountDurationAndInstruments() {
        val measures = (1..32).map { num ->
            ScoreMeasure(number = num, timeBeats = 4, timeBeatType = 4, tempoBpm = 120)
        }
        val doc = ScoreDocument(
            title = "Test March",
            defaultTempoBpm = 120,
            parts = listOf(
                ScorePart(ScoreTrackInfo("P1", "Trumpet Bb"), measures),
                ScorePart(ScoreTrackInfo("P2", "Tuba C"), measures)
            )
        )
        val summary = ScoreSummaryCalculator.compute(doc)
        assertEquals(32, summary.measureCount)
        assertEquals(64, summary.estimatedDurationSec) // 32 * 4 beats / 2 bps = 64s
        assertTrue(summary.instrumentsSummary.contains("Trumpet Bb"))
        assertTrue(summary.instrumentsSummary.contains("Tuba C"))
        assertEquals("~1 min", ScoreSummaryCalculator.formatEstimatedDuration(summary.estimatedDurationSec))
    }
}
