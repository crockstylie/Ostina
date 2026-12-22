package fr.antoinehory.ostinati.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import fr.antoinehory.ostinati.data.local.entity.PlaylistEntity
import fr.antoinehory.ostinati.data.local.entity.PlaylistItemEntity
import fr.antoinehory.ostinati.data.local.entity.ScoreEntity
import fr.antoinehory.ostinati.data.local.entity.TrustedPeerEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
            presetJson = "{}",
            contentHash = "abc123",
            cachedXmlPath = "cache_s1.musicxml"
        )
        db.scoreDao().upsert(entity)
        db.scoreDao().updatePreset("s1", "{\"zoomScale\":1.2}", lastMeasureIndex = 8, lastOpenedAt = 200L)

        val loaded = db.scoreDao().getById("s1")
        assertNotNull(loaded)
        assertEquals(8, loaded?.lastMeasureIndex)
        assertEquals("{\"zoomScale\":1.2}", loaded?.presetJson)
        assertEquals("abc123", loaded?.contentHash)
        assertEquals("cache_s1.musicxml", loaded?.cachedXmlPath)
        assertEquals("s1", db.scoreDao().getByContentHash("abc123")?.id)
        assertNull(db.scoreDao().getByContentHash(""))
        assertEquals(listOf("Medieval"), db.scoreDao().observeGroupTags().first())
    }

    @Test
    fun playlistDao_cascadeDeletesItemsWhenScoreDeleted() = runBlocking {
        val score = ScoreEntity(
            id = "s1", title = "A", composer = "", format = "MUSIC_XML", groupTag = "",
            relativeFilePath = "s1.musicxml", measureCount = 16, estimatedDurationSec = 30,
            instrumentsSummary = "Piano", trackCount = 1, defaultTempoBpm = 120,
            lastMeasureIndex = 0, lastOpenedAt = 1L, createdAt = 1L, presetJson = "{}",
            contentHash = "hash1", cachedXmlPath = null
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

    @Test
    fun migration1To2_addsContentHashAndCachedXmlPath() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_1_2.db"
        context.deleteDatabase(dbName)

        // Create v1 schema manually and insert a row
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `scores` (
                            `id` TEXT NOT NULL,
                            `title` TEXT NOT NULL,
                            `composer` TEXT NOT NULL,
                            `format` TEXT NOT NULL,
                            `group_tag` TEXT NOT NULL,
                            `relative_file_path` TEXT NOT NULL,
                            `measure_count` INTEGER NOT NULL,
                            `estimated_duration_sec` INTEGER NOT NULL,
                            `instruments_summary` TEXT NOT NULL,
                            `track_count` INTEGER NOT NULL,
                            `default_tempo_bpm` INTEGER NOT NULL,
                            `last_measure_index` INTEGER NOT NULL,
                            `last_opened_at` INTEGER NOT NULL,
                            `created_at` INTEGER NOT NULL,
                            `preset_json` TEXT NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO scores VALUES (
                            'legacy1', 'Legacy Score', 'Anon', 'MSCZ', 'Fanfare', 'legacy1.mscz',
                            12, 24, 'Tuba', 1, 120, 3, 50, 40, '{}'
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val rawDb = helper.writableDatabase
        AppDatabase.MIGRATION_1_2.migrate(rawDb)

        rawDb.query("SELECT id, content_hash, cached_xml_path FROM scores WHERE id = 'legacy1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("legacy1", cursor.getString(0))
            assertEquals("", cursor.getString(1))
            assertTrue(cursor.isNull(2))
        }
        rawDb.query("PRAGMA index_list('scores')").use { cursor ->
            val indexes = mutableListOf<String>()
            while (cursor.moveToNext()) {
                indexes.add(cursor.getString(1))
            }
            assertTrue(indexes.contains("index_scores_content_hash"))
        }

        AppDatabase.MIGRATION_2_3.migrate(rawDb)
        rawDb.query("SELECT is_favorite FROM scores WHERE id = 'legacy1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }

        helper.close()
        context.deleteDatabase(dbName)
    }
}
