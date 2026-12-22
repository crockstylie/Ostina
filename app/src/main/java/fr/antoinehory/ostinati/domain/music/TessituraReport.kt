package fr.antoinehory.ostinati.domain.music

import kotlin.math.roundToInt

/** Évaluation de jouabilité d'une note face à la tessiture d'un instrument. */
enum class TessituraStatus {
    COMFORT,
    TENSE,
    OUT_OF_RANGE
}

/**
 * Rapport d'analyse de tessiture enrichi (ADR-016).
 * Toutes les plages sont évaluées en **MIDI concert** (sons réels).
 */
data class TessituraReport(
    val instrument: InstrumentProfile,
    val totalNotes: Int,
    val lowestConcertMidi: Int?,
    val highestConcertMidi: Int?,
    val comfortPercent: Int,
    val tensePercent: Int,
    val outOfRangePercent: Int,
    val notesBelowComfort: Int,
    val notesAboveComfort: Int,
    val criticalMeasures: List<Int>,
    /** Suggestion automatique d'octave (`-1`, `0`, `+1`) pour maximiser la zone de confort. */
    val recommendedOctaveShift: Int,
    val appliedOctaveShift: Int = 0
) {
    val rangeLabel: String
        get() = if (lowestConcertMidi != null && highestConcertMidi != null) {
            "${PitchMath.formatMidiNote(lowestConcertMidi)}–${PitchMath.formatMidiNote(highestConcertMidi)}"
        } else {
            "—"
        }

    val isComfortable: Boolean get() = outOfRangePercent == 0 && tensePercent <= 15
}

/** Analyseur de tessiture pur Kotlin. */
object TessituraAnalyzer {

    /**
     * Analyse une liste de notes `(measureNumber1Based, concertMidi)` pour [targetInstrument].
     * [appliedOctaveShift] (`-1`, `0`, `+1`) permet de simuler un bouton `-8va` / `+8va` instantané.
     */
    fun analyze(
        concertNotes: List<Pair<Int, Int>>,
        targetInstrument: InstrumentProfile,
        appliedOctaveShift: Int = 0,
        maxCriticalMeasures: Int = 6
    ): TessituraReport {
        if (concertNotes.isEmpty()) {
            return TessituraReport(
                instrument = targetInstrument,
                totalNotes = 0,
                lowestConcertMidi = null,
                highestConcertMidi = null,
                comfortPercent = 100,
                tensePercent = 0,
                outOfRangePercent = 0,
                notesBelowComfort = 0,
                notesAboveComfort = 0,
                criticalMeasures = emptyList(),
                recommendedOctaveShift = 0,
                appliedOctaveShift = appliedOctaveShift
            )
        }

        val shiftSemitones = appliedOctaveShift * 12
        var lowest = Int.MAX_VALUE
        var highest = Int.MIN_VALUE
        var comfortCount = 0
        var tenseCount = 0
        var outCount = 0
        var belowComfort = 0
        var aboveComfort = 0
        val critical = linkedSetOf<Int>()

        for ((measureNum, rawConcertMidi) in concertNotes) {
            val midi = rawConcertMidi + shiftSemitones
            if (midi < lowest) lowest = midi
            if (midi > highest) highest = midi

            when (classify(midi, targetInstrument)) {
                TessituraStatus.COMFORT -> comfortCount++
                TessituraStatus.TENSE -> {
                    tenseCount++
                    if (midi < targetInstrument.comfortRangeMidi.first) belowComfort++
                    if (midi > targetInstrument.comfortRangeMidi.last) aboveComfort++
                    if (critical.size < maxCriticalMeasures) critical.add(measureNum)
                }
                TessituraStatus.OUT_OF_RANGE -> {
                    outCount++
                    if (midi < targetInstrument.comfortRangeMidi.first) belowComfort++
                    if (midi > targetInstrument.comfortRangeMidi.last) aboveComfort++
                    if (critical.size < maxCriticalMeasures) critical.add(measureNum)
                }
            }
        }

        val total = concertNotes.size.toFloat()
        val comfortPct = ((comfortCount / total) * 100f).roundToInt().coerceIn(0, 100)
        val outPct = ((outCount / total) * 100f).roundToInt().coerceIn(0, 100)
        val tensePct = (100 - comfortPct - outPct).coerceIn(0, 100)

        // Calcul de la recommandation d'octave optimale en comparant 0, +1 et -1
        val recommended = if (appliedOctaveShift == 0) {
            val baseOut = countComfortViolations(concertNotes, targetInstrument, 0)
            val upOut = countComfortViolations(concertNotes, targetInstrument, 1)
            val downOut = countComfortViolations(concertNotes, targetInstrument, -1)
            when {
                baseOut == 0 -> 0
                upOut < baseOut && upOut <= downOut -> 1
                downOut < baseOut -> -1
                else -> 0
            }
        } else {
            0
        }

        return TessituraReport(
            instrument = targetInstrument,
            totalNotes = concertNotes.size,
            lowestConcertMidi = lowest,
            highestConcertMidi = highest,
            comfortPercent = comfortPct,
            tensePercent = tensePct,
            outOfRangePercent = outPct,
            notesBelowComfort = belowComfort,
            notesAboveComfort = aboveComfort,
            criticalMeasures = critical.toList(),
            recommendedOctaveShift = recommended,
            appliedOctaveShift = appliedOctaveShift
        )
    }

    private fun classify(midi: Int, instrument: InstrumentProfile): TessituraStatus = when {
        midi in instrument.comfortRangeMidi -> TessituraStatus.COMFORT
        midi in instrument.extremeRangeMidi -> TessituraStatus.TENSE
        else -> TessituraStatus.OUT_OF_RANGE
    }

    private fun countComfortViolations(
        notes: List<Pair<Int, Int>>,
        instrument: InstrumentProfile,
        octaveShift: Int
    ): Int {
        val offset = octaveShift * 12
        var score = 0
        for ((_, midi) in notes) {
            val shifted = midi + offset
            when {
                shifted !in instrument.extremeRangeMidi -> score += 3
                shifted !in instrument.comfortRangeMidi -> score += 1
            }
        }
        return score
    }
}
