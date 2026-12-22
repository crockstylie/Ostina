package fr.antoinehory.ostina.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import fr.antoinehory.ostina.data.local.dao.PlaylistDao
import fr.antoinehory.ostina.data.local.dao.ScoreDao
import fr.antoinehory.ostina.data.local.dao.TrustedPeerDao
import fr.antoinehory.ostina.data.local.entity.PlaylistEntity
import fr.antoinehory.ostina.data.local.entity.PlaylistItemEntity
import fr.antoinehory.ostina.data.local.entity.ScoreEntity
import fr.antoinehory.ostina.data.local.entity.TrustedPeerEntity

/**
 * Base de données locale Room v1 (100 % hors-ligne, schémas exportés dans `app/schemas/`).
 * Ne stocke aucun blob XML lourd : uniquement les métadonnées indexées et chemins relatifs.
 */
@Database(
    entities = [
        ScoreEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        TrustedPeerEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun scoreDao(): ScoreDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun trustedPeerDao(): TrustedPeerDao

    companion object {
        const val DATABASE_NAME = "ostina.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                ).build().also { instance = it }
            }
        }
    }
}
