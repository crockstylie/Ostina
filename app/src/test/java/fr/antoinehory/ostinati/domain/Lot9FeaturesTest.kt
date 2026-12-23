package fr.antoinehory.ostinati.domain

import fr.antoinehory.ostinati.domain.model.PracticePreset
import fr.antoinehory.ostinati.domain.model.PracticePresetCodec
import fr.antoinehory.ostinati.domain.model.PracticeStatsTracker
import fr.antoinehory.ostinati.domain.model.ScoreFormat
import fr.antoinehory.ostinati.domain.model.ScoreSummaryCalculator
import fr.antoinehory.ostinati.domain.model.StaffLabelsMode
import fr.antoinehory.ostinati.domain.music.GmInstrumentCatalog
import fr.antoinehory.ostinati.domain.music.MusicXmlPartFilter
import fr.antoinehory.ostinati.domain.parser.MuseScoreParser
import fr.antoinehory.ostinati.domain.parser.ScoreArchiveExtractor
import fr.antoinehory.ostinati.domain.playback.LoopController
import fr.antoinehory.ostinati.domain.playback.SpeedTrainerConfig
import fr.antoinehory.ostinati.domain.theme.AccentContrast
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Lot9FeaturesTest {

    private val sampleXml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <score-partwise version="3.1">
          <part-list>
            <score-part id="P1">
              <part-name>Trompette Sib</part-name>
              <part-name-display><display-text>Trompette</display-text></part-name-display>
              <part-abbreviation>Tpt.</part-abbreviation>
              <part-abbreviation-display><display-text>Tpt.</display-text></part-abbreviation-display>
            </score-part>
          </part-list>
          <part id="P1">
            <measure number="1">
              <note><pitch><step>C</step><octave>4</octave></pitch><duration>4</duration><type>whole</type></note>
            </measure>
          </part>
        </score-partwise>
    """.trimIndent()

    @Test
    fun partFilter_allSystems_returnsOriginalUnchanged() {
        val out = MusicXmlPartFilter.filter(
            xml = sampleXml,
            visiblePartIds = setOf("P1"),
            staffLabelsMode = StaffLabelsMode.ALL_SYSTEMS
        )
        assertEquals(sampleXml, out)
    }

    @Test
    fun partFilter_firstSystemOnly_removesAbbreviationButKeepsName() {
        val out = MusicXmlPartFilter.filter(
            xml = sampleXml,
            visiblePartIds = setOf("P1"),
            staffLabelsMode = StaffLabelsMode.FIRST_SYSTEM_ONLY
        )
        assertTrue(out.contains("Trompette Sib"))
        assertFalse(out.contains("<part-abbreviation>"))
        assertFalse(out.contains("<part-abbreviation-display>"))
    }

    @Test
    fun partFilter_hidden_clearsNameAndRemovesDisplaysAndAbbreviations() {
        val out = MusicXmlPartFilter.filter(
            xml = sampleXml,
            visiblePartIds = setOf("P1"),
            staffLabelsMode = StaffLabelsMode.HIDDEN
        )
        assertFalse(out.contains("Trompette Sib"))
        assertFalse(out.contains("<part-name-display>"))
        assertFalse(out.contains("<part-abbreviation>"))
        assertFalse(out.contains("<part-abbreviation-display>"))
        // La balise vide <part-name/> doit rester présente pour compatibilité DTD / Verovio
        assertTrue(out.contains("part-name"))
    }

    @Test
    fun accentContrast_limetineChoosesObsidianOnAccent() {
        assertEquals(
            AccentContrast.OBSIDIAN_ARGB,
            AccentContrast.bestOnAccentArgb(AccentContrast.DEFAULT_LIMETINE_ARGB)
        )
        val deepBlue = 0xFF102060.toInt()
        assertEquals(
            AccentContrast.WHITE_ARGB,
            AccentContrast.bestOnAccentArgb(deepBlue)
        )
    }

    @Test
    fun accentContrast_textOnLightMeetsWcagAA() {
        val candidates = listOf(
            AccentContrast.DEFAULT_LIMETINE_ARGB,
            0xFF00D4FF.toInt(),
            0xFFFFE500.toInt(),
            0xFFFF6B4A.toInt(),
            0xFF102060.toInt()
        )
        for (color in candidates) {
            val safe = AccentContrast.accentTextOnLightArgb(color)
            val ratio = AccentContrast.contrastRatio(safe, AccentContrast.PAPER_LIGHT_ARGB)
            assertTrue("Expected WCAG AA >= 4.5 for ${AccentContrast.hexOf(color)}, got $ratio", ratio >= 4.5)
        }
    }

    @Test
    fun accentContrast_hexRoundTrip() {
        assertEquals("#B4E619", AccentContrast.hexOf(AccentContrast.DEFAULT_LIMETINE_ARGB))
        assertEquals(AccentContrast.DEFAULT_LIMETINE_ARGB, AccentContrast.parseHex("#b4e619"))
        assertEquals(AccentContrast.DEFAULT_LIMETINE_ARGB, AccentContrast.parseHex("B4E619"))
        assertNull(AccentContrast.parseHex("#XYZ"))
        assertNull(AccentContrast.parseHex("#123"))
    }

    @Test
    fun practiceStatsTracker_countsOnceAfterTenSeconds() {
        val tracker = PracticeStatsTracker()
        tracker.startSession("score-1")

        tracker.onPlay(0L)
        val first = tracker.flush(4_000L, reachedEnd = false)
        assertNotNull(first)
        assertFalse(first!!.incrementPlayCount)
        assertEquals(4L, first.addedPracticeSec)

        tracker.onPlay(5_000L)
        val second = tracker.flush(12_000L, reachedEnd = false)
        assertNotNull(second)
        assertTrue(second!!.incrementPlayCount) // 4s + 7s = 11s >= 10s
        assertEquals(7L, second.addedPracticeSec)

        // Ne recompter qu'une fois par session
        tracker.onPlay(13_000L)
        val third = tracker.flush(25_000L, reachedEnd = false)
        assertNotNull(third)
        assertFalse(third!!.incrementPlayCount)
        assertEquals(12L, third.addedPracticeSec)
    }

    @Test
    fun practiceStatsTracker_shortScoreCountsAtEndAndRewindResets() {
        val tracker = PracticeStatsTracker()
        tracker.startSession("short-1")
        tracker.onPlay(0L)
        val endDelta = tracker.flush(3_500L, reachedEnd = true)
        assertNotNull(endDelta)
        assertTrue(endDelta!!.incrementPlayCount)
        assertEquals(3L, endDelta.addedPracticeSec)

        // Après rewind, une nouvelle lecture complète recomptera
        tracker.onRewind()
        tracker.onPlay(10_000L)
        val secondEnd = tracker.flush(12_500L, reachedEnd = true)
        assertNotNull(secondEnd)
        assertTrue(secondEnd!!.incrementPlayCount)
        assertEquals(3L, secondEnd.addedPracticeSec) // 0.5s restant + 2.5s = 3s
    }

    @Test
    fun practicePresetCodec_roundTripsStaffLabelsMode() {
        val original = PracticePreset(staffLabelsMode = StaffLabelsMode.FIRST_SYSTEM_ONLY)
        val encoded = PracticePresetCodec.encode(original)
        val decoded = PracticePresetCodec.decode(encoded)
        assertEquals(StaffLabelsMode.FIRST_SYSTEM_ONLY, decoded.staffLabelsMode)

        val inherit = PracticePreset(staffLabelsMode = null)
        assertNull(PracticePresetCodec.decode(PracticePresetCodec.encode(inherit)).staffLabelsMode)
    }

    @Test
    fun formatPracticeStats_formatsCompactly() {
        assertEquals("", ScoreSummaryCalculator.formatPracticeStats(0, 0L))
        assertEquals("3× • <1 min", ScoreSummaryCalculator.formatPracticeStats(3, 45L))
        assertEquals("10× • 42 min", ScoreSummaryCalculator.formatPracticeStats(10, 42L * 60L))
        assertEquals("25× • 1h05", ScoreSummaryCalculator.formatPracticeStats(25, 65L * 60L))
    }

    @Test
    fun verovioIndexHtml_disablesNativeSelectionAndRemapsFilteredMeasureIds() {
        val htmlFile = File("src/main/assets/verovio/index.html").takeIf { it.exists() }
            ?: File("app/src/main/assets/verovio/index.html")
        assertTrue("Expected index.html at ${htmlFile.path}", htmlFile.exists())
        val content = htmlFile.readText()
        assertTrue(content.contains("-webkit-user-select: none"))
        assertTrue(content.contains("user-select: none"))
        assertTrue(content.contains("-webkit-touch-callout: none"))
        assertTrue(content.contains("addEventListener(\"contextmenu\""))
        assertTrue(content.contains("addEventListener(\"selectstart\""))
        assertTrue(content.contains("addEventListener(\"dragstart\""))
        assertTrue(content.contains("remapMeasureIdsFromCurrentToolkit"))
    }

    @Test
    fun loopController_longPressSingleAndRangeSelection() {
        val controller = LoopController()

        val single = controller.setLoopMeasures(4, 4, totalMeasures = 12).activeLoop
        assertNotNull(single)
        assertEquals(4, single!!.startMeasureIndex)
        assertEquals(4, single.endMeasureIndex)

        val forward = controller.setLoopMeasures(2, 6, totalMeasures = 12).activeLoop
        assertNotNull(forward)
        assertEquals(2, forward!!.startMeasureIndex)
        assertEquals(6, forward.endMeasureIndex)

        val reversed = controller.setLoopMeasures(6, 2, totalMeasures = 12).activeLoop
        assertNotNull(reversed)
        assertEquals(2, reversed!!.startMeasureIndex)
        assertEquals(6, reversed.endMeasureIndex)
    }

    @Test
    fun gmInstrumentCatalog_containsAll128AndSupportsGuitarQuickPickAndMultilingualSearch() {
        assertEquals(128, GmInstrumentCatalog.names.size)
        assertTrue(24 in GmInstrumentCatalog.quickPicks)
        assertTrue(GmInstrumentCatalog.matchesQuery(24, "guitare"))
        assertTrue(GmInstrumentCatalog.matchesQuery(24, "guitar"))
        assertTrue(GmInstrumentCatalog.matchesQuery(40, "violon"))
        assertTrue(GmInstrumentCatalog.matchesQuery(24, "24"))
    }

    @Test
    fun loopController_resetAllClearsActiveNamedAndSpeedTrainer() {
        val controller = LoopController()
        controller.setLoopMeasures(2, 5, totalMeasures = 16)
        controller.saveActiveLoop("l1", "Chorus")
        controller.configureSpeedTrainer(
            SpeedTrainerConfig(enabled = true, startRatio = 0.70f, targetRatio = 1.00f)
        )

        val reset = controller.resetAll()
        assertNull(reset.activeLoop)
        assertTrue(reset.namedLoops.isEmpty())
        assertFalse(reset.speedTrainer.enabled)
        assertEquals(1.0f, reset.currentTempoRatio, 0.0001f)
    }

    @Test
    fun verovioIndexHtml_usesUniformFramedLoopAndMonotonicRestCursor() {
        val htmlFile = File("src/main/assets/verovio/index.html").takeIf { it.exists() }
            ?: File("app/src/main/assets/verovio/index.html")
        assertTrue("Expected index.html at ${htmlFile.path}", htmlFile.exists())
        val content = htmlFile.readText()
        assertTrue(content.contains("sysTop"))
        assertTrue(content.contains("sysHeight"))
        assertTrue(content.contains("background: transparent"))
        assertTrue(content.contains("border: 2.5px solid var(--accent)"))
        assertTrue(content.contains("g.mRest[id]"))
        assertTrue(content.contains("occ.startIdx"))
        assertTrue(content.contains("occ.endIdx"))
    }

    @Test
    fun bundledSampleScores_existInAssets() {
        val baseDir = File("src/main/assets/sample_scores").takeIf { it.exists() }
            ?: File("app/src/main/assets/sample_scores")
        assertTrue("Expected sample_scores dir at ${baseDir.path}", baseDir.isDirectory)
        val expected = listOf(
            "01_facile_clementi_sonatina.xml",
            "02_ancienne_bach_air.xml",
            "03_complexe_joplin_elite_syncopations.xml",
            "05_musescore4_piano_polyphony.mscz",
            "06_renaissance_belle_qui_tient_ma_vie.mscz"
        )
        for (name in expected) {
            val f = File(baseDir, name)
            assertTrue("Missing sample score: $name", f.exists() && f.length() > 0L)
        }
        assertFalse("Allemande IV.mscz should be removed", File(baseDir, "Allemande IV.mscz").exists())
    }

    @Test
    fun bundledSampleScores_belleQuiTientMaVieParsesCleanly() {
        val baseDir = File("src/main/assets/sample_scores").takeIf { it.exists() }
            ?: File("app/src/main/assets/sample_scores")
        val scoreFile = File(baseDir, "06_renaissance_belle_qui_tient_ma_vie.mscz")
        assertTrue("Missing $scoreFile", scoreFile.exists())
        val xml = ScoreArchiveExtractor.extractMainXml(scoreFile.readBytes(), setOf("mscx"))
            .getOrThrow().second
        val doc = MuseScoreParser.parseMscx(xml, ScoreFormat.MSCZ)
        assertEquals(16, doc.measureCount)
        assertEquals(4, doc.parts.size)
        assertTrue("Unexpected title: ${doc.title}", doc.title.contains("Belle", ignoreCase = true))
    }
}
