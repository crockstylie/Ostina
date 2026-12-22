package fr.antoinehory.ostina.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import fr.antoinehory.ostina.R
import fr.antoinehory.ostina.domain.model.ScoreTrackInfo
import fr.antoinehory.ostina.domain.music.InstrumentCatalog
import fr.antoinehory.ostina.domain.music.InstrumentFamily
import fr.antoinehory.ostina.domain.music.InstrumentProfile

/**
 * Associe chaque famille organologique à son icône vectorielle XML monochrome 24×24 dp (fallback).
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
 * Associe chaque profil organologique d'[InstrumentCatalog] à son icône individuelle `ic_inst_*.xml`
 * avec fallback automatique vers sa famille (Lot 7.3, ADR-019).
 */
@DrawableRes
fun InstrumentProfile.iconRes(): Int = when (id) {
    "concert_c" -> R.drawable.ic_inst_piano
    "tuba_c", "tuba_bb_treble" -> R.drawable.ic_inst_tuba
    "euphonium_bb_treble", "euphonium_c_bass" -> R.drawable.ic_inst_euphonium
    "trombone_c" -> R.drawable.ic_inst_trombone
    "trumpet_bb", "trumpet_c" -> R.drawable.ic_inst_trumpet
    "horn_f" -> R.drawable.ic_inst_horn
    "saxhorn_eb" -> R.drawable.ic_inst_saxhorn
    "clarinet_bb" -> R.drawable.ic_inst_clarinet
    "sax_soprano_bb" -> R.drawable.ic_inst_sax_soprano
    "sax_alto_eb", "sax_tenor_bb" -> R.drawable.ic_inst_sax_alto
    "sax_baritone_eb" -> R.drawable.ic_inst_sax_baritone
    "flute_c" -> R.drawable.ic_inst_flute
    "recorder_soprano", "recorder_sopranino", "recorder_alto" -> R.drawable.ic_inst_recorder
    "oboe" -> R.drawable.ic_inst_oboe
    "bassoon" -> R.drawable.ic_inst_bassoon
    "bagpipe" -> R.drawable.ic_inst_bagpipe
    "violin" -> R.drawable.ic_inst_violin
    "viola" -> R.drawable.ic_inst_viola
    "cello" -> R.drawable.ic_inst_cello
    "diatonic_accordion" -> R.drawable.ic_inst_accordion
    "guitar" -> R.drawable.ic_inst_guitar
    "voice_soprano" -> R.drawable.ic_inst_voice_soprano
    "voice_alto" -> R.drawable.ic_inst_voice_alto
    "voice_tenor" -> R.drawable.ic_inst_voice_tenor
    "voice_bass" -> R.drawable.ic_inst_voice_bass
    else -> family.iconRes()
}

/**
 * Résout l'icône individuelle correspondant à une piste de partition [ScoreTrackInfo],
 * en gérant explicitement les percussions puis l'auto-détection [InstrumentCatalog].
 */
@DrawableRes
fun ScoreTrackInfo.resolveIconRes(): Int {
    val lowerName = name.lowercase()
    if (isPercussion ||
        lowerName.contains("drum") ||
        lowerName.contains("perc") ||
        lowerName.contains("batterie") ||
        lowerName.contains("caisse") ||
        lowerName.contains("snare") ||
        lowerName.contains("timb") ||
        lowerName.contains("timpani") ||
        lowerName.contains("cymbal") ||
        lowerName.contains("tambour")
    ) {
        return R.drawable.ic_inst_percussion
    }
    return InstrumentCatalog.autoDetectSourceInstrument(
        partName = name,
        clefSign = clefSign,
        clefLine = clefLine,
        midiProgram = midiProgram
    ).iconRes()
}

/**
 * Résout l'icône d'un instrument saisi sous forme de texte libre (ex. profil musicien Nearby).
 */
@DrawableRes
fun String.resolveInstrumentIconRes(): Int {
    val lower = trim().lowercase()
    if (lower.isEmpty()) return InstrumentFamily.BRASS.iconRes()
    if (lower.contains("drum") || lower.contains("perc") || lower.contains("batterie") ||
        lower.contains("tambour") || lower.contains("caisse")
    ) {
        return R.drawable.ic_inst_percussion
    }
    return InstrumentCatalog.autoDetectSourceInstrument(partName = this).iconRes()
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
