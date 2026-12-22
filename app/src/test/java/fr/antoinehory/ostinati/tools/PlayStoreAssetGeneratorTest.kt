package fr.antoinehory.ostinati.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

class PlayStoreAssetGeneratorTest {

    private fun resolveProjectRoot(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return if (cwd.name == "app" && cwd.parentFile != null) cwd.parentFile else cwd
    }

    @Test
    fun generateAndVerifyAllPlayStoreAssets() {
        val root = resolveProjectRoot()

        PlayStoreCopyCatalog.writeAll(root)
        ReleaseNotesCatalog.writeAll(root)
        PlayStoreGraphicsRenderer.renderAll(root)

        val base = File(root, "docs/play_store_assets")
        val icon = ImageIO.read(File(base, "icon_512x512.png"))
        assertEquals(512, icon.width)
        assertEquals(512, icon.height)

        val feature = ImageIO.read(File(base, "feature_graphic_1024x500.png"))
        assertEquals(1024, feature.width)
        assertEquals(500, feature.height)

        val locales = listOf("en-US", "fr-FR", "de-DE", "es-ES", "pt-PT")
        locales.forEach { locale ->
            for (i in 1..5) {
                val shot = ImageIO.read(File(base, "screenshots/$locale/$i.png"))
                assertEquals(1080, shot.width)
                assertEquals(1920, shot.height)
            }
            assertTrue(File(base, "review_sheet_$locale.png").exists())
            assertTrue(File(base, "metadata/$locale/title.txt").exists())
            assertTrue(File(base, "metadata/$locale/short_description.txt").exists())
            assertTrue(File(base, "metadata/$locale/full_description.txt").exists())
        }

        assertTrue(File(root, "PLAY_STORE.md").exists())
        assertTrue(File(base, "RELEASE_NOTES_PLAY_CONSOLE.txt").exists())
    }
}
