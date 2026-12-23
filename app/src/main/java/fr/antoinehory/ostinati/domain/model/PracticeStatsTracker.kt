package fr.antoinehory.ostinati.domain.model

/**
 * Suivi pur Kotlin (zéro `android.*`) des statistiques de lecture d'une session pupitre (Lot 9.7).
 *
 * Règle métier validée :
 * - `playCount` est incrémenté de `+1` une seule fois par session (ou après rewind) dès que
 *   [PLAY_COUNT_THRESHOLD_MS] ms effectives ont été jouées **ou** que le morceau court s'est terminé.
 * - Les secondes réellement jouées (`PLAYING`) sont cumulées et vidées proprement à chaque flush
 *   (`pause`, `stop`, `ENDED`, `closeReader`, `onCleared`).
 */
class PracticeStatsTracker(
    private val thresholdMs: Long = PLAY_COUNT_THRESHOLD_MS
) {
    private var activeScoreId: String? = null
    private var playingStartedAtMs: Long? = null
    private var accumulatedSessionPlayMs: Long = 0L
    private var unFlushedPracticeMs: Long = 0L
    private var countedThisSession: Boolean = false

    data class StatsDelta(
        val scoreId: String,
        val incrementPlayCount: Boolean,
        val addedPracticeSec: Long,
        val timestampMs: Long
    ) {
        val hasChanges: Boolean get() = incrementPlayCount || addedPracticeSec > 0L
    }

    /** Démarre une nouvelle session pour [scoreId] (sans écraser si identique et déjà active). */
    fun startSession(scoreId: String?) {
        if (activeScoreId == scoreId) return
        activeScoreId = scoreId
        playingStartedAtMs = null
        accumulatedSessionPlayMs = 0L
        unFlushedPracticeMs = 0L
        countedThisSession = false
    }

    /** Marque le début d'une période de lecture effective (`PlaybackStatus.PLAYING`). */
    fun onPlay(nowMs: Long) {
        if (activeScoreId == null) return
        if (playingStartedAtMs == null) {
            playingStartedAtMs = nowMs
        }
    }

    /**
     * Clôture la période de lecture en cours et retourne le delta à persister en base Room.
     * Si [reachedEnd] est `true`, valide le `+1` même pour les morceaux plus courts que [thresholdMs].
     */
    fun flush(nowMs: Long, reachedEnd: Boolean = false): StatsDelta? {
        val scoreId = activeScoreId ?: return null
        val started = playingStartedAtMs
        if (started != null) {
            val elapsed = (nowMs - started).coerceAtLeast(0L)
            accumulatedSessionPlayMs += elapsed
            unFlushedPracticeMs += elapsed
            playingStartedAtMs = null
        }

        val shouldCount = !countedThisSession && (
            accumulatedSessionPlayMs >= thresholdMs ||
                (reachedEnd && accumulatedSessionPlayMs > 0L)
            )
        if (shouldCount) {
            countedThisSession = true
        }

        val wholeSeconds = unFlushedPracticeMs / 1000L
        if (wholeSeconds > 0L) {
            unFlushedPracticeMs -= wholeSeconds * 1000L
        }

        val delta = StatsDelta(
            scoreId = scoreId,
            incrementPlayCount = shouldCount,
            addedPracticeSec = wholeSeconds,
            timestampMs = nowMs
        )
        return if (delta.hasChanges) delta else null
    }

    /** Réinitialise le compteur de session (ex. après `rewindToStart()` / redémarrage morceau). */
    fun onRewind() {
        playingStartedAtMs = null
        accumulatedSessionPlayMs = 0L
        countedThisSession = false
    }

    /** Réinitialise complètement le tracker à la fermeture du lecteur. */
    fun clear() {
        activeScoreId = null
        playingStartedAtMs = null
        accumulatedSessionPlayMs = 0L
        unFlushedPracticeMs = 0L
        countedThisSession = false
    }

    companion object {
        const val PLAY_COUNT_THRESHOLD_MS: Long = 10_000L
    }
}
