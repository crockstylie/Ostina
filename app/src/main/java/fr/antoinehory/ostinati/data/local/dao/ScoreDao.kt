package fr.antoinehory.ostinati.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import fr.antoinehory.ostinati.data.local.entity.ScoreEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScoreDao {

    @Query("SELECT * FROM scores ORDER BY last_opened_at DESC, created_at DESC")
    fun observeAll(): Flow<List<ScoreEntity>>

    @Query("SELECT DISTINCT group_tag FROM scores WHERE group_tag != '' ORDER BY group_tag ASC")
    fun observeGroupTags(): Flow<List<String>>

    @Query("SELECT * FROM scores WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ScoreEntity?

    @Query("SELECT * FROM scores WHERE content_hash = :contentHash AND content_hash != '' LIMIT 1")
    suspend fun getByContentHash(contentHash: String): ScoreEntity?

    @Query("SELECT * FROM scores ORDER BY last_opened_at DESC, created_at DESC LIMIT 1")
    suspend fun getMostRecent(): ScoreEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ScoreEntity)

    @Update
    suspend fun update(entity: ScoreEntity)

    @Query(
        "UPDATE scores SET preset_json = :presetJson, last_measure_index = :lastMeasureIndex, " +
            "last_opened_at = :lastOpenedAt WHERE id = :scoreId"
    )
    suspend fun updatePreset(
        scoreId: String,
        presetJson: String,
        lastMeasureIndex: Int,
        lastOpenedAt: Long
    )

    @Query("UPDATE scores SET group_tag = :groupTag WHERE id = :scoreId")
    suspend fun updateGroupTag(scoreId: String, groupTag: String)

    @Query("UPDATE scores SET group_tag = :groupTag WHERE id IN (:scoreIds)")
    suspend fun updateGroupTags(scoreIds: List<String>, groupTag: String)

    @Query("UPDATE scores SET group_tag = :newTag WHERE LOWER(group_tag) = LOWER(:oldTag)")
    suspend fun renameGroupTag(oldTag: String, newTag: String)

    @Query("UPDATE scores SET is_favorite = :isFavorite WHERE id = :scoreId")
    suspend fun updateFavorite(scoreId: String, isFavorite: Boolean)

    @Query("UPDATE scores SET is_favorite = :isFavorite WHERE id IN (:scoreIds)")
    suspend fun updateFavorites(scoreIds: List<String>, isFavorite: Boolean)

    @Query("UPDATE scores SET cached_xml_path = :cachedXmlPath WHERE id = :scoreId")
    suspend fun updateCachedXmlPath(scoreId: String, cachedXmlPath: String?)

    @Query("UPDATE scores SET content_hash = :contentHash WHERE id = :scoreId")
    suspend fun updateContentHash(scoreId: String, contentHash: String)

    @Query("UPDATE scores SET last_opened_at = :lastOpenedAt WHERE id = :scoreId")
    suspend fun touchLastOpened(scoreId: String, lastOpenedAt: Long)

    @Query(
        "UPDATE scores SET title = :title, composer = :composer, group_tag = :groupTag, " +
            "instruments_summary = :instrumentsSummary WHERE id = :scoreId"
    )
    suspend fun updateMetadata(
        scoreId: String,
        title: String,
        composer: String,
        groupTag: String,
        instrumentsSummary: String
    )

    @Query(
        "UPDATE scores SET play_count = play_count + :playDelta, " +
            "total_practice_sec = total_practice_sec + :addedSec, " +
            "last_played_at = :playedAt WHERE id = :scoreId"
    )
    suspend fun recordPlayStats(
        scoreId: String,
        playDelta: Int,
        addedSec: Long,
        playedAt: Long
    )

    @Query(
        "UPDATE scores SET play_count = 0, total_practice_sec = 0, last_played_at = 0 " +
            "WHERE id = :scoreId"
    )
    suspend fun resetStats(scoreId: String)

    @Delete
    suspend fun delete(entity: ScoreEntity)

    @Query("DELETE FROM scores WHERE id = :scoreId")
    suspend fun deleteById(scoreId: String)

    @Query("DELETE FROM scores WHERE id IN (:scoreIds)")
    suspend fun deleteByIds(scoreIds: List<String>)
}
