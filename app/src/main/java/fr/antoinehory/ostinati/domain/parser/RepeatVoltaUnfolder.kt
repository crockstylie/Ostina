package fr.antoinehory.ostinati.domain.parser

import fr.antoinehory.ostinati.domain.model.ScoreMeasure

/**
 * Calcule l'ordre de lecture déroulé (index de mesures 0-based) en respectant
 * les barres de reprise (`|: ... :|`) et les crochets de reprise (Voltas `1.` / `2.`,
 * mono- ou multi-mesures), conformément à ADR-017.
 */
object RepeatVoltaUnfolder {

    /**
     * Retourne la liste des index de mesures gravées (0-based) dans leur ordre chronologique d'exécution.
     * Exemple : 6 mesures avec `|:` en M.1, boîte `1.` sur M.3-M.4 (`:|` fin M.4), boîte `2.` sur M.5-M.6 :
     * -> `[0, 1, 2, 3, 0, 1, 4, 5]`.
     */
    fun unfoldMeasureIndices(measures: List<ScoreMeasure>, maxOutputMeasures: Int = 4096): List<Int> {
        if (measures.isEmpty()) return emptyList()

        // Pré-calcul de la plage de chaque volta (startIdx..endIdx -> ensemble de numéros de passage)
        val voltaPassesAtIndex = arrayOfNulls<Set<Int>>(measures.size)
        var i = 0
        while (i < measures.size) {
            val startNumStr = measures[i].endingStartNumber
            if (startNumStr != null) {
                val passes = parseEndingPasses(startNumStr)
                var end = i
                // Une volta se ferme sur endingStopType != null, ou avant la prochaine volta, ou à la fin.
                while (end < measures.size) {
                    if (passes.isNotEmpty()) {
                        voltaPassesAtIndex[end] = passes
                    }
                    if (measures[end].endingStopType != null) break
                    if (end > i && measures[end].endingStartNumber != null) {
                        // Sécurité : si une nouvelle volta commence sans stop explicite, arrêter à end-1
                        voltaPassesAtIndex[end] = null
                        break
                    }
                    if (measures[end].endRepeat) break
                    end++
                }
                i = end + 1
            } else {
                i++
            }
        }

        val result = mutableListOf<Int>()
        var idx = 0
        var repeatStart = 0
        var pass = 1
        val completedRepeats = mutableSetOf<Int>()

        while (idx < measures.size && result.size < maxOutputMeasures) {
            val m = measures[idx]
            if (m.startRepeat && idx != repeatStart) {
                repeatStart = idx
                pass = 1
            }

            // Si la mesure appartient à une volta, vérifier si elle s'applique au passage courant
            val allowedPasses = voltaPassesAtIndex[idx]
            if (allowedPasses != null && pass !in allowedPasses) {
                idx++
                continue
            }

            result.add(idx)

            if (m.endRepeat && idx !in completedRepeats) {
                completedRepeats.add(idx)
                pass++
                idx = repeatStart
                continue
            }

            idx++
        }

        return result
    }

    internal fun parseEndingPasses(raw: String): Set<Int> {
        val result = mutableSetOf<Int>()
        val tokens = raw.split(',', ';', ' ', '/').map { it.trim().trimEnd('.') }.filter { it.isNotEmpty() }
        for (token in tokens) {
            if ('-' in token) {
                val parts = token.split('-')
                val a = parts.getOrNull(0)?.toIntOrNull()
                val b = parts.getOrNull(1)?.toIntOrNull()
                if (a != null && b != null && a <= b) {
                    for (p in a..b) result.add(p)
                }
            } else {
                token.toIntOrNull()?.let { result.add(it) }
            }
        }
        return result
    }
}
