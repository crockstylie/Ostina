package fr.antoinehory.ostina.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.antoinehory.ostina.data.local.entity.PlaylistEntity
import fr.antoinehory.ostina.data.local.entity.PlaylistItemEntity
import fr.antoinehory.ostina.data.local.entity.ScoreEntity
import fr.antoinehory.ostina.data.local.entity.TrustedPeerEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun scoreDao_upsertAndUpdatePreset() = runBlocking {
        val entity = ScoreEntity(
            id = "s1",
            title = "Branle de Champagne",
            composer = "Gervaise",
            format = "MUSIC_XML",
            groupTag = "Medieval",
            relativeFilePath = "s1.musicxml",
            measureCount = 32,
            estimatedDurationSec = 75,
            instrumentsSummary = "Flute, Drum",
            trackCount = 2,
            defaultTempoBpm = 112,
            lastMeasureIndex = 0,
            lastOpenedAt = 100L,
            createdAt = 100L,
            presetJson = "{}"
        )
        db.scoreDao().upsert(entity)
        db.scoreDao().updatePreset("s1", "{\"zoomScale\":1.2}", lastMeasureIndex = 8, lastOpenedAt = 200L)

        val loaded = db.scoreDao().getById("s1")
        assertNotNull(loaded)
        assertEquals(8, loaded?.lastMeasureIndex)
        assertEquals("{\"zoomScale\":1.2}", loaded?.presetJson)
        assertEquals(listOf("Medieval"), db.scoreDao().observeGroupTags().first())
    }

    @Test
    fun playlistDao_cascadeDeletesItemsWhenScoreDeleted() = runBlocking {
        val score = ScoreEntity(
            id = "s1", title = "A", composer = "", format = "MUSIC_XML", groupTag = "",
            relativeFilePath = "s1.musicxml", measureCount = 16, estimatedDurationSec = 30,
            instrumentsSummary = "Piano", trackCount = 1, defaultTempoBpm = 120,
            lastMeasureIndex = 0, lastOpenedAt = 1L, createdAt = 1L, presetJson = "{}"
        )
        val pl = PlaylistEntity("p1", "Setlist 1", "Fanfare", 1L, 1L)
        db.scoreDao().upsert(score)
        db.playlistDao().upsertPlaylist(pl)
        db.playlistDao().upsertItems(listOf(PlaylistItemEntity("i1", "p1", "s1", 0)))

        assertEquals(1, db.playlistDao().getItemsForPlaylist("p1").size)
        db.scoreDao().deleteById("s1")
        assertEquals(0, db.playlistDao().getItemsForPlaylist("p1").size)
    }

    @Test
    fun trustedPeerDao_upsertAndDelete() = runBlocking {
        val peer = TrustedPeerEntity("peer1", "Antoine", "Tuba", 10L, 20L)
        db.trustedPeerDao().upsert(peer)
        assertEquals("Antoine", db.trustedPeerDao().getById("peer1")?.displayName)
        db.trustedPeerDao().deleteById("peer1")
        assertNull(db.trustedPeerDao().getById("peer1"))
    }
}
