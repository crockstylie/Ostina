package fr.antoinehory.ostinati.ui.nearby

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.antoinehory.ostinati.data.local.entity.TrustedPeerEntity
import fr.antoinehory.ostinati.data.nearby.ConnectedPeer
import fr.antoinehory.ostinati.data.nearby.GoogleNearbyTransport
import fr.antoinehory.ostinati.data.nearby.NearbyRole
import fr.antoinehory.ostinati.data.nearby.NearbyRoomMode
import fr.antoinehory.ostinati.data.nearby.NearbySessionController
import fr.antoinehory.ostinati.data.nearby.NearbySessionState
import fr.antoinehory.ostinati.data.nearby.NearbySyncState
import fr.antoinehory.ostinati.data.preferences.OstinatiPreferences
import fr.antoinehory.ostinati.data.repository.LibraryImportResult
import fr.antoinehory.ostinati.data.repository.LibraryRepository
import fr.antoinehory.ostinati.domain.model.LibraryScore
import fr.antoinehory.ostinati.domain.model.Setlist
import fr.antoinehory.ostinati.domain.storage.OstinatiPackageType
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

sealed interface NearbyUiEvent {
    data class ExportReady(val file: File, val title: String) : NearbyUiEvent
    data class Message(val text: String) : NearbyUiEvent
    data class SyncReceived(val syncState: NearbySyncState) : NearbyUiEvent
}

class NearbyLobbyViewModel : ViewModel() {

    private var repository: LibraryRepository? = null
    private var preferences: OstinatiPreferences? = null
    private var controller: NearbySessionController? = null

    private val _events = MutableSharedFlow<NearbyUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<NearbyUiEvent> = _events.asSharedFlow()

    private val _trustedPeers = MutableStateFlow<List<TrustedPeerEntity>>(emptyList())
    val trustedPeers: StateFlow<List<TrustedPeerEntity>> = _trustedPeers.asStateFlow()

    val sessionState: StateFlow<NearbySessionState>
        get() = requireController().state

    private var initialized = false

    fun attach(context: Context, libraryRepository: LibraryRepository) {
        if (initialized) return
        initialized = true
        repository = libraryRepository
        val prefs = OstinatiPreferences(context.applicationContext)
        preferences = prefs
        val transport = GoogleNearbyTransport(context.applicationContext)
        val sessionController = NearbySessionController(
            transport = transport,
            scope = viewModelScope,
            getLocalScoreHashes = { libraryRepository.getAllContentHashes() },
            buildDeltaPackageBytes = { missingHashes, type, title, groupTag ->
                libraryRepository.buildOstinatiBytesForHashes(missingHashes, type, title, groupTag)
            },
            onPackageReceived = { bytes ->
                when (val res = libraryRepository.importFile("nearby_transfer.ostinati", bytes)) {
                    is LibraryImportResult.PackageImported -> res.scores.size to res.skippedDuplicates
                    is LibraryImportResult.SingleScore -> 1 to 0
                    is LibraryImportResult.Duplicate -> 0 to 1
                    is LibraryImportResult.Failure -> 0 to 0
                }
            },
            isPeerTrusted = { peerId -> libraryRepository.isPeerTrusted(peerId) },
            onToggleTrustedPeer = { profile, trusted ->
                libraryRepository.setPeerTrusted(
                    peerId = profile.peerId,
                    displayName = profile.displayName,
                    instrumentLabel = profile.instrumentLabel,
                    trusted = trusted
                )
            },
            onSyncStateApplied = { syncState ->
                _events.tryEmit(NearbyUiEvent.SyncReceived(syncState))
            }
        )
        controller = sessionController

        // Hydrater les réglages persistés depuis DataStore
        viewModelScope.launch {
            val peerId = prefs.getOrCreatePeerId()
            val saved = prefs.nearbyPreferencesFlow.first()
            sessionController.applyPersistedSettings(
                peerId = peerId,
                displayName = saved.displayName,
                instrumentLabel = saved.instrumentLabel,
                roomName = saved.roomName,
                roomMode = saved.roomMode,
                role = saved.role
            )
        }

        // Observer le carnet local d'Amis de confiance même hors session
        viewModelScope.launch {
            libraryRepository.trustedPeersFlow.collect { peers ->
                _trustedPeers.value = peers
            }
        }
    }

    fun isReady(): Boolean = controller != null

    fun createRoom() {
        val c = controller ?: return
        viewModelScope.launch { c.createRoom() }
    }

    fun startDiscovery() {
        val c = controller ?: return
        viewModelScope.launch { c.startDiscovery() }
    }

    fun connectToHost(endpointId: String, pin: String) {
        val c = controller ?: return
        viewModelScope.launch { c.connectToHost(endpointId, pin) }
    }

    fun leaveRoom() {
        val c = controller ?: return
        viewModelScope.launch { c.leaveRoom() }
    }

    fun updateRoomName(roomName: String) {
        controller?.updateRoomName(roomName)
        val prefs = preferences ?: return
        viewModelScope.launch { prefs.updateNearbyRoomName(roomName) }
    }

    fun updateProfile(name: String, instrument: String) {
        controller?.updateLocalProfile(name, instrument)
        val prefs = preferences ?: return
        viewModelScope.launch { prefs.updateNearbyProfile(name, instrument) }
    }

    fun updateRoomMode(mode: NearbyRoomMode) {
        controller?.updateRoomMode(mode)
        val prefs = preferences ?: return
        viewModelScope.launch { prefs.updateNearbyRoomMode(mode) }
    }

    fun updateRole(role: NearbyRole) {
        controller?.updateRole(role)
        val prefs = preferences ?: return
        viewModelScope.launch { prefs.updateNearbyRole(role) }
    }

    fun regeneratePin() {
        controller?.regeneratePin()
    }

    fun toggleSyncEnabled(enabled: Boolean) {
        controller?.toggleSyncEnabled(enabled)
    }

    fun toggleLocalSyncPause() {
        controller?.toggleLocalSyncPause()
    }

    fun rejoinSync() {
        controller?.rejoinSync()
    }

    fun publishSyncState(syncState: NearbySyncState) {
        val c = controller ?: return
        viewModelScope.launch { c.publishSyncState(syncState) }
    }

    fun toggleTrustedPeer(peer: ConnectedPeer) {
        val c = controller ?: return
        viewModelScope.launch { c.toggleTrustedPeer(peer) }
    }

    fun removeTrustedPeer(peer: TrustedPeerEntity) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.setPeerTrusted(
                peerId = peer.peerId,
                displayName = peer.displayName,
                instrumentLabel = peer.instrumentLabel,
                trusted = false
            )
        }
    }

    fun shareScoreP2p(score: LibraryScore) {
        val c = controller ?: return
        viewModelScope.launch {
            c.sharePackageWithDeltaSync(
                type = OstinatiPackageType.SCORE,
                title = score.title,
                groupTag = score.groupTag,
                scoreHashes = listOfNotNull(score.contentHash.takeIf(String::isNotBlank))
            )
        }
    }

    fun shareSetlistP2p(setlist: Setlist) {
        val c = controller ?: return
        viewModelScope.launch {
            c.sharePackageWithDeltaSync(
                type = OstinatiPackageType.PLAYLIST,
                title = setlist.name,
                groupTag = setlist.groupTag,
                scoreHashes = setlist.items.mapNotNull { it.score.contentHash.takeIf(String::isNotBlank) }
            )
        }
    }

    fun shareGroupP2p(groupTag: String, scores: List<LibraryScore>) {
        val c = controller ?: return
        viewModelScope.launch {
            val hashes = scores
                .filter { it.groupTag.equals(groupTag, ignoreCase = true) }
                .mapNotNull { it.contentHash.takeIf(String::isNotBlank) }
            c.sharePackageWithDeltaSync(
                type = OstinatiPackageType.GROUP,
                title = groupTag,
                groupTag = groupTag,
                scoreHashes = hashes
            )
        }
    }

    fun shareFullBackupP2p(scores: List<LibraryScore>) {
        val c = controller ?: return
        viewModelScope.launch {
            val hashes = scores.mapNotNull { it.contentHash.takeIf(String::isNotBlank) }
            c.sharePackageWithDeltaSync(
                type = OstinatiPackageType.LIBRARY_BACKUP,
                title = "Ostinati Backup",
                groupTag = "",
                scoreHashes = hashes
            )
        }
    }

    fun shareScoresP2p(scores: List<LibraryScore>) {
        if (scores.isEmpty()) return
        val c = controller ?: return
        viewModelScope.launch {
            val hashes = scores.mapNotNull { it.contentHash.takeIf(String::isNotBlank) }
            val title = if (scores.size == 1) scores.first().title else "${scores.size} scores"
            c.sharePackageWithDeltaSync(
                type = if (scores.size == 1) OstinatiPackageType.SCORE else OstinatiPackageType.GROUP,
                title = title,
                groupTag = "",
                scoreHashes = hashes
            )
        }
    }

    fun exportScoresFile(scores: List<LibraryScore>) {
        if (scores.isEmpty()) return
        val repo = repository ?: return
        val title = if (scores.size == 1) scores.first().title else "ostinati_${scores.size}_scores"
        viewModelScope.launch {
            repo.exportScoresPackage(scores, title)
                .onSuccess { file -> _events.tryEmit(NearbyUiEvent.ExportReady(file, title)) }
                .onFailure { err -> _events.tryEmit(NearbyUiEvent.Message(err.message ?: "Export error")) }
        }
    }

    fun exportGroupFile(groupTag: String) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.exportGroupPackage(groupTag)
                .onSuccess { file -> _events.tryEmit(NearbyUiEvent.ExportReady(file, groupTag)) }
                .onFailure { err -> _events.tryEmit(NearbyUiEvent.Message(err.message ?: "Export error")) }
        }
    }

    fun exportFullBackupFile() {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.exportFullLibraryBackup(includeTrustedPeers = true)
                .onSuccess { file -> _events.tryEmit(NearbyUiEvent.ExportReady(file, "Ostinati Backup")) }
                .onFailure { err -> _events.tryEmit(NearbyUiEvent.Message(err.message ?: "Backup error")) }
        }
    }

    private fun requireController(): NearbySessionController {
        return controller ?: error("NearbyLobbyViewModel not attached yet")
    }

    override fun onCleared() {
        controller?.release()
        super.onCleared()
    }
}
