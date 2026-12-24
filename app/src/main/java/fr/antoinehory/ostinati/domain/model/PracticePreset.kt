package fr.antoinehory.ostinati.domain.model

import fr.antoinehory.ostinati.domain.mixer.MixerGainCalculator
import fr.antoinehory.ostinati.domain.mixer.TrackMixerState
import fr.antoinehory.ostinati.domain.music.EnharmonicPreference
import fr.antoinehory.ostinati.domain.playback.NamedLoop

/**
 * Preset de travail mémorisé automatiquement par partition dans Room (Lot 4 + Affinements Pré-Lot 4).
 * Contient le mixage, le mode Focus, la visibilité sélective des pistes, le zoom manuel,
 * la synchronisation auto Focus -> voix seule, le tempo, le métronome, les boucles nommées
 * et la transposition.
 */
data class PracticePreset(
    val trackMixerStates: List<TrackMixerState> = emptyList(),
    val focusModeType: String = "NONE", // "NONE", "FOCUS", "SOLO"
    val focusTrackIndex: Int? = null,
    /** Liste multi-pistes Focus/Solo (Lot 10.5). Rétro-compatible avec [focusTrackIndex]. */
    val focusTrackIndices: List<Int> = focusTrackIndex?.let(::listOf).orEmpty(),
    val focusDuckDb: Float = MixerGainCalculator.DEFAULT_FOCUS_DUCK_DB,
    val autoHideOtherTracksOnFocus: Boolean = false,
    val hiddenTrackIndices: Set<Int> = emptySet(),
    val zoomScale: Float = 1.0f,
    val tempoRatio: Float = 1.0f,
    val metronomeVolume: Float = 0.0f,
    val countInBars: Int = 0,
    val activeLoopStart: Int? = null,
    val activeLoopEnd: Int? = null,
    val namedLoops: List<NamedLoop> = emptyList(),
    val sheetTheme: SheetThemeMode = SheetThemeMode.PAPER,
    val lastMeasureIndex: Int = 0,
    val transposePartId: String? = null,
    val transposeTargetInstrumentId: String? = null,
    val transposeOctaveShift: Int = 0,
    val transposeGlobalSemitones: Int = 0,
    val transposeEnharmonic: EnharmonicPreference = EnharmonicPreference.AUTO,
    val transposeActive: Boolean = false,
    /** Surcharge par partition du mode d'affichage des noms d'instruments (`null` = réglage global). */
    val staffLabelsMode: StaffLabelsMode? = null
) {
    /** Indique si la partition dispose de réglages non-triviaux à afficher en pastilles. */
    val hasFocus: Boolean get() = focusModeType == "FOCUS" || focusModeType == "SOLO"
    val hasLoop: Boolean get() = activeLoopStart != null && activeLoopEnd != null
    val hasTransposition: Boolean get() = transposeActive
    val hasTempoOverride: Boolean get() = kotlin.math.abs(tempoRatio - 1.0f) >= 0.01f
}

/** Sérialiseur/désérialiseur JSON pur Kotlin pour [PracticePreset]. */
object PracticePresetCodec {

    fun encode(preset: PracticePreset): String {
        val map = linkedMapOf<String, Any?>(
            "version" to 2,
            "focusModeType" to preset.focusModeType,
            "focusTrackIndex" to (preset.focusTrackIndices.firstOrNull() ?: preset.focusTrackIndex),
            "focusTrackIndices" to preset.focusTrackIndices.distinct().sorted(),
            "focusDuckDb" to preset.focusDuckDb,
            "autoHideOtherTracksOnFocus" to preset.autoHideOtherTracksOnFocus,
            "hiddenTrackIndices" to preset.hiddenTrackIndices.sorted(),
            "zoomScale" to preset.zoomScale,
            "tempoRatio" to preset.tempoRatio,
            "metronomeVolume" to preset.metronomeVolume,
            "countInBars" to preset.countInBars,
            "activeLoopStart" to preset.activeLoopStart,
            "activeLoopEnd" to preset.activeLoopEnd,
            "sheetTheme" to preset.sheetTheme.name,
            "lastMeasureIndex" to preset.lastMeasureIndex,
            "transposePartId" to preset.transposePartId,
            "transposeTargetInstrumentId" to preset.transposeTargetInstrumentId,
            "transposeOctaveShift" to preset.transposeOctaveShift,
            "transposeGlobalSemitones" to preset.transposeGlobalSemitones,
            "transposeEnharmonic" to preset.transposeEnharmonic.name,
            "transposeActive" to preset.transposeActive,
            "staffLabelsMode" to preset.staffLabelsMode?.name,
            "tracks" to preset.trackMixerStates.map { t ->
                linkedMapOf<String, Any?>(
                    "i" to t.trackIndex,
                    "s" to t.slider01,
                    "m" to t.muted,
                    "p" to t.pan,
                    "o" to t.midiProgramOverride
                )
            },
            "namedLoops" to preset.namedLoops.map { l ->
                linkedMapOf<String, Any?>(
                    "id" to l.id,
                    "name" to l.name,
                    "start" to l.range.startMeasureIndex,
                    "end" to l.range.endMeasureIndex
                )
            }
        )
        return MiniJson.stringify(map)
    }

    @Suppress("UNCHECKED_CAST")
    fun decode(json: String?): PracticePreset {
        if (json.isNullOrBlank()) return PracticePreset()
        return runCatching {
            val map = MiniJson.parseObject(json)
            val tracksRaw = map["tracks"] as? List<Map<String, Any?>> ?: emptyList()
            val tracks = tracksRaw.mapNotNull { t ->
                val idx = (t["i"] as? Number)?.toInt() ?: return@mapNotNull null
                TrackMixerState(
                    trackIndex = idx,
                    slider01 = ((t["s"] as? Number)?.toFloat() ?: 1.0f).coerceIn(0f, 1f),
                    muted = (t["m"] as? Boolean) ?: false,
                    pan = ((t["p"] as? Number)?.toFloat() ?: 0.0f).coerceIn(-1f, 1f),
                    midiProgramOverride = (t["o"] as? Number)?.toInt()?.coerceIn(0, 127)
                )
            }
            val hiddenRaw = map["hiddenTrackIndices"] as? List<Any?> ?: emptyList()
            val hidden = hiddenRaw.mapNotNull { (it as? Number)?.toInt() }.toSet()

            val loopsRaw = map["namedLoops"] as? List<Map<String, Any?>> ?: emptyList()
            val loops = loopsRaw.mapNotNull { l ->
                val id = l["id"] as? String ?: return@mapNotNull null
                val name = l["name"] as? String ?: return@mapNotNull null
                val start = (l["start"] as? Number)?.toInt() ?: return@mapNotNull null
                val end = (l["end"] as? Number)?.toInt() ?: return@mapNotNull null
                if (start < 0 || end < start) return@mapNotNull null
                NamedLoop(id = id, name = name, range = LoopRange(start, end, name))
            }

            val sheetTheme = runCatching {
                SheetThemeMode.valueOf((map["sheetTheme"] as? String) ?: "PAPER")
            }.getOrDefault(SheetThemeMode.PAPER)

            val enharmonic = runCatching {
                EnharmonicPreference.valueOf((map["transposeEnharmonic"] as? String) ?: "AUTO")
            }.getOrDefault(EnharmonicPreference.AUTO)

            val staffLabelsMode = (map["staffLabelsMode"] as? String)?.let { raw ->
                runCatching { StaffLabelsMode.valueOf(raw) }.getOrNull()
            }

            val legacyFocusIdx = (map["focusTrackIndex"] as? Number)?.toInt()
            val multiFocusRaw = map["focusTrackIndices"] as? List<Any?>
            val resolvedFocusIndices = multiFocusRaw
                ?.mapNotNull { (it as? Number)?.toInt() }
                ?.distinct()
                ?.sorted()
                ?: legacyFocusIdx?.let(::listOf).orEmpty()

            PracticePreset(
                trackMixerStates = tracks,
                focusModeType = (map["focusModeType"] as? String) ?: "NONE",
                focusTrackIndex = resolvedFocusIndices.firstOrNull() ?: legacyFocusIdx,
                focusTrackIndices = resolvedFocusIndices,
                focusDuckDb = ((map["focusDuckDb"] as? Number)?.toFloat()
                    ?: MixerGainCalculator.DEFAULT_FOCUS_DUCK_DB)
                    .coerceIn(MixerGainCalculator.MIN_FOCUS_DUCK_DB, MixerGainCalculator.MAX_FOCUS_DUCK_DB),
                autoHideOtherTracksOnFocus = (map["autoHideOtherTracksOnFocus"] as? Boolean) ?: false,
                hiddenTrackIndices = hidden,
                zoomScale = ((map["zoomScale"] as? Number)?.toFloat() ?: 1.0f).coerceIn(0.60f, 1.80f),
                tempoRatio = ((map["tempoRatio"] as? Number)?.toFloat() ?: 1.0f).coerceIn(0.25f, 2.0f),
                metronomeVolume = ((map["metronomeVolume"] as? Number)?.toFloat() ?: 0.0f).coerceIn(0f, 1f),
                countInBars = ((map["countInBars"] as? Number)?.toInt() ?: 0).coerceIn(0, 2),
                activeLoopStart = (map["activeLoopStart"] as? Number)?.toInt(),
                activeLoopEnd = (map["activeLoopEnd"] as? Number)?.toInt(),
                namedLoops = loops,
                sheetTheme = sheetTheme,
                lastMeasureIndex = ((map["lastMeasureIndex"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                transposePartId = map["transposePartId"] as? String,
                transposeTargetInstrumentId = map["transposeTargetInstrumentId"] as? String,
                transposeOctaveShift = ((map["transposeOctaveShift"] as? Number)?.toInt() ?: 0).coerceIn(-2, 2),
                transposeGlobalSemitones = ((map["transposeGlobalSemitones"] as? Number)?.toInt() ?: 0).coerceIn(-12, 12),
                transposeEnharmonic = enharmonic,
                transposeActive = (map["transposeActive"] as? Boolean) ?: false,
                staffLabelsMode = staffLabelsMode
            )
        }.getOrElse { PracticePreset() }
    }
}
