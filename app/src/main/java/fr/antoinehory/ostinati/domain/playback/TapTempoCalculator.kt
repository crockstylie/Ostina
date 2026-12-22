package fr.antoinehory.ostinati.domain.playback

import kotlin.math.roundToInt

/**
 * Calculateur de tempo par tapotement (`Tap Tempo`) en Kotlin pur.
 * Moyenne glissante sur les 6 derniers taps avec réinitialisation automatique après 2 s d'inactivité.
 */
class TapTempoCalculator(
    private val maxTaps: Int = DEFAULT_MAX_TAPS,
    private val resetTimeoutMs: Long = DEFAULT_RESET_TIMEOUT_MS,
    private val minBpm: Int = 30,
    private val maxBpm: Int = 260
) {
    private val timestamps = ArrayDeque<Long>()

    /** Enregistre un tap à [timestampMs] et retourne le BPM estimé (ou `null` après le 1er tap). */
    fun tap(timestampMs: Long): Int? {
        if (timestamps.isNotEmpty() && timestampMs - timestamps.last() > resetTimeoutMs) {
            timestamps.clear()
        }
        timestamps.addLast(timestampMs)
        while (timestamps.size > maxTaps) {
            timestamps.removeFirst()
        }
        if (timestamps.size < 2) return null

        var totalInterval = 0L
        val list = timestamps.toList()
        for (i in 1 until list.size) {
            totalInterval += (list[i] - list[i - 1]).coerceAtLeast(1L)
        }
        val avgIntervalMs = totalInterval.toDouble() / (list.size - 1).toDouble()
        if (avgIntervalMs <= 0.0) return null
        return (60_000.0 / avgIntervalMs).roundToInt().coerceIn(minBpm, maxBpm)
    }

    fun reset() {
        timestamps.clear()
    }

    companion object {
        const val DEFAULT_MAX_TAPS = 6
        const val DEFAULT_RESET_TIMEOUT_MS = 2_000L
    }
}
