package fr.antoinehory.ostinati.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.domain.model.ScoreTrackInfo
import fr.antoinehory.ostinati.domain.music.InstrumentCatalog
import fr.antoinehory.ostinati.domain.music.InstrumentFamily
import fr.antoinehory.ostinati.domain.music.InstrumentProfile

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
 * en gérant explicitement les percussions (`isPercussion`, `instrumentSoundId`, programmes GM
 * `8..15`, `47`, `108`, `112..119`, et lexique étendu) puis l'auto-détection [InstrumentCatalog].
 */
@DrawableRes
fun ScoreTrackInfo.resolveIconRes(): Int {
    val soundId = instrumentSoundId?.lowercase().orEmpty()
    val lowerName = name.lowercase()
    val isGmPercProgram = midiProgram in 8..15 ||
        midiProgram == 47 ||
        midiProgram == 108 ||
        midiProgram in 112..119
    if (isPercussion ||
        isGmPercProgram ||
        soundId.startsWith("drum.") ||
        soundId.startsWith("pitched-percussion.") ||
        soundId.startsWith("metal.") ||
        soundId.startsWith("wood.") ||
        isPercussionName(lowerName)
    ) {
        return R.drawable.ic_inst_percussion
    }
    if (lowerName.contains("banjo") ||
        lowerName.contains("ukulele") ||
        lowerName.contains("mandolin") ||
        lowerName.contains("guit")
    ) {
        return R.drawable.ic_inst_guitar
    }
    return InstrumentCatalog.autoDetectSourceInstrument(
        partName = name,
        clefSign = clefSign,
        clefLine = clefLine,
        midiProgram = midiProgram
    ).iconRes()
}

private fun isPercussionName(lowerName: String): Boolean = PERCUSSION_KEYWORDS.any { lowerName.contains(it) }

private val PERCUSSION_KEYWORDS = listOf(
    "drum", "perc", "batterie", "caisse", "snare", "timb", "timpani", "timbale",
    "cymbal", "cymbale", "tambour", "roto", "rototom", "tom-tom", "floor tom", "rack tom",
    "toms", "bongo", "conga", "djembe", "djembé", "cajon", "cajón", "darbuka", "tabla",
    "bodhran", "surdo", "agogo", "agogô", "marimba", "xylo", "vibra", "glock", "celesta",
    "célesta", "kalimba", "balafon", "steel drum", "gong", "tam-tam", "chime", "carillon",
    "bell", "cloche", "triangle", "shaker", "maraca", "cabasa", "guiro", "clave",
    "woodblock", "cowbell", "claves", "castagnet", "vibraslap", "grosse caisse", "bass drum"
)

/**
 * Résout l'icône d'un programme General MIDI (`0..127`) choisi manuellement dans le Mixer.
 */
@DrawableRes
fun resolveIconResForGmProgram(midiProgram: Int): Int = when (midiProgram) {
    in 0..7 -> R.drawable.ic_inst_piano
    in 8..15 -> R.drawable.ic_inst_percussion
    in 16..23 -> R.drawable.ic_inst_accordion
    in 24..31 -> R.drawable.ic_inst_guitar
    in 32..39 -> R.drawable.ic_inst_cello
    40 -> R.drawable.ic_inst_violin
    41 -> R.drawable.ic_inst_viola
    42, 43 -> R.drawable.ic_inst_cello
    in 44..46 -> R.drawable.ic_inst_violin
    47 -> R.drawable.ic_inst_percussion
    in 48..51 -> R.drawable.ic_inst_violin
    in 52..55 -> R.drawable.ic_inst_voice_soprano
    56, 59 -> R.drawable.ic_inst_trumpet
    57 -> R.drawable.ic_inst_trombone
    58 -> R.drawable.ic_inst_tuba
    60 -> R.drawable.ic_inst_horn
    in 61..63 -> R.drawable.ic_inst_saxhorn
    64 -> R.drawable.ic_inst_sax_soprano
    65, 66 -> R.drawable.ic_inst_sax_alto
    67 -> R.drawable.ic_inst_sax_baritone
    68, 69 -> R.drawable.ic_inst_oboe
    70 -> R.drawable.ic_inst_bassoon
    71 -> R.drawable.ic_inst_clarinet
    72, 73 -> R.drawable.ic_inst_flute
    in 74..79 -> R.drawable.ic_inst_recorder
    in 104..107 -> R.drawable.ic_inst_guitar
    108 -> R.drawable.ic_inst_percussion
    109 -> R.drawable.ic_inst_bagpipe
    110 -> R.drawable.ic_inst_violin
    111 -> R.drawable.ic_inst_oboe
    in 112..119 -> R.drawable.ic_inst_percussion
    else -> R.drawable.ic_inst_piano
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
