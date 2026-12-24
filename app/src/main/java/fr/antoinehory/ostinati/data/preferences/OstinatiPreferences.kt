package fr.antoinehory.ostinati.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import fr.antoinehory.ostinati.data.nearby.NearbyRole
import fr.antoinehory.ostinati.data.nearby.NearbyRoomMode
import fr.antoinehory.ostinati.data.storage.SoundFontStorage
import fr.antoinehory.ostinati.domain.mixer.MixerGainCalculator
import fr.antoinehory.ostinati.domain.model.SheetThemeMode
import fr.antoinehory.ostinati.domain.model.StaffLabelsMode
import fr.antoinehory.ostinati.domain.music.EnharmonicPreference
import fr.antoinehory.ostinati.domain.theme.AccentContrast
import fr.antoinehory.ostinati.ui.reader.PedalAction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.UUID

private val Context.ostinatiDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ostinati_preferences"
)

/** Thème global de l'application (indépendant du thème Papier/Nuit de la partition). */
enum class AppThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

/** Préférences Nearby & profil musicien persistées localement dans DataStore. */
data class NearbyPreferences(
    val peerId: String = "",
    val displayName: String = "Musicien",
    val instrumentLabel: String = "Instrument",
    val roomName: String = "Ostinati Pupitre",
    val roomMode: NearbyRoomMode = NearbyRoomMode.PRIVATE_PIN,
    val role: NearbyRole = NearbyRole.LEADER_READ_ONLY
)

/** Préférences globales complètes d'Ostinati (Lot 6). */
data class AppSettings(
    val appThemeMode: AppThemeMode = AppThemeMode.DARK,
    val defaultSheetTheme: SheetThemeMode = SheetThemeMode.PAPER,
    val defaultZoomScale: Float = 1.0f,
    val autoScrollAnticipated: Boolean = true,
    val keepScreenOn: Boolean = true,
    val ecoModeEnabled: Boolean = true,
    val defaultTouchLock: Boolean = false,
    val activeSoundFontId: String = SoundFontStorage.BUILT_IN_ID,
    val defaultFocusDuckDb: Float = MixerGainCalculator.DEFAULT_FOCUS_DUCK_DB,
    val defaultCountInBars: Int = 0,
    val defaultMetronomeVolume: Float = 0.0f,
    val defaultEnharmonic: EnharmonicPreference = EnharmonicPreference.AUTO,
    val pedalNextAction: PedalAction = PedalAction.NEXT_PAGE_OR_SCORE,
    val pedalPrevAction: PedalAction = PedalAction.PREVIOUS_PAGE_OR_SCORE,
    val pedalCenterAction: PedalAction = PedalAction.TOGGLE_PLAY_PAUSE,
    val lastBackupEpochMs: Long = 0L,
    val languageTag: String = "",
    val displayName: String = "",
    val instrumentLabel: String = "Instrument",
    // Lot 8.3 / 8.6 / 8.7
    val audioSyncOffsetMs: Int = 0,
    val bluetoothMediaControlsEnabled: Boolean = true,
    val metronomeAccentSoundKey: Int = -1,
    val metronomeBeatSoundKey: Int = -1,
    val standaloneMetronomeBpm: Int = 120,
    val standaloneMetronomeVolume: Float = 0.80f,
    // Lot 9.4 & 9.5
    val defaultStaffLabelsMode: StaffLabelsMode = StaffLabelsMode.ALL_SYSTEMS,
    val accentColorArgb: Int = AccentContrast.DEFAULT_LIMETINE_ARGB,
    // Lot 10.3 : expression MIDI (notes piquées / articulations) active par défaut
    val midiArticulationsEnabled: Boolean = true
)

/**
 * Socle DataStore Preferences central d'Ostinati (Nearby + SettingsScreen Lot 6).
 */
class OstinatiPreferences(context: Context) {

    private val dataStore = context.applicationContext.ostinatiDataStore

    val nearbyPreferencesFlow: Flow<NearbyPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            val roomModeRaw = prefs[Keys.NEARBY_ROOM_MODE]
            val roleRaw = prefs[Keys.NEARBY_ROLE]
            NearbyPreferences(
                peerId = prefs[Keys.NEARBY_PEER_ID].orEmpty(),
                displayName = prefs[Keys.NEARBY_DISPLAY_NAME].orEmpty().ifBlank { "Musicien" },
                instrumentLabel = prefs[Keys.NEARBY_INSTRUMENT].orEmpty().ifBlank { "Instrument" },
                roomName = prefs[Keys.NEARBY_ROOM_NAME].orEmpty().ifBlank { "Ostinati Pupitre" },
                roomMode = runCatching {
                    if (roomModeRaw != null) NearbyRoomMode.valueOf(roomModeRaw) else NearbyRoomMode.PRIVATE_PIN
                }.getOrDefault(NearbyRoomMode.PRIVATE_PIN),
                role = runCatching {
                    if (roleRaw != null) NearbyRole.valueOf(roleRaw) else NearbyRole.LEADER_READ_ONLY
                }.getOrDefault(NearbyRole.LEADER_READ_ONLY)
            )
        }

    val appSettingsFlow: Flow<AppSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            AppSettings(
                appThemeMode = enumOrDefault(prefs[Keys.APP_THEME_MODE], AppThemeMode.DARK),
                defaultSheetTheme = enumOrDefault(prefs[Keys.DEFAULT_SHEET_THEME], SheetThemeMode.PAPER),
                defaultZoomScale = (prefs[Keys.DEFAULT_ZOOM_SCALE] ?: 1.0f).coerceIn(0.6f, 1.8f),
                autoScrollAnticipated = prefs[Keys.AUTO_SCROLL_ANTICIPATED] ?: true,
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
                ecoModeEnabled = prefs[Keys.ECO_MODE_ENABLED] ?: true,
                defaultTouchLock = prefs[Keys.DEFAULT_TOUCH_LOCK] ?: false,
                activeSoundFontId = prefs[Keys.ACTIVE_SOUNDFONT_ID].orEmpty()
                    .ifBlank { SoundFontStorage.BUILT_IN_ID },
                defaultFocusDuckDb = (prefs[Keys.DEFAULT_FOCUS_DUCK_DB]
                    ?: MixerGainCalculator.DEFAULT_FOCUS_DUCK_DB).coerceIn(-24f, -6f),
                defaultCountInBars = (prefs[Keys.DEFAULT_COUNT_IN_BARS] ?: 0).coerceIn(0, 2),
                defaultMetronomeVolume = (prefs[Keys.DEFAULT_METRONOME_VOLUME] ?: 0.0f).coerceIn(0f, 1f),
                defaultEnharmonic = enumOrDefault(prefs[Keys.DEFAULT_ENHARMONIC], EnharmonicPreference.AUTO),
                pedalNextAction = enumOrDefault(prefs[Keys.PEDAL_NEXT_ACTION], PedalAction.NEXT_PAGE_OR_SCORE),
                pedalPrevAction = enumOrDefault(prefs[Keys.PEDAL_PREV_ACTION], PedalAction.PREVIOUS_PAGE_OR_SCORE),
                pedalCenterAction = enumOrDefault(prefs[Keys.PEDAL_CENTER_ACTION], PedalAction.TOGGLE_PLAY_PAUSE),
                lastBackupEpochMs = prefs[Keys.LAST_BACKUP_EPOCH_MS] ?: 0L,
                languageTag = prefs[Keys.LANGUAGE_TAG].orEmpty(),
                displayName = prefs[Keys.NEARBY_DISPLAY_NAME].orEmpty(),
                instrumentLabel = prefs[Keys.NEARBY_INSTRUMENT].orEmpty(),
                audioSyncOffsetMs = (prefs[Keys.AUDIO_SYNC_OFFSET_MS] ?: 0).coerceIn(-250, 250),
                bluetoothMediaControlsEnabled = prefs[Keys.BLUETOOTH_MEDIA_CONTROLS_ENABLED] ?: true,
                metronomeAccentSoundKey = prefs[Keys.METRONOME_ACCENT_SOUND_KEY] ?: -1,
                metronomeBeatSoundKey = prefs[Keys.METRONOME_BEAT_SOUND_KEY] ?: -1,
                standaloneMetronomeBpm = (prefs[Keys.STANDALONE_METRONOME_BPM] ?: 120).coerceIn(30, 260),
                standaloneMetronomeVolume = (prefs[Keys.STANDALONE_METRONOME_VOLUME] ?: 0.80f).coerceIn(0f, 1f),
                defaultStaffLabelsMode = enumOrDefault(
                    prefs[Keys.DEFAULT_STAFF_LABELS_MODE],
                    StaffLabelsMode.ALL_SYSTEMS
                ),
                accentColorArgb = (prefs[Keys.ACCENT_COLOR_ARGB] ?: AccentContrast.DEFAULT_LIMETINE_ARGB)
                    or (0xFF shl 24),
                midiArticulationsEnabled = prefs[Keys.MIDI_ARTICULATIONS_ENABLED] ?: true
            )
        }

    suspend fun getOrCreatePeerId(): String {
        val existing = nearbyPreferencesFlow.first().peerId
        if (existing.isNotBlank()) return existing
        val generated = UUID.randomUUID().toString()
        dataStore.edit { it[Keys.NEARBY_PEER_ID] = generated }
        return generated
    }

    suspend fun updateNearbyProfile(displayName: String, instrumentLabel: String) {
        dataStore.edit { prefs ->
            prefs[Keys.NEARBY_DISPLAY_NAME] = displayName.trim()
            prefs[Keys.NEARBY_INSTRUMENT] = instrumentLabel.trim()
        }
    }

    suspend fun updateNearbyRoomName(roomName: String) {
        dataStore.edit { prefs ->
            prefs[Keys.NEARBY_ROOM_NAME] = roomName.trim()
        }
    }

    suspend fun updateNearbyRoomMode(roomMode: NearbyRoomMode) {
        dataStore.edit { prefs ->
            prefs[Keys.NEARBY_ROOM_MODE] = roomMode.name
        }
    }

    suspend fun updateNearbyRole(role: NearbyRole) {
        dataStore.edit { prefs ->
            prefs[Keys.NEARBY_ROLE] = role.name
        }
    }

    suspend fun updateAppThemeMode(mode: AppThemeMode) {
        dataStore.edit { it[Keys.APP_THEME_MODE] = mode.name }
    }

    suspend fun updateDefaultSheetTheme(mode: SheetThemeMode) {
        dataStore.edit { it[Keys.DEFAULT_SHEET_THEME] = mode.name }
    }

    suspend fun updateDefaultZoomScale(zoom: Float) {
        dataStore.edit { it[Keys.DEFAULT_ZOOM_SCALE] = zoom.coerceIn(0.6f, 1.8f) }
    }

    suspend fun updateAutoScrollAnticipated(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_SCROLL_ANTICIPATED] = enabled }
    }

    suspend fun updateKeepScreenOn(enabled: Boolean) {
        dataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun updateEcoModeEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.ECO_MODE_ENABLED] = enabled }
    }

    suspend fun updateDefaultTouchLock(enabled: Boolean) {
        dataStore.edit { it[Keys.DEFAULT_TOUCH_LOCK] = enabled }
    }

    suspend fun updateActiveSoundFontId(id: String) {
        dataStore.edit { it[Keys.ACTIVE_SOUNDFONT_ID] = id }
    }

    suspend fun updateDefaultFocusDuckDb(db: Float) {
        dataStore.edit { it[Keys.DEFAULT_FOCUS_DUCK_DB] = db.coerceIn(-24f, -6f) }
    }

    suspend fun updateDefaultCountInBars(bars: Int) {
        dataStore.edit { it[Keys.DEFAULT_COUNT_IN_BARS] = bars.coerceIn(0, 2) }
    }

    suspend fun updateDefaultMetronomeVolume(volume: Float) {
        dataStore.edit { it[Keys.DEFAULT_METRONOME_VOLUME] = volume.coerceIn(0f, 1f) }
    }

    suspend fun updateDefaultEnharmonic(pref: EnharmonicPreference) {
        dataStore.edit { it[Keys.DEFAULT_ENHARMONIC] = pref.name }
    }

    suspend fun updatePedalNextAction(action: PedalAction) {
        dataStore.edit { it[Keys.PEDAL_NEXT_ACTION] = action.name }
    }

    suspend fun updatePedalPrevAction(action: PedalAction) {
        dataStore.edit { it[Keys.PEDAL_PREV_ACTION] = action.name }
    }

    suspend fun updatePedalCenterAction(action: PedalAction) {
        dataStore.edit { it[Keys.PEDAL_CENTER_ACTION] = action.name }
    }

    suspend fun recordBackupNow() {
        dataStore.edit { it[Keys.LAST_BACKUP_EPOCH_MS] = System.currentTimeMillis() }
    }

    suspend fun updateLanguageTag(tag: String) {
        dataStore.edit { it[Keys.LANGUAGE_TAG] = tag }
    }

    suspend fun updateAudioSyncOffsetMs(offsetMs: Int) {
        dataStore.edit { it[Keys.AUDIO_SYNC_OFFSET_MS] = offsetMs.coerceIn(-250, 250) }
    }

    suspend fun updateBluetoothMediaControlsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.BLUETOOTH_MEDIA_CONTROLS_ENABLED] = enabled }
    }

    suspend fun updateMetronomeSounds(accentKey: Int, beatKey: Int) {
        dataStore.edit {
            it[Keys.METRONOME_ACCENT_SOUND_KEY] = accentKey
            it[Keys.METRONOME_BEAT_SOUND_KEY] = beatKey
        }
    }

    suspend fun updateStandaloneMetronomeBpm(bpm: Int) {
        dataStore.edit { it[Keys.STANDALONE_METRONOME_BPM] = bpm.coerceIn(30, 260) }
    }

    suspend fun updateStandaloneMetronomeVolume(volume: Float) {
        dataStore.edit { it[Keys.STANDALONE_METRONOME_VOLUME] = volume.coerceIn(0f, 1f) }
    }

    suspend fun updateDefaultStaffLabelsMode(mode: StaffLabelsMode) {
        dataStore.edit { it[Keys.DEFAULT_STAFF_LABELS_MODE] = mode.name }
    }

    suspend fun updateAccentColorArgb(argb: Int) {
        dataStore.edit { it[Keys.ACCENT_COLOR_ARGB] = argb or (0xFF shl 24) }
    }

    suspend fun updateMidiArticulationsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.MIDI_ARTICULATIONS_ENABLED] = enabled }
    }

    /**
     * Réinitialise uniquement les réglages DataStore (préserve `NEARBY_PEER_ID` et ne touche jamais Room).
     */
    suspend fun resetSettingsOnly() {
        dataStore.edit { prefs ->
            val peerId = prefs[Keys.NEARBY_PEER_ID]
            prefs.clear()
            if (!peerId.isNullOrBlank()) {
                prefs[Keys.NEARBY_PEER_ID] = peerId
            }
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }

    private object Keys {
        val NEARBY_PEER_ID = stringPreferencesKey("nearby_peer_id")
        val NEARBY_DISPLAY_NAME = stringPreferencesKey("nearby_display_name")
        val NEARBY_INSTRUMENT = stringPreferencesKey("nearby_instrument")
        val NEARBY_ROOM_NAME = stringPreferencesKey("nearby_room_name")
        val NEARBY_ROOM_MODE = stringPreferencesKey("nearby_room_mode")
        val NEARBY_ROLE = stringPreferencesKey("nearby_role")

        val APP_THEME_MODE = stringPreferencesKey("app_theme_mode")
        val DEFAULT_SHEET_THEME = stringPreferencesKey("default_sheet_theme")
        val DEFAULT_ZOOM_SCALE = floatPreferencesKey("default_zoom_scale")
        val AUTO_SCROLL_ANTICIPATED = booleanPreferencesKey("auto_scroll_anticipated")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val ECO_MODE_ENABLED = booleanPreferencesKey("eco_mode_enabled")
        val DEFAULT_TOUCH_LOCK = booleanPreferencesKey("default_touch_lock")
        val ACTIVE_SOUNDFONT_ID = stringPreferencesKey("active_soundfont_id")
        val DEFAULT_FOCUS_DUCK_DB = floatPreferencesKey("default_focus_duck_db")
        val DEFAULT_COUNT_IN_BARS = intPreferencesKey("default_count_in_bars")
        val DEFAULT_METRONOME_VOLUME = floatPreferencesKey("default_metronome_volume")
        val DEFAULT_ENHARMONIC = stringPreferencesKey("default_enharmonic")
        val PEDAL_NEXT_ACTION = stringPreferencesKey("pedal_next_action")
        val PEDAL_PREV_ACTION = stringPreferencesKey("pedal_prev_action")
        val PEDAL_CENTER_ACTION = stringPreferencesKey("pedal_center_action")
        val LAST_BACKUP_EPOCH_MS = longPreferencesKey("last_backup_epoch_ms")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val AUDIO_SYNC_OFFSET_MS = intPreferencesKey("audio_sync_offset_ms")
        val BLUETOOTH_MEDIA_CONTROLS_ENABLED = booleanPreferencesKey("bluetooth_media_controls_enabled")
        val METRONOME_ACCENT_SOUND_KEY = intPreferencesKey("metronome_accent_sound_key")
        val METRONOME_BEAT_SOUND_KEY = intPreferencesKey("metronome_beat_sound_key")
        val STANDALONE_METRONOME_BPM = intPreferencesKey("standalone_metronome_bpm")
        val STANDALONE_METRONOME_VOLUME = floatPreferencesKey("standalone_metronome_volume")
        val DEFAULT_STAFF_LABELS_MODE = stringPreferencesKey("default_staff_labels_mode")
        val ACCENT_COLOR_ARGB = intPreferencesKey("accent_color_argb")
        val MIDI_ARTICULATIONS_ENABLED = booleanPreferencesKey("midi_articulations_enabled")
    }
}
