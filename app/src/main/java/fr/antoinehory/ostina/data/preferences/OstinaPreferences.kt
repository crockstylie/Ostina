package fr.antoinehory.ostina.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import fr.antoinehory.ostina.data.nearby.NearbyRole
import fr.antoinehory.ostina.data.nearby.NearbyRoomMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.UUID

private val Context.ostinaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ostina_preferences"
)

/** Préférences Nearby & profil musicien persistées localement dans DataStore. */
data class NearbyPreferences(
    val peerId: String = "",
    val displayName: String = "Musicien",
    val instrumentLabel: String = "Instrument",
    val roomName: String = "Ostina Pupitre",
    val roomMode: NearbyRoomMode = NearbyRoomMode.PRIVATE_PIN,
    val role: NearbyRole = NearbyRole.LEADER_READ_ONLY
)

/**
 * Socle DataStore Preferences central d'Ostina (réutilisable par `SettingsScreen` au Lot 6).
 */
class OstinaPreferences(context: Context) {

    private val dataStore = context.applicationContext.ostinaDataStore

    val nearbyPreferencesFlow: Flow<NearbyPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val roomModeRaw = prefs[Keys.NEARBY_ROOM_MODE]
            val roleRaw = prefs[Keys.NEARBY_ROLE]
            NearbyPreferences(
                peerId = prefs[Keys.NEARBY_PEER_ID].orEmpty(),
                displayName = prefs[Keys.NEARBY_DISPLAY_NAME].orEmpty().ifBlank { "Musicien" },
                instrumentLabel = prefs[Keys.NEARBY_INSTRUMENT].orEmpty().ifBlank { "Instrument" },
                roomName = prefs[Keys.NEARBY_ROOM_NAME].orEmpty().ifBlank { "Ostina Pupitre" },
                roomMode = runCatching {
                    if (roomModeRaw != null) NearbyRoomMode.valueOf(roomModeRaw) else NearbyRoomMode.PRIVATE_PIN
                }.getOrDefault(NearbyRoomMode.PRIVATE_PIN),
                role = runCatching {
                    if (roleRaw != null) NearbyRole.valueOf(roleRaw) else NearbyRole.LEADER_READ_ONLY
                }.getOrDefault(NearbyRole.LEADER_READ_ONLY)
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
            prefs[Keys.NEARBY_DISPLAY_NAME] = displayName.trim().ifEmpty { "Musicien" }
            prefs[Keys.NEARBY_INSTRUMENT] = instrumentLabel.trim()
        }
    }

    suspend fun updateNearbyRoomName(roomName: String) {
        dataStore.edit { prefs ->
            prefs[Keys.NEARBY_ROOM_NAME] = roomName.trim().ifEmpty { "Ostina Pupitre" }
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

    private object Keys {
        val NEARBY_PEER_ID = stringPreferencesKey("nearby_peer_id")
        val NEARBY_DISPLAY_NAME = stringPreferencesKey("nearby_display_name")
        val NEARBY_INSTRUMENT = stringPreferencesKey("nearby_instrument")
        val NEARBY_ROOM_NAME = stringPreferencesKey("nearby_room_name")
        val NEARBY_ROOM_MODE = stringPreferencesKey("nearby_room_mode")
        val NEARBY_ROLE = stringPreferencesKey("nearby_role")
    }
}
