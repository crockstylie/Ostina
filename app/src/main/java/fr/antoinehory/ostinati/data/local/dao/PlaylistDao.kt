package fr.antoinehory.ostinati.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import fr.antoinehory.ostinati.data.local.entity.PlaylistEntity
import fr.antoinehory.ostinati.data.local.entity.PlaylistItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {

    @Query("SELECT * FROM playlists ORDER BY updated_at DESC, created_at DESC")
    fun observeAllPlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT DISTINCT group_tag FROM playlists WHERE group_tag != '' ORDER BY group_tag ASC")
    fun observeGroupTags(): Flow<List<String>>

    @Query("SELECT * FROM playlist_items ORDER BY playlist_id ASC, position ASC")
    fun observeAllItems(): Flow<List<PlaylistItemEntity>>

    @Query("SELECT * FROM playlist_items WHERE playlist_id = :playlistId ORDER BY position ASC")
    suspend fun getItemsForPlaylist(playlistId: String): List<PlaylistItemEntity>

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    suspend fun getPlaylistById(id: String): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Update
    suspend fun updatePlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<PlaylistItemEntity>)

    @Query("DELETE FROM playlist_items WHERE playlist_id = :playlistId")
    suspend fun clearItemsForPlaylist(playlistId: String)

    @Query("DELETE FROM playlist_items WHERE id = :itemId")
    suspend fun deleteItemById(itemId: String)

    @Transaction
    suspend fun replacePlaylistItems(playlistId: String, items: List<PlaylistItemEntity>, updatedAt: Long) {
        clearItemsForPlaylist(playlistId)
        if (items.isNotEmpty()) {
            upsertItems(items)
        }
        touchPlaylist(playlistId, updatedAt)
    }

    @Query("UPDATE playlists SET updated_at = :updatedAt WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: String, updatedAt: Long)

    @Query("UPDATE playlists SET group_tag = :newTag, updated_at = :updatedAt WHERE LOWER(group_tag) = LOWER(:oldTag)")
    suspend fun renameGroupTag(oldTag: String, newTag: String, updatedAt: Long)
}
