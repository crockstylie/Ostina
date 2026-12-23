package fr.antoinehory.ostinati.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import fr.antoinehory.ostinati.data.local.dao.PlaylistDao
import fr.antoinehory.ostinati.data.local.dao.ScoreDao
import fr.antoinehory.ostinati.data.local.dao.TrustedPeerDao
import fr.antoinehory.ostinati.data.local.entity.PlaylistEntity
import fr.antoinehory.ostinati.data.local.entity.PlaylistItemEntity
import fr.antoinehory.ostinati.data.local.entity.ScoreEntity
import fr.antoinehory.ostinati.data.local.entity.TrustedPeerEntity

/**
 * Base de données locale Room v4 (100 % hors-ligne, schémas exportés dans `app/schemas/`).
 * Ne stocke aucun blob XML lourd : uniquement les métadonnées indexées, SHA-256 et chemins relatifs.
 */
@Database(
    entities = [
        ScoreEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        TrustedPeerEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun scoreDao(): ScoreDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun trustedPeerDao(): TrustedPeerDao

    companion object {
        const val DATABASE_NAME = "ostinati.db"

        /**
         * Migration explicite v1 → v2 :
         * - Ajoute `content_hash` (SHA-256 hex, indexé) pour la déduplication fiable à l'import
         * - Ajoute `cached_xml_path` (chemin relatif vers le cache MusicXML canonique)
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scores ADD COLUMN content_hash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE scores ADD COLUMN cached_xml_path TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_scores_content_hash ON scores(content_hash)"
                )
            }
        }

        /**
         * Migration explicite v2 → v3 :
         * - Ajoute `is_favorite` (favoris utilisateur pour la puce `★ Favoris` et les actions en lot)
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scores ADD COLUMN is_favorite INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Migration explicite v3 → v4 (Lot 9.7) :
         * - Ajoute `play_count`, `total_practice_sec` et `last_played_at` pour le suivi de travail
         */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scores ADD COLUMN play_count INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE scores ADD COLUMN total_practice_sec INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE scores ADD COLUMN last_played_at INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
