package fr.antoinehory.ostina.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import fr.antoinehory.ostina.R
import fr.antoinehory.ostina.domain.music.InstrumentFamily

/**
 * Associe chaque famille organologique à son icône vectorielle XML monochrome 24×24 dp.
 */
@DrawableRes
fun InstrumentFamily.iconRes(): Int = when (this) {
    InstrumentFamily.BRASS -> R.drawable.ic_instrument_brass
    InstrumentFamily.WOODWIND -> R.drawable.ic_instrument_woodwind
    InstrumentFamily.STRINGS -> R.drawable.ic_instrument_strings
    InstrumentFamily.KEYBOARD_FRETTED -> R.drawable.ic_instrument_keyboard_fretted
    InstrumentFamily.VOICE -> R.drawable.ic_instrument_voice
}

/**
 * Associe chaque famille organologique à son libellé localisé.
 */
@StringRes
fun InstrumentFamily.labelRes(): Int = when (this) {
    InstrumentFamily.BRASS -> R.string.instrument_family_brass
    InstrumentFamily.WOODWIND -> R.string.instrument_family_woodwind
    InstrumentFamily.STRINGS -> R.string.instrument_family_strings
    InstrumentFamily.KEYBOARD_FRETTED -> R.string.instrument_family_keyboard_fretted
    InstrumentFamily.VOICE -> R.string.instrument_family_voice
}
