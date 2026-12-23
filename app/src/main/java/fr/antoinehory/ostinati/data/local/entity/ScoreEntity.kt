package fr.antoinehory.ostinati.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Entité Room représentant une partition importée dans la bibliothèque locale.
 * Les octets MusicXML / `.mscz` sont stockés dans `filesDir/scores/` (jamais en BLOB SQLite).
 */
@Entity(
    tableName = "scores",
    indices = [
        Index(value = ["group_tag"]),
        Index(value = ["last_opened_at"]),
        Index(value = ["content_hash"])
    ]
)
data class ScoreEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val composer: String,
    val format: String, // ScoreFormat.name
    @ColumnInfo(name = "group_tag")
    val groupTag: String,
    @ColumnInfo(name = "relative_file_path")
    val relativeFilePath: String,
    @ColumnInfo(name = "measure_count")
    val measureCount: Int,
    @ColumnInfo(name = "estimated_duration_sec")
    val estimatedDurationSec: Int,
    @ColumnInfo(name = "instruments_summary")
    val instrumentsSummary: String,
    @ColumnInfo(name = "track_count")
    val trackCount: Int,
    @ColumnInfo(name = "default_tempo_bpm")
    val defaultTempoBpm: Int,
    @ColumnInfo(name = "last_measure_index")
    val lastMeasureIndex: Int,
    @ColumnInfo(name = "last_opened_at")
    val lastOpenedAt: Long,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "preset_json")
    val presetJson: String,
    @ColumnInfo(name = "content_hash", defaultValue = "")
    val contentHash: String = "",
    @ColumnInfo(name = "cached_xml_path")
    val cachedXmlPath: String? = null,
    @ColumnInfo(name = "is_favorite", defaultValue = "0")
    val isFavorite: Boolean = false,
    @ColumnInfo(name = "play_count", defaultValue = "0")
    val playCount: Int = 0,
    @ColumnInfo(name = "total_practice_sec", defaultValue = "0")
    val totalPracticeSec: Long = 0L,
    @ColumnInfo(name = "last_played_at", defaultValue = "0")
    val lastPlayedAt: Long = 0L
)
