package fr.antoinehory.ostinati.domain.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Calculs purs Kotlin (zéro `android.*`) de luminance relative et contraste WCAG 2.1
 * pour garantir une lisibilité parfaite de toute couleur d'accent personnalisée (Lot 9.5).
 */
object AccentContrast {

    const val DEFAULT_LIMETINE_ARGB: Int = 0xFFB4E619.toInt()
    const val OBSIDIAN_ARGB: Int = 0xFF0B0D10.toInt()
    const val PAPER_LIGHT_ARGB: Int = 0xFFF6F7F4.toInt()
    const val WHITE_ARGB: Int = 0xFFFFFFFF.toInt()
    const val WCAG_AA_NORMAL_TEXT: Double = 4.5

    /** Luminance relative WCAG 2.1 dans `[0.0, 1.0]`. */
    fun relativeLuminance(argb: Int): Double {
        fun channel(c: Int): Double {
            val s = c / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
    }

    /** Ratio de contraste WCAG 2.1 dans `[1.0, 21.0]`. */
    fun contrastRatio(argbA: Int, argbB: Int): Double {
        val l1 = relativeLuminance(argbA)
        val l2 = relativeLuminance(argbB)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /**
     * Choisit automatiquement la couleur d'icône/texte la plus contrastée sur un fond [accentArgb] :
     * [OBSIDIAN_ARGB] pour les couleurs lumineuses (ex. Limetine), [WHITE_ARGB] pour les sombres.
     */
    fun bestOnAccentArgb(accentArgb: Int): Int {
        val onDark = contrastRatio(accentArgb, OBSIDIAN_ARGB)
        val onWhite = contrastRatio(accentArgb, WHITE_ARGB)
        return if (onDark >= onWhite) OBSIDIAN_ARGB else WHITE_ARGB
    }

    /**
     * Assombrit progressivement [accentArgb] si nécessaire afin d'atteindre un contraste
     * WCAG AA (`>= 4.5:1`) sur fond clair Papier (`#F6F7F4`).
     */
    fun accentTextOnLightArgb(accentArgb: Int, backgroundArgb: Int = PAPER_LIGHT_ARGB): Int {
        val opaque = accentArgb or (0xFF shl 24)
        if (contrastRatio(opaque, backgroundArgb) >= WCAG_AA_NORMAL_TEXT) {
            return opaque
        }
        var r = ((opaque ushr 16) and 0xFF).toDouble()
        var g = ((opaque ushr 8) and 0xFF).toDouble()
        var b = (opaque and 0xFF).toDouble()
        for (step in 1..20) {
            r *= 0.86
            g *= 0.86
            b *= 0.86
            val candidate = (0xFF shl 24) or
                (r.roundToInt().coerceIn(0, 255) shl 16) or
                (g.roundToInt().coerceIn(0, 255) shl 8) or
                b.roundToInt().coerceIn(0, 255)
            if (contrastRatio(candidate, backgroundArgb) >= WCAG_AA_NORMAL_TEXT) {
                return candidate
            }
        }
        return OBSIDIAN_ARGB
    }

    /** Couleur de conteneur sombre subtile (~22 % d'accent mélangé à Obsidienne). */
    fun containerDarkArgb(accentArgb: Int, ratio: Float = 0.22f): Int {
        val t = ratio.coerceIn(0f, 1f)
        val r = (((OBSIDIAN_ARGB ushr 16) and 0xFF) * (1f - t) + ((accentArgb ushr 16) and 0xFF) * t).roundToInt()
        val g = (((OBSIDIAN_ARGB ushr 8) and 0xFF) * (1f - t) + ((accentArgb ushr 8) and 0xFF) * t).roundToInt()
        val b = ((OBSIDIAN_ARGB and 0xFF) * (1f - t) + (accentArgb and 0xFF) * t).roundToInt()
        return (0xFF shl 24) or
            (r.coerceIn(0, 255) shl 16) or
            (g.coerceIn(0, 255) shl 8) or
            b.coerceIn(0, 255)
    }

    /** Formate un ARGB en `#RRGGBB` majuscules. */
    fun hexOf(argb: Int): String = String.format("#%06X", argb and 0xFFFFFF)

    /** Parse un code hex `#RRGGBB` ou `RRGGBB` en ARGB opaque, ou `null` si invalide. */
    fun parseHex(raw: String): Int? {
        val clean = raw.trim().removePrefix("#")
        if (clean.length != 6) return null
        val rgb = clean.toIntOrNull(16) ?: return null
        return (0xFF shl 24) or (rgb and 0xFFFFFF)
    }
}
