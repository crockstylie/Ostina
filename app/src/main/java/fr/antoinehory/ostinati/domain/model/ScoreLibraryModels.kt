package fr.antoinehory.ostinati.domain.model

import kotlin.math.roundToInt

/** Résumé pré-calculé d'une partition pour un affichage instantané dans la Bibliothèque et les Setlists. */
data class ScoreSummaryMetadata(
    val measureCount: Int,
    val estimatedDurationSec: Int,
    val instrumentsSummary: String,
    val trackCount: Int,
    val defaultTempoBpm: Int
)

/** Mode de tri de la bibliothèque (Lot 9.7). */
enum class LibrarySortMode {
    RECENT,
    MOST_PLAYED,
    TITLE_ASC
}

/** Représentation domaine d'une partition stockée dans la bibliothèque locale. */
data class LibraryScore(
    val id: String,
    val title: String,
    val composer: String,
    val format: ScoreFormat,
    val groupTag: String,
    val relativeFilePath: String,
    val measureCount: Int,
    val estimatedDurationSec: Int,
    val instrumentsSummary: String,
    val trackCount: Int,
    val defaultTempoBpm: Int,
    val lastMeasureIndex: Int,
    val lastOpenedAtEpochMs: Long,
    val createdAtEpochMs: Long,
    val preset: PracticePreset,
    val contentHash: String = "",
    val cachedXmlPath: String? = null,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val totalPracticeSec: Long = 0L,
    val lastPlayedAtEpochMs: Long = 0L
)

/** Élément ordonné d'une Setlist / Playlist de répétition. */
data class SetlistItem(
    val id: String,
    val playlistId: String,
    val scoreId: String,
    val position: Int,
    val score: LibraryScore
)

/** Setlist / Playlist complète avec totaux pré-calculés. */
data class Setlist(
    val id: String,
    val name: String,
    val groupTag: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val items: List<SetlistItem>
) {
    val scoreCount: Int get() = items.size
    val totalDurationSec: Int get() = items.sumOf { it.score.estimatedDurationSec }
}

/** Calculateur pur Kotlin des métadonnées pré-calculées à l'import (`ScoreEntity`). */
object ScoreSummaryCalculator {

    fun compute(document: ScoreDocument): ScoreSummaryMetadata {
        val measureCount = document.measureCount
        val baseTempo = document.defaultTempoBpm.coerceIn(20, 320)
        val firstPartMeasures = document.parts.firstOrNull()?.measures.orEmpty()

        var totalSeconds = 0.0
        var activeTempo = baseTempo.toDouble()
        var activeBeats = 4
        var activeBeatType = 4

        if (firstPartMeasures.isNotEmpty()) {
            for (m in firstPartMeasures) {
                m.tempoBpm?.takeIf { it in 20..320 }?.let { activeTempo = it.toDouble() }
                m.timeBeats?.takeIf { it > 0 }?.let { activeBeats = it }
                m.timeBeatType?.takeIf { it > 0 }?.let { activeBeatType = it }
                val quarterNotesInMeasure = activeBeats.toDouble() * (4.0 / activeBeatType.toDouble())
                totalSeconds += quarterNotesInMeasure * (60.0 / activeTempo)
            }
        } else if (measureCount > 0) {
            totalSeconds = measureCount * 4.0 * (60.0 / activeTempo)
        }

        val instrumentsSummary = document.tracks
            .map { it.name.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(", ")

        return ScoreSummaryMetadata(
            measureCount = measureCount,
            estimatedDurationSec = totalSeconds.roundToInt().coerceAtLeast(0),
            instrumentsSummary = instrumentsSummary,
            trackCount = document.tracks.size,
            defaultTempoBpm = baseTempo
        )
    }

    /** Formate une durée en secondes sous la forme compacte `~4 min` ou `~1 h 12`. */
    fun formatEstimatedDuration(totalSeconds: Int): String {
        if (totalSeconds <= 0) return "~0 min"
        val minutes = (totalSeconds + 30) / 60
        return when {
            minutes < 1 -> "<1 min"
            minutes < 60 -> "~$minutes min"
            else -> {
                val h = minutes / 60
                val m = minutes % 60
                if (m == 0) "~${h} h" else "~${h} h ${m.toString().padStart(2, '0')}"
            }
        }
    }

    /** Formate un badge tabulaire compact de statistiques (ex. `10× • 42 min`, `3× • <1 min`). */
    fun formatPracticeStats(playCount: Int, totalPracticeSec: Long): String {
        val minutes = totalPracticeSec / 60L
        val durationPart = when {
            totalPracticeSec <= 0L -> ""
            minutes < 1L -> "<1 min"
            minutes < 60L -> "$minutes min"
            else -> {
                val h = minutes / 60L
                val m = minutes % 60L
                if (m == 0L) "${h}h" else "${h}h${m.toString().padStart(2, '0')}"
            }
        }
        return when {
            playCount > 0 && durationPart.isNotEmpty() -> "${playCount}× • $durationPart"
            playCount > 0 -> "${playCount}×"
            durationPart.isNotEmpty() -> durationPart
            else -> ""
        }
    }
}
