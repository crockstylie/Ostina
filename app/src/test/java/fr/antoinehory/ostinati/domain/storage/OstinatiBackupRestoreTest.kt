package fr.antoinehory.ostinati.domain.storage

import fr.antoinehory.ostinati.domain.model.PracticePreset
import fr.antoinehory.ostinati.domain.model.ScoreFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OstinatiBackupRestoreTest {

    @Test
    fun `round trip group and full library backup preserves playlists favorites hashes and trusted peers`() {
        val score1Bytes = "<score-partwise><work><work-title>One</work-title></work></score-partwise>".toByteArray()
        val score2Bytes = "<score-partwise><work><work-title>Two</work-title></work></score-partwise>".toByteArray()
        val hash1 = ContentHasher.sha256Hex(score1Bytes)
        val hash2 = ContentHasher.sha256Hex(score2Bytes)

        val manifest = OstinatiPackageManifest(
            version = OstinatiPackageManifest.CURRENT_VERSION,
            type = OstinatiPackageType.LIBRARY_BACKUP,
            title = "Ostinati Backup",
            groupTag = "",
            exportedAtEpochMs = 1700000000000L,
            scores = listOf(
                OstinatiPackageScoreEntry(
                    id = "s1",
                    title = "One",
                    composer = "Anon",
                    groupTag = "Fanfare",
                    format = ScoreFormat.MUSIC_XML,
                    entryPath = "scores/001_One.musicxml",
                    preset = PracticePreset(tempoRatio = 0.85f, focusTrackIndex = 1),
                    isFavorite = true,
                    contentHash = hash1,
                    lastMeasureIndex = 14
                ),
                OstinatiPackageScoreEntry(
                    id = "s2",
                    title = "Two",
                    composer = "Bach",
                    groupTag = "Médiéval",
                    format = ScoreFormat.MUSIC_XML,
                    entryPath = "scores/002_Two.musicxml",
                    preset = PracticePreset(tempoRatio = 1.0f),
                    isFavorite = false,
                    contentHash = hash2,
                    lastMeasureIndex = 3
                )
            ),
            playlists = listOf(
                OstinatiPackagePlaylistEntry(
                    id = "p1",
                    name = "Concert d'été",
                    groupTag = "Fanfare",
                    scoreIds = listOf("s2", "s1"),
                    createdAtEpochMs = 100L,
                    updatedAtEpochMs = 200L
                )
            ),
            trustedPeers = listOf(
                OstinatiPackageTrustedPeerEntry(
                    peerId = "peer-claire",
                    displayName = "Claire",
                    instrumentLabel = "Cor",
                    trustedSince = 50L,
                    lastSeenAt = 300L
                )
            )
        )

        val zipBytes = OstinatiPackageZip.pack(
            manifest,
            mapOf(
                "scores/001_One.musicxml" to score1Bytes,
                "scores/002_Two.musicxml" to score2Bytes
            )
        )

        val extracted = OstinatiPackageZip.unpack(zipBytes).getOrThrow()
        assertEquals(OstinatiPackageType.LIBRARY_BACKUP, extracted.manifest.type)
        assertEquals(2, extracted.scores.size)
        assertTrue(extracted.scores[0].entry.isFavorite)
        assertEquals(hash1, extracted.scores[0].entry.contentHash)
        assertEquals(14, extracted.scores[0].entry.lastMeasureIndex)
        assertEquals(1, extracted.manifest.playlists.size)
        assertEquals(listOf("s2", "s1"), extracted.manifest.playlists[0].scoreIds)
        assertEquals(1, extracted.manifest.trustedPeers.size)
        assertEquals("Claire", extracted.manifest.trustedPeers[0].displayName)
    }

    @Test
    fun `v1 manifest without new optional fields still decodes cleanly`() {
        val v1Json = """
            {
              "version": 1,
              "type": "SCORE",
              "title": "Legacy",
              "groupTag": "Perso",
              "exportedAtEpochMs": 1234,
              "scores": [
                {
                  "id": "old-1",
                  "title": "Legacy",
                  "composer": "",
                  "groupTag": "Perso",
                  "format": "MUSIC_XML",
                  "entryPath": "scores/Legacy.musicxml",
                  "presetJson": "{}"
                }
              ]
            }
        """.trimIndent()

        val decoded = OstinatiPackageZip.decodeManifest(v1Json)
        assertEquals(1, decoded.version)
        assertEquals(OstinatiPackageType.SCORE, decoded.type)
        assertEquals(1, decoded.scores.size)
        assertEquals(false, decoded.scores[0].isFavorite)
        assertEquals("", decoded.scores[0].contentHash)
        assertTrue(decoded.playlists.isEmpty())
        assertTrue(decoded.trustedPeers.isEmpty())
    }
}
