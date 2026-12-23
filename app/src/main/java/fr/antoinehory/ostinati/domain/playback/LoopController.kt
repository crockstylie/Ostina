package fr.antoinehory.ostinati.domain.playback

import fr.antoinehory.ostinati.domain.model.LoopRange
import fr.antoinehory.ostinati.domain.model.RehearsalSection
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Boucle nommée sauvegardable par partition. */
data class NamedLoop(
    val id: String,
    val name: String,
    val range: LoopRange
)

/** Configuration de la boucle progressive (*Speed Trainer*). */
data class SpeedTrainerConfig(
    val enabled: Boolean = false,
    val startRatio: Float = 0.70f,
    val targetRatio: Float = 1.00f,
    val stepRatio: Float = 0.05f,
    val passesPerStep: Int = 2
) {
    init {
        require(startRatio in 0.25f..2.0f) { "startRatio must be in 0.25..2.0" }
        require(targetRatio in 0.25f..2.0f) { "targetRatio must be in 0.25..2.0" }
        require(stepRatio > 0.0f) { "stepRatio must be > 0" }
        require(passesPerStep >= 1) { "passesPerStep must be >= 1" }
    }
}

/** État immuable complet du contrôleur de boucles A/B et *Speed Trainer*. */
data class LoopState(
    val activeLoop: LoopRange? = null,
    val pendingStartMeasure: Int? = null,
    val namedLoops: List<NamedLoop> = emptyList(),
    val speedTrainer: SpeedTrainerConfig = SpeedTrainerConfig(),
    val currentTempoRatio: Float = 1.0f,
    val currentPassInStep: Int = 0,
    val completedIterations: Int = 0
) {
    val isLoopEnabled: Boolean get() = activeLoop != null
}

/**
 * Machine à états pure Kotlin gérant :
 * - la sélection tactile de boucle **Mesure A → Mesure B** ;
 * - la sélection en 1 tap d'une section (`RehearsalSection`) ou du morceau entier ;
 * - les boucles nommées multiples par partition ;
 * - la **boucle progressive (Speed Trainer)** (`startRatio` → `targetRatio` par paliers).
 */
class LoopController(
    initialState: LoopState = LoopState()
) {
    var state: LoopState = initialState
        private set

    /**
     * Gère un tap tactile sur une mesure lors de la sélection A/B :
     * 1. Premier tap → mémorise la borne A ([LoopState.pendingStartMeasure]).
     * 2. Re-tap sur la même mesure A → annule immédiatement la sélection en attente.
     * 3. Second tap sur une autre mesure B → crée la boucle `[min(A,B), max(A,B)]` et efface la borne en attente.
     */
    fun onMeasureTap(measureIndex: Int, totalMeasures: Int? = null): LoopState {
        val safeMeasure = clampMeasure(measureIndex, totalMeasures)
        val pending = state.pendingStartMeasure
        state = when {
            pending == null -> state.copy(pendingStartMeasure = safeMeasure)
            safeMeasure == pending -> state.copy(pendingStartMeasure = null)
            else -> {
                val range = LoopRange(
                    startMeasureIndex = min(pending, safeMeasure),
                    endMeasureIndex = max(pending, safeMeasure)
                )
                state.copy(
                    activeLoop = range,
                    pendingStartMeasure = null,
                    currentPassInStep = 0,
                    completedIterations = 0
                )
            }
        }
        return state
    }

    /** Définit directement une boucle A/B entre deux mesures (inclusives, 0-based). */
    fun setLoopMeasures(
        startMeasureIndex: Int,
        endMeasureIndex: Int,
        label: String? = null,
        totalMeasures: Int? = null
    ): LoopState {
        val safeStart = clampMeasure(startMeasureIndex, totalMeasures)
        val safeEnd = clampMeasure(endMeasureIndex, totalMeasures)
        val range = LoopRange(
            startMeasureIndex = min(safeStart, safeEnd),
            endMeasureIndex = max(safeStart, safeEnd),
            label = label
        )
        state = state.copy(
            activeLoop = range,
            pendingStartMeasure = null,
            currentPassInStep = 0,
            completedIterations = 0
        )
        return state
    }

    /** Active en 1 tap une boucle sur un repère de répétition (`A`, `B`, `Refrain`…). */
    fun selectSection(section: RehearsalSection, totalMeasures: Int? = null): LoopState {
        return setLoopMeasures(
            startMeasureIndex = section.startMeasureIndex,
            endMeasureIndex = section.endMeasureIndex,
            label = section.label,
            totalMeasures = totalMeasures
        )
    }

    /** Active la boucle sur le morceau entier. */
    fun selectWholeScore(totalMeasures: Int): LoopState {
        if (totalMeasures <= 0) return state
        return setLoopMeasures(
            startMeasureIndex = 0,
            endMeasureIndex = totalMeasures - 1,
            label = "ALL",
            totalMeasures = totalMeasures
        )
    }

    /** Désactive la boucle active et annule toute sélection A en attente. */
    fun clearLoop(): LoopState {
        state = state.copy(
            activeLoop = null,
            pendingStartMeasure = null,
            currentPassInStep = 0,
            completedIterations = 0
        )
        return state
    }

    /** Réinitialise intégralement les boucles actives, boucles nommées, *Speed Trainer* et ratio tempo. */
    fun resetAll(): LoopState {
        state = LoopState()
        return state
    }

    /** Enregistre la boucle active dans la liste des boucles nommées. */
    fun saveActiveLoop(id: String, name: String): LoopState {
        val active = state.activeLoop ?: return state
        val trimmed = name.trim().ifEmpty {
            "M.${active.startMeasureIndex + 1}–${active.endMeasureIndex + 1}"
        }
        val entry = NamedLoop(id = id, name = trimmed, range = active.copy(label = trimmed))
        val updated = state.namedLoops.filterNot { it.id == id } + entry
        state = state.copy(namedLoops = updated, activeLoop = entry.range)
        return state
    }

    /** Active une boucle nommée existante par son identifiant. */
    fun activateNamedLoop(id: String): LoopState {
        val found = state.namedLoops.firstOrNull { it.id == id } ?: return state
        state = state.copy(
            activeLoop = found.range,
            pendingStartMeasure = null,
            currentPassInStep = 0,
            completedIterations = 0
        )
        return state
    }

    /** Supprime une boucle nommée par son identifiant. */
    fun removeNamedLoop(id: String): LoopState {
        state = state.copy(namedLoops = state.namedLoops.filterNot { it.id == id })
        return state
    }

    /** Met à jour la configuration du *Speed Trainer* et remet le tempo au départ si activé. */
    fun configureSpeedTrainer(config: SpeedTrainerConfig): LoopState {
        val nextTempo = if (config.enabled) config.startRatio else state.currentTempoRatio
        state = state.copy(
            speedTrainer = config,
            currentTempoRatio = nextTempo.coerceIn(MIN_TEMPO_RATIO, MAX_TEMPO_RATIO),
            currentPassInStep = 0,
            completedIterations = 0
        )
        return state
    }

    /** Définit manuellement le ratio de tempo (`0.25f .. 2.00f`). */
    fun setManualTempoRatio(ratio: Float): LoopState {
        state = state.copy(currentTempoRatio = ratio.coerceIn(MIN_TEMPO_RATIO, MAX_TEMPO_RATIO))
        return state
    }

    /** Réinitialise la progression du *Speed Trainer* à son tempo de départ. */
    fun resetSpeedTrainer(): LoopState {
        val config = state.speedTrainer
        state = state.copy(
            currentTempoRatio = if (config.enabled) config.startRatio else state.currentTempoRatio,
            currentPassInStep = 0,
            completedIterations = 0
        )
        return state
    }

    /**
     * Appelé à chaque fin d'itération de la boucle active.
     * Si le *Speed Trainer* est activé, fait progresser le tempo vers [SpeedTrainerConfig.targetRatio]
     * après [SpeedTrainerConfig.passesPerStep] passages réussis.
     *
     * Retourne le nouveau ratio de tempo (arrondi au centième pour éviter la dérive flottante).
     */
    fun onLoopIterationCompleted(): Float {
        val config = state.speedTrainer
        val nextTotal = state.completedIterations + 1
        if (!config.enabled) {
            state = state.copy(completedIterations = nextTotal)
            return state.currentTempoRatio
        }

        val nextPass = state.currentPassInStep + 1
        return if (nextPass >= config.passesPerStep) {
            val increased = (state.currentTempoRatio + config.stepRatio)
                .coerceAtMost(config.targetRatio)
                .coerceIn(MIN_TEMPO_RATIO, MAX_TEMPO_RATIO)
            val rounded = roundTempoRatio(increased)
            state = state.copy(
                currentTempoRatio = rounded,
                currentPassInStep = 0,
                completedIterations = nextTotal
            )
            rounded
        } else {
            state = state.copy(
                currentPassInStep = nextPass,
                completedIterations = nextTotal
            )
            state.currentTempoRatio
        }
    }

    private fun clampMeasure(measureIndex: Int, totalMeasures: Int?): Int {
        val nonNegative = max(0, measureIndex)
        return if (totalMeasures != null && totalMeasures > 0) {
            min(nonNegative, totalMeasures - 1)
        } else {
            nonNegative
        }
    }

    companion object {
        const val MIN_TEMPO_RATIO: Float = 0.25f
        const val MAX_TEMPO_RATIO: Float = 2.00f

        fun roundTempoRatio(ratio: Float): Float {
            return (ratio * 100.0f).roundToInt() / 100.0f
        }
    }
}
