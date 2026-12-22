package fr.antoinehory.ostina.tools

import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

object PlayStoreGraphicsRenderer {

    private val OBSIDIAN = Color(0x0B, 0x0D, 0x10)
    private val SURFACE = Color(0x14, 0x18, 0x20)
    private val ELEVATED = Color(0x1B, 0x20, 0x2B)
    private val OUTLINE = Color(0x23, 0x2A, 0x36)
    private val LIMETINE = Color(0xB4, 0xE6, 0x19)
    private val PAPER = Color(0xFA, 0xFB, 0xF8)
    private val TEXT_PRIMARY = Color(0xF2, 0xF5, 0xF8)
    private val TEXT_MUTED = Color(0x8B, 0x95, 0xA6)

    private val screenshotCaptions: Map<String, List<Pair<String, String>>> = mapOf(
        "en-US" to listOf(
            "100% Offline Stand" to "MusicXML & MuseScore (.mscz) vector engraving",
            "1-Tap Focus Mixer" to "dB curve & 1/√N background compensation",
            "Loops & Speed Trainer" to "A→B tap selection, metronome & count-in",
            "Transpose & Tessitura" to "30 instruments with live ±8va comfort gauge",
            "Share & Nearby P2P" to "PIN rooms, Stand Sync & .ostina backups"
        ),
        "fr-FR" to listOf(
            "Pupitre 100 % Hors-Ligne" to "Gravure vectorielle MusicXML & MuseScore",
            "Mixer Focus 1 Clic" to "Courbe dB & compensation 1/√N du fond",
            "Boucles & Speed Trainer" to "Sélection A→B, métronome & décompte",
            "Transpo & Tessiture" to "30 instruments avec jauge ±8va en direct",
            "Partage & Nearby P2P" to "Salons PIN, Synchro Pupitre & .ostina"
        ),
        "de-DE" to listOf(
            "100 % Offline-Pult" to "MusicXML- & MuseScore-Vektorgravur",
            "1-Tipp Fokus-Mixer" to "dB-Kurve & 1/√N-Hintergrunddämpfung",
            "Schleifen & Tempo" to "A→B-Auswahl, Metronom & Vorzähler",
            "Transpo & Tonumfang" to "30 Instrumente mit ±8va-Anzeige",
            "Teilen & Nearby P2P" to "PIN-Räume, Pult-Sync & .ostina-Archive"
        ),
        "es-ES" to listOf(
            "Atril 100 % Offline" to "Grabado vectorial MusicXML y MuseScore",
            "Mezclador Focus" to "Curva dB y compensación 1/√N de fondo",
            "Bucles y Tempo" to "Selección A→B, metrónomo y cuenta atrás",
            "Transpo y Tesitura" to "30 instrumentos con guía ±8va en vivo",
            "Compartir y Nearby" to "Salas PIN, Sync y copias .ostina"
        ),
        "pt-PT" to listOf(
            "Estante 100 % Offline" to "Gravação vetorial MusicXML e MuseScore",
            "Misturador Focus" to "Curva dB e compensação 1/√N de fundo",
            "Loops e Tempo" to "Seleção A→B, metrónomo e contagem",
            "Transpo e Tessitura" to "30 instrumentos com guia ±8va",
            "Partilha e Nearby" to "Salas PIN, Sync e cópias .ostina"
        )
    )

    fun renderAll(projectRoot: File) {
        val baseDir = File(projectRoot, "docs/play_store_assets").apply { mkdirs() }
        renderIcon(File(baseDir, "icon_512x512.png"))
        renderFeatureGraphic(File(baseDir, "feature_graphic_1024x500.png"))

        screenshotCaptions.forEach { (locale, captions) ->
            val localeDir = File(baseDir, "screenshots/$locale").apply { mkdirs() }
            val rendered = mutableListOf<BufferedImage>()
            captions.forEachIndexed { idx, (headline, subtitle) ->
                val img = renderScreenshot(idx, headline, subtitle)
                ImageIO.write(img, "png", File(localeDir, "${idx + 1}.png"))
                rendered.add(img)
            }
            renderReviewSheet(rendered, File(baseDir, "review_sheet_$locale.png"))
        }
    }

    private fun renderIcon(outFile: File) {
        val size = 512
        val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        setupHints(g)
        g.color = OBSIDIAN
        g.fillRoundRect(0, 0, size, size, 96, 96)

        // Repeat loop "O" emblem in Limetine
        g.color = LIMETINE
        g.stroke = BasicStroke(42f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.drawOval(132, 132, 248, 248)
        g.fillOval(222, 198, 34, 34)
        g.fillOval(222, 280, 34, 34)
        g.dispose()
        ImageIO.write(img, "png", outFile)
    }

    private fun renderFeatureGraphic(outFile: File) {
        val w = 1024
        val h = 500
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        setupHints(g)
        g.paint = GradientPaint(0f, 0f, OBSIDIAN, w.toFloat(), h.toFloat(), SURFACE)
        g.fillRect(0, 0, w, h)

        // Decorative staves
        g.color = Color(0xB4, 0xE6, 0x19, 40)
        g.stroke = BasicStroke(2f)
        for (i in 0 until 5) {
            val y = 320 + i * 24
            g.drawLine(0, y, w, y)
        }

        // Emblem
        g.color = LIMETINE
        g.stroke = BasicStroke(18f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.drawOval(84, 150, 128, 128)
        g.fillOval(132, 184, 18, 18)
        g.fillOval(132, 226, 18, 18)

        g.color = TEXT_PRIMARY
        g.font = Font("SansSerif", Font.BOLD, 96)
        g.drawString("Ostina", 256, 232)

        g.color = LIMETINE
        g.font = Font("SansSerif", Font.BOLD, 28)
        g.drawString("100% OFFLINE MUSIC STAND", 260, 282)

        g.color = TEXT_MUTED
        g.font = Font("SansSerif", Font.PLAIN, 22)
        g.drawString("MusicXML • MuseScore • Verovio • Focus Mixer • Nearby P2P", 260, 326)

        g.dispose()
        ImageIO.write(img, "png", outFile)
    }

    private fun renderScreenshot(index: Int, headline: String, subtitle: String): BufferedImage {
        val w = 1080
        val h = 1920
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        setupHints(g)

        g.paint = GradientPaint(0f, 0f, OBSIDIAN, 0f, h.toFloat(), Color(0x10, 0x14, 0x1C))
        g.fillRect(0, 0, w, h)

        // Top badge
        g.color = Color(0xB4, 0xE6, 0x19, 36)
        g.fill(RoundRectangle2D.Float(390f, 78f, 300f, 52f, 26f, 26f))
        g.color = LIMETINE
        g.font = Font("SansSerif", Font.BOLD, 24)
        drawCenteredText(g, "OSTINA V1.0", w, 112)

        // Headline & subtitle
        g.color = TEXT_PRIMARY
        g.font = Font("SansSerif", Font.BOLD, 66)
        drawCenteredText(g, headline, w, 230)

        g.color = TEXT_MUTED
        g.font = Font("SansSerif", Font.PLAIN, 32)
        drawCenteredText(g, subtitle, w, 292)

        // Phone frame mockup
        val px = 110
        val py = 368
        val pw = 860
        val ph = 1460
        g.color = SURFACE
        g.fill(RoundRectangle2D.Float(px.toFloat(), py.toFloat(), pw.toFloat(), ph.toFloat(), 56f, 56f))
        g.color = OUTLINE
        g.stroke = BasicStroke(5f)
        g.draw(RoundRectangle2D.Float(px.toFloat(), py.toFloat(), pw.toFloat(), ph.toFloat(), 56f, 56f))

        // Inner content tailored per screenshot
        val ix = px + 44
        val iy = py + 56
        val iw = pw - 88
        when (index) {
            0 -> drawSheetMock(g, ix, iy, iw, 1180)
            1 -> drawMixerMock(g, ix, iy, iw)
            2 -> drawLoopMock(g, ix, iy, iw)
            3 -> drawTransposeMock(g, ix, iy, iw)
            else -> drawNearbyMock(g, ix, iy, iw)
        }

        // Bottom dock indicator
        g.color = LIMETINE
        g.fillOval(w / 2 - 42, py + ph - 118, 84, 84)

        g.dispose()
        return img
    }

    private fun drawSheetMock(g: Graphics2D, x: Int, y: Int, w: Int, h: Int) {
        g.color = PAPER
        g.fill(RoundRectangle2D.Float(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), 28f, 28f))
        g.color = Color(0x11, 0x13, 0x17, 160)
        g.stroke = BasicStroke(2.5f)
        for (system in 0 until 6) {
            val sy = y + 90 + system * 180
            for (line in 0 until 5) {
                val ly = sy + line * 18
                g.drawLine(x + 40, ly, x + w - 40, ly)
            }
            // Note heads
            for (n in 0 until 8) {
                val nx = x + 80 + n * 86
                val ny = sy + ((n + system) % 5) * 18 - 8
                g.fillOval(nx, ny, 20, 14)
                g.drawLine(nx + 18, ny + 6, nx + 18, ny - 36)
            }
        }
        // Limetine playback cursor
        g.color = LIMETINE
        g.fillRect(x + w / 2 - 3, y + 60, 6, h - 120)
    }

    private fun drawMixerMock(g: Graphics2D, x: Int, y: Int, w: Int) {
        val voices = listOf("Trumpet Bb" to 1.0f, "Horn F" to 0.35f, "Trombone" to 0.35f, "Tuba C" to 0.35f)
        voices.forEachIndexed { i, (name, level) ->
            val cy = y + 40 + i * 240
            g.color = ELEVATED
            g.fill(RoundRectangle2D.Float(x.toFloat(), cy.toFloat(), w.toFloat(), 200f, 24f, 24f))
            if (i == 0) {
                g.color = LIMETINE
                g.stroke = BasicStroke(3f)
                g.draw(RoundRectangle2D.Float(x.toFloat(), cy.toFloat(), w.toFloat(), 200f, 24f, 24f))
            }
            g.color = TEXT_PRIMARY
            g.font = Font("SansSerif", Font.BOLD, 34)
            g.drawString(name, x + 36, cy + 68)
            g.color = if (i == 0) LIMETINE else TEXT_MUTED
            g.font = Font("SansSerif", Font.BOLD, 28)
            g.drawString(if (i == 0) "FOCUS • 0.0 dB" else "-18.8 dB (1/√N)", x + 36, cy + 114)
            // Slider bar
            g.color = OUTLINE
            g.fill(RoundRectangle2D.Float((x + 36).toFloat(), (cy + 148).toFloat(), (w - 72).toFloat(), 16f, 8f, 8f))
            g.color = if (i == 0) LIMETINE else TEXT_MUTED
            g.fill(RoundRectangle2D.Float((x + 36).toFloat(), (cy + 148).toFloat(), ((w - 72) * level), 16f, 8f, 8f))
        }
    }

    private fun drawLoopMock(g: Graphics2D, x: Int, y: Int, w: Int) {
        drawSheetMock(g, x, y, w, 620)
        // Loop highlight band
        g.color = Color(0xB4, 0xE6, 0x19, 64)
        g.fillRect(x + 140, y + 60, 380, 500)
        // Tempo card
        val cy = y + 680
        g.color = ELEVATED
        g.fill(RoundRectangle2D.Float(x.toFloat(), cy.toFloat(), w.toFloat(), 320f, 28f, 28f))
        g.color = LIMETINE
        g.font = Font("SansSerif", Font.BOLD, 72)
        drawCenteredText(g, "75% → 100%", x * 2 + w, cy + 120)
        g.color = TEXT_MUTED
        g.font = Font("SansSerif", Font.PLAIN, 30)
        drawCenteredText(g, "Loop M.12–M.24 • Metronome ON", x * 2 + w, cy + 190)
    }

    private fun drawTransposeMock(g: Graphics2D, x: Int, y: Int, w: Int) {
        g.color = ELEVATED
        g.fill(RoundRectangle2D.Float(x.toFloat(), (y + 40).toFloat(), w.toFloat(), 360f, 28f, 28f))
        g.color = TEXT_PRIMARY
        g.font = Font("SansSerif", Font.BOLD, 40)
        g.drawString("Tuba C → Euphonium Bb", x + 36, y + 120)
        g.color = LIMETINE
        g.font = Font("SansSerif", Font.BOLD, 34)
        g.drawString("Bass → Treble • +14 st • +8va", x + 36, y + 185)
        // Tessitura gauge bar
        val gy = y + 250
        g.color = Color(0x4D, 0x66, 0x00)
        g.fill(RoundRectangle2D.Float((x + 36).toFloat(), gy.toFloat(), (w - 72).toFloat(), 44f, 22f, 22f))
        g.color = LIMETINE
        g.fill(RoundRectangle2D.Float((x + 140).toFloat(), gy.toFloat(), (w - 280).toFloat(), 44f, 22f, 22f))
    }

    private fun drawNearbyMock(g: Graphics2D, x: Int, y: Int, w: Int) {
        g.color = ELEVATED
        g.fill(RoundRectangle2D.Float(x.toFloat(), (y + 60).toFloat(), w.toFloat(), 300f, 28f, 28f))
        g.color = TEXT_MUTED
        g.font = Font("SansSerif", Font.BOLD, 28)
        drawCenteredText(g, "PRIVATE ROOM PIN", x * 2 + w, y + 140)
        g.color = LIMETINE
        g.font = Font("SansSerif", Font.BOLD, 108)
        drawCenteredText(g, "4 8 2 1", x * 2 + w, y + 275)
        // Peer cards
        listOf("Antoine • Trumpet Bb", "Claire • Horn F", "Lucas • Tuba C").forEachIndexed { idx, label ->
            val cy = y + 430 + idx * 140
            g.color = ELEVATED
            g.fill(RoundRectangle2D.Float(x.toFloat(), cy.toFloat(), w.toFloat(), 110f, 20f, 20f))
            g.color = TEXT_PRIMARY
            g.font = Font("SansSerif", Font.BOLD, 32)
            g.drawString(label, x + 36, cy + 68)
        }
    }

    private fun renderReviewSheet(images: List<BufferedImage>, outFile: File) {
        val tw = 270
        val th = 480
        val gap = 24
        val w = images.size * tw + (images.size + 1) * gap
        val h = th + gap * 2
        val sheet = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = sheet.createGraphics()
        setupHints(g)
        g.color = OBSIDIAN
        g.fillRect(0, 0, w, h)
        images.forEachIndexed { idx, img ->
            g.drawImage(img, gap + idx * (tw + gap), gap, tw, th, null)
        }
        g.dispose()
        ImageIO.write(sheet, "png", outFile)
    }

    private fun drawCenteredText(g: Graphics2D, text: String, width: Int, y: Int) {
        val fm = g.fontMetrics
        val x = (width - fm.stringWidth(text)) / 2
        g.drawString(text, x, y)
    }

    private fun setupHints(g: Graphics2D) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
    }
}
