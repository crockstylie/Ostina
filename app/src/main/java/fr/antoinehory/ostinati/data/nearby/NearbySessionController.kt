package fr.antoinehory.ostinati.data.nearby

import fr.antoinehory.ostinati.domain.storage.OstinatiPackageType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class NearbySessionMode { IDLE, HOSTING, DISCOVERING, CONNECTED_CLIENT }

data class DiscoveredHost(
    val endpointId: String,
    val roomName: String,
    val isPinProtected: Boolean
)

data class ConnectedPeer(
    val endpointId: String,
    val profile: NearbyProfile,
    val isHost: Boolean = false,
    val isTrusted: Boolean = false
)

data class NearbyTransferProgress(
    val title: String,
    val transferredBytes: Long,
    val totalBytes: Long,
    val isOutgoing: Boolean
) {
    val fraction: Float
        get() = if (totalBytes <= 0L) 0f else (transferredBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
}

data class NearbySessionState(
    val mode: NearbySessionMode = NearbySessionMode.IDLE,
    val roomName: String = "Ostinati Pupitre",
    val roomMode: NearbyRoomMode = NearbyRoomMode.PRIVATE_PIN,
    val role: NearbyRole = NearbyRole.LEADER_READ_ONLY,
    val pin: String = "4821",
    val localProfile: NearbyProfile = NearbyProfile(
        peerId = UUID.randomUUID().toString(),
        displayName = "Musicien",
        instrumentLabel = "Instrument"
    ),
    val discoveredHosts: List<DiscoveredHost> = emptyList(),
    val connectedPeers: List<ConnectedPeer> = emptyList(),
    val syncEnabled: Boolean = true,
    val isLocalSyncPaused: Boolean = false,
    val activeLeaderName: String? = null,
    val lastSyncState: NearbySyncState? = null,
    val transferProgress: NearbyTransferProgress? = null,
    val reconnecting: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

/**
 * Contrôleur de session Nearby P2P (`P2P_STAR`) 100 % hors-ligne.
 * Pur Kotlin/coroutines : fonctionne aussi bien avec `GoogleNearbyTransport` sur appareil
 * qu'avec `InMemoryNearbyTransport` en tests unitaires JVM.
 */
class NearbySessionController(
    private val transport: NearbyTransport,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val getLocalScoreHashes: suspend () -> Set<String> = { emptySet() },
    private val buildDeltaPackageBytes: suspend (
        missingHashes: List<String>,
        type: OstinatiPackageType,
        title: String,
        groupTag: String
    ) -> ByteArray? = { _, _, _, _ -> null },
    private val onPackageReceived: suspend (bytes: ByteArray) -> Pair<Int, Int> = { 0 to 0 },
    private val isPeerTrusted: suspend (peerId: String) -> Boolean = { false },
    private val onToggleTrustedPeer: suspend (profile: NearbyProfile, trusted: Boolean) -> Unit = { _, _ -> },
    private val onSyncStateApplied: (NearbySyncState) -> Unit = {}
) {
    private val _state = MutableStateFlow(NearbySessionState())
    val state: StateFlow<NearbySessionState> = _state.asStateFlow()

    private val pendingOffers = ConcurrentHashMap<String, PendingOffer>()
    private val pendingJoinPinByEndpoint = ConcurrentHashMap<String, String>()
    private val endpointToPeer = ConcurrentHashMap<String, ConnectedPeer>()
    private var lastHostEndpointId: String? = null
    private var lastHostPin: String = ""
    private var reconnectAttempts: Int = 0
    private var eventsJob: Job? = null
    private var currentTransferTitle: String = ""

    private data class PendingOffer(
        val offerId: String,
        val type: OstinatiPackageType,
        val title: String,
        val groupTag: String,
        val scoreHashes: List<String>
    )

    init {
        eventsJob = scope.launch {
            transport.events.collect(::handleTransportEvent)
        }
    }

    fun applyPersistedSettings(
        peerId: String,
        displayName: String,
        instrumentLabel: String,
        roomName: String,
        roomMode: NearbyRoomMode,
        role: NearbyRole
    ) {
        _state.update { current ->
            current.copy(
                roomName = roomName.trim().ifEmpty { current.roomName },
                roomMode = roomMode,
                role = role,
                localProfile = current.localProfile.copy(
                    peerId = peerId.ifBlank { current.localProfile.peerId },
                    displayName = displayName.trim().ifEmpty { "Musicien" },
                    instrumentLabel = instrumentLabel.trim()
                )
            )
        }
    }

    fun updateRoomName(roomName: String) {
        val cleanName = roomName.trim().ifEmpty { "Ostinati Pupitre" }
        _state.update { it.copy(roomName = cleanName) }
    }

    fun updateLocalProfile(displayName: String, instrumentLabel: String) {
        val cleanName = displayName.trim().ifEmpty { "Musicien" }
        val cleanInst = instrumentLabel.trim()
        _state.update {
            it.copy(
                localProfile = it.localProfile.copy(
                    displayName = cleanName,
                    instrumentLabel = cleanInst
                )
            )
        }
    }

    fun updateRoomMode(roomMode: NearbyRoomMode) {
        _state.update { it.copy(roomMode = roomMode) }
        if (_state.value.mode == NearbySessionMode.HOSTING) {
            scope.launch {
                val update = NearbyPacket.RoomSettingsUpdate(roomMode, _state.value.role)
                transport.sendBytes(endpointToPeer.keys.toList(), NearbyProtocol.encode(update))
            }
        }
    }

    fun updateRole(role: NearbyRole) {
        _state.update { it.copy(role = role) }
        if (_state.value.mode == NearbySessionMode.HOSTING) {
            scope.launch {
                val update = NearbyPacket.RoomSettingsUpdate(_state.value.roomMode, role)
                transport.sendBytes(endpointToPeer.keys.toList(), NearbyProtocol.encode(update))
            }
        }
    }

    fun regeneratePin(): String {
        val newPin = NearbyProtocol.generatePin()
        _state.update { it.copy(pin = newPin) }
        return newPin
    }

    fun toggleSyncEnabled(enabled: Boolean) {
        _state.update { it.copy(syncEnabled = enabled, isLocalSyncPaused = if (!enabled) false else it.isLocalSyncPaused) }
    }

    fun toggleLocalSyncPause() {
        _state.update { it.copy(isLocalSyncPaused = !it.isLocalSyncPaused) }
    }

    fun rejoinSync() {
        _state.update { it.copy(isLocalSyncPaused = false) }
        _state.value.lastSyncState?.let(onSyncStateApplied)
    }

    suspend fun createRoom(
        roomName: String = _state.value.roomName,
        roomMode: NearbyRoomMode = _state.value.roomMode,
        role: NearbyRole = _state.value.role,
        pin: String = _state.value.pin.ifBlank { NearbyProtocol.generatePin() }
    ) {
        stopSessionInternal()
        val encodedName = encodeAdvertisingName(roomName, roomMode == NearbyRoomMode.PRIVATE_PIN)
        _state.update {
            it.copy(
                mode = NearbySessionMode.HOSTING,
                roomName = roomName,
                roomMode = roomMode,
                role = role,
                pin = pin,
                connectedPeers = emptyList(),
                discoveredHosts = emptyList(),
                activeLeaderName = it.localProfile.displayName,
                errorMessage = null,
                statusMessage = "Salon actif (${if (roomMode == NearbyRoomMode.PRIVATE_PIN) "PIN $pin" else "Ouvert"})"
            )
        }
        runCatching {
            transport.startAdvertising(encodedName, NearbyProtocol.SERVICE_ID)
        }.onFailure { err ->
            _state.update { it.copy(mode = NearbySessionMode.IDLE, errorMessage = err.message) }
        }
    }

    suspend fun startDiscovery() {
        stopSessionInternal()
        _state.update {
            it.copy(
                mode = NearbySessionMode.DISCOVERING,
                discoveredHosts = emptyList(),
                connectedPeers = emptyList(),
                errorMessage = null,
                statusMessage = "Recherche de pupitres…"
            )
        }
        runCatching {
            transport.startDiscovery(NearbyProtocol.SERVICE_ID)
        }.onFailure { err ->
            _state.update { it.copy(mode = NearbySessionMode.IDLE, errorMessage = err.message) }
        }
    }

    suspend fun connectToHost(endpointId: String, enteredPin: String) {
        lastHostEndpointId = endpointId
        lastHostPin = enteredPin.trim()
        pendingJoinPinByEndpoint[endpointId] = lastHostPin
        _state.update { it.copy(errorMessage = null, statusMessage = "Connexion au pupitre…") }
        runCatching {
            transport.requestConnection(endpointId, _state.value.localProfile.summary())
        }.onFailure { err ->
            _state.update { it.copy(errorMessage = err.message) }
        }
    }

    suspend fun leaveRoom() {
        val myPeerId = _state.value.localProfile.peerId
        if (endpointToPeer.isNotEmpty()) {
            runCatching {
                transport.sendBytes(
                    endpointToPeer.keys.toList(),
                    NearbyProtocol.encode(NearbyPacket.Leave(myPeerId))
                )
            }
        }
        lastHostEndpointId = null
        lastHostPin = ""
        reconnectAttempts = 0
        stopSessionInternal()
        _state.update {
            it.copy(
                mode = NearbySessionMode.IDLE,
                connectedPeers = emptyList(),
                discoveredHosts = emptyList(),
                activeLeaderName = null,
                transferProgress = null,
                reconnecting = false,
                isLocalSyncPaused = false,
                statusMessage = null,
                errorMessage = null
            )
        }
    }

    /** Diffuse un état de synchronisation pupitre (morceau, mesure, boucle, tempo). */
    suspend fun publishSyncState(syncState: NearbySyncState) {
        val snap = _state.value
        if (!snap.syncEnabled) return
        val canPublish = when (snap.mode) {
            NearbySessionMode.HOSTING -> true
            NearbySessionMode.CONNECTED_CLIENT -> snap.role == NearbyRole.COLLABORATIVE
            else -> false
        }
        if (!canPublish) return
        val targets = endpointToPeer.keys.toList()
        if (targets.isEmpty()) return
        val packet = NearbyPacket.SyncStateUpdate(
            syncState = syncState.copy(updatedAtEpochMs = clock()),
            senderPeerId = snap.localProfile.peerId
        )
        _state.update { it.copy(lastSyncState = packet.syncState) }
        transport.sendBytes(targets, NearbyProtocol.encode(packet))
    }

    /**
     * Lance un partage **Delta Sync** : envoie d'abord l'offre d'inventaire (liste SHA-256).
     * Chaque client ne demandera que les partitions qu'il ne possède pas encore !
     */
    suspend fun sharePackageWithDeltaSync(
        type: OstinatiPackageType,
        title: String,
        groupTag: String,
        scoreHashes: List<String>
    ) {
        val targets = endpointToPeer.keys.toList()
        if (targets.isEmpty()) {
            _state.update { it.copy(statusMessage = "Aucun musicien connecté") }
            return
        }
        val offerId = UUID.randomUUID().toString()
        pendingOffers[offerId] = PendingOffer(offerId, type, title, groupTag, scoreHashes)
        currentTransferTitle = title
        val offer = NearbyPacket.InventoryOffer(
            offerId = offerId,
            packageType = type,
            title = title,
            groupTag = groupTag,
            scoreHashes = scoreHashes
        )
        transport.sendBytes(targets, NearbyProtocol.encode(offer))
        _state.update { it.copy(statusMessage = "Vérification des partitions manquantes…") }
    }

    suspend fun toggleTrustedPeer(peer: ConnectedPeer) {
        val newTrusted = !peer.isTrusted
        onToggleTrustedPeer(peer.profile, newTrusted)
        endpointToPeer[peer.endpointId]?.let { existing ->
            endpointToPeer[peer.endpointId] = existing.copy(isTrusted = newTrusted)
        }
        refreshConnectedPeers()
    }

    fun release() {
        eventsJob?.cancel()
        scope.launch { stopSessionInternal() }
    }

    private suspend fun stopSessionInternal() {
        runCatching { transport.stopAdvertising() }
        runCatching { transport.stopDiscovery() }
        runCatching { transport.stopAllEndpoints() }
        endpointToPeer.clear()
        pendingJoinPinByEndpoint.clear()
        pendingOffers.clear()
    }

    private suspend fun handleTransportEvent(event: NearbyTransportEvent) {
        when (event) {
            is NearbyTransportEvent.EndpointFound -> {
                val (roomName, pinProtected) = decodeAdvertisingName(event.endpointName)
                _state.update { state ->
                    val filtered = state.discoveredHosts.filterNot { it.endpointId == event.endpointId }
                    state.copy(
                        discoveredHosts = filtered + DiscoveredHost(event.endpointId, roomName, pinProtected)
                    )
                }
            }
            is NearbyTransportEvent.EndpointLost -> {
                _state.update { state ->
                    state.copy(discoveredHosts = state.discoveredHosts.filterNot { it.endpointId == event.endpointId })
                }
            }
            is NearbyTransportEvent.ConnectionInitiated -> {
                transport.acceptConnection(event.endpointId)
            }
            is NearbyTransportEvent.ConnectionResult -> {
                if (event.success) {
                    reconnectAttempts = 0
                    val snap = _state.value
                    if (snap.mode == NearbySessionMode.DISCOVERING || snap.mode == NearbySessionMode.CONNECTED_CLIENT) {
                        val enteredPin = pendingJoinPinByEndpoint.remove(event.endpointId) ?: lastHostPin
                        val hello = NearbyPacket.Hello(
                            profile = snap.localProfile,
                            roomPin = enteredPin,
                            role = snap.role
                        )
                        transport.sendBytes(listOf(event.endpointId), NearbyProtocol.encode(hello))
                    }
                } else {
                    pendingJoinPinByEndpoint.remove(event.endpointId)
                    _state.update { it.copy(errorMessage = event.errorMessage ?: "Connexion refusée") }
                }
            }
            is NearbyTransportEvent.Disconnected -> {
                val removed = endpointToPeer.remove(event.endpointId)
                refreshConnectedPeers()
                val snap = _state.value
                if (snap.mode == NearbySessionMode.HOSTING) {
                    broadcastPeerList()
                } else if (snap.mode == NearbySessionMode.CONNECTED_CLIENT && event.endpointId == lastHostEndpointId) {
                    // Reconnexion douce automatique aux micro-coupures (bornée à MAX_RECONNECT_ATTEMPTS)
                    if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
                        lastHostEndpointId = null
                        reconnectAttempts = 0
                        _state.update {
                            it.copy(
                                mode = NearbySessionMode.IDLE,
                                reconnecting = false,
                                activeLeaderName = null,
                                statusMessage = null,
                                errorMessage = "Connexion perdue après $MAX_RECONNECT_ATTEMPTS tentatives."
                            )
                        }
                    } else {
                        reconnectAttempts += 1
                        val attempt = reconnectAttempts
                        _state.update {
                            it.copy(
                                reconnecting = true,
                                statusMessage = "Micro-coupure détectée, reconnexion ($attempt/$MAX_RECONNECT_ATTEMPTS)…"
                            )
                        }
                        scope.launch {
                            delay(800)
                            val hostId = lastHostEndpointId ?: return@launch
                            if (_state.value.reconnecting) {
                                runCatching {
                                    transport.requestConnection(hostId, _state.value.localProfile.summary())
                                }.onFailure {
                                    _state.update {
                                        it.copy(errorMessage = "Échec de reconnexion ($attempt/$MAX_RECONNECT_ATTEMPTS)")
                                    }
                                }
                            }
                        }
                    }
                } else if (removed != null) {
                    _state.update { it.copy(statusMessage = "${removed.profile.displayName} déconnecté") }
                }
            }
            is NearbyTransportEvent.BytesReceived -> {
                NearbyProtocol.decode(event.bytes).onSuccess { packet ->
                    handlePacket(event.endpointId, packet)
                }
            }
            is NearbyTransportEvent.TransferProgress -> {
                val isOut = _state.value.mode == NearbySessionMode.HOSTING || pendingOffers.isNotEmpty()
                _state.update {
                    it.copy(
                        transferProgress = NearbyTransferProgress(
                            title = currentTransferTitle.ifEmpty { "Paquet .ostinati" },
                            transferredBytes = event.transferredBytes,
                            totalBytes = event.totalBytes,
                            isOutgoing = isOut
                        )
                    )
                }
            }
            is NearbyTransportEvent.FileReceived -> {
                val (imported, skipped) = onPackageReceived(event.fileBytes)
                _state.update {
                    it.copy(
                        transferProgress = null,
                        statusMessage = "Reçu : $imported importé(s), $skipped déjà présent(s)"
                    )
                }
                val ack = NearbyPacket.TransferAck(
                    transferId = UUID.randomUUID().toString(),
                    accepted = true,
                    importedCount = imported,
                    skippedCount = skipped
                )
                transport.sendBytes(listOf(event.endpointId), NearbyProtocol.encode(ack))
            }
        }
    }

    private suspend fun handlePacket(senderEndpointId: String, packet: NearbyPacket) {
        val snap = _state.value
        when (packet) {
            is NearbyPacket.Hello -> {
                if (snap.mode != NearbySessionMode.HOSTING) return
                val pinOk = snap.roomMode == NearbyRoomMode.OPEN || packet.roomPin == snap.pin
                if (!pinOk) {
                    val reject = NearbyPacket.Welcome(
                        accepted = false,
                        rejectReason = "Code PIN incorrect"
                    )
                    transport.sendBytes(listOf(senderEndpointId), NearbyProtocol.encode(reject))
                    transport.disconnectFromEndpoint(senderEndpointId)
                    return
                }
                val trusted = isPeerTrusted(packet.profile.peerId)
                endpointToPeer[senderEndpointId] = ConnectedPeer(
                    endpointId = senderEndpointId,
                    profile = packet.profile,
                    isHost = false,
                    isTrusted = trusted
                )
                refreshConnectedPeers()
                val welcome = NearbyPacket.Welcome(
                    accepted = true,
                    roomName = snap.roomName,
                    roomMode = snap.roomMode,
                    role = snap.role,
                    hostProfile = snap.localProfile,
                    peers = allProfilesForBroadcast(),
                    syncState = snap.lastSyncState
                )
                transport.sendBytes(listOf(senderEndpointId), NearbyProtocol.encode(welcome))
                broadcastPeerList()
                _state.update { it.copy(statusMessage = "${packet.profile.displayName} a rejoint le pupitre") }
            }
            is NearbyPacket.Welcome -> {
                if (!packet.accepted) {
                    lastHostEndpointId = null
                    _state.update {
                        it.copy(
                            mode = NearbySessionMode.DISCOVERING,
                            reconnecting = false,
                            errorMessage = packet.rejectReason.ifEmpty { "Connexion refusée" }
                        )
                    }
                    return
                }
                val hostProfile = packet.hostProfile ?: NearbyProfile("host", "Chef", "")
                val hostTrusted = isPeerTrusted(hostProfile.peerId)
                endpointToPeer[senderEndpointId] = ConnectedPeer(
                    endpointId = senderEndpointId,
                    profile = hostProfile,
                    isHost = true,
                    isTrusted = hostTrusted
                )
                transport.stopDiscovery()
                _state.update {
                    it.copy(
                        mode = NearbySessionMode.CONNECTED_CLIENT,
                        roomName = packet.roomName,
                        roomMode = packet.roomMode,
                        role = packet.role,
                        activeLeaderName = hostProfile.displayName,
                        lastSyncState = packet.syncState,
                        reconnecting = false,
                        errorMessage = null,
                        statusMessage = "Connecté à ${hostProfile.displayName}"
                    )
                }
                applyIncomingPeersList(packet.peers, hostProfile.peerId)
                if (packet.syncState != null && _state.value.syncEnabled && !_state.value.isLocalSyncPaused) {
                    onSyncStateApplied(packet.syncState)
                }
            }
            is NearbyPacket.PeerListUpdate -> {
                val hostId = _state.value.connectedPeers.firstOrNull { it.isHost }?.profile?.peerId
                applyIncomingPeersList(packet.peers, hostId)
            }
            is NearbyPacket.RoomSettingsUpdate -> {
                _state.update { it.copy(roomMode = packet.roomMode, role = packet.role) }
            }
            is NearbyPacket.SyncStateUpdate -> {
                _state.update { it.copy(lastSyncState = packet.syncState) }
                if (_state.value.syncEnabled && !_state.value.isLocalSyncPaused) {
                    onSyncStateApplied(packet.syncState)
                }
                // Si l'hôte reçoit un sync en mode Collaboratif, il le relaie aux autres clients
                if (_state.value.mode == NearbySessionMode.HOSTING && _state.value.role == NearbyRole.COLLABORATIVE) {
                    val others = endpointToPeer.keys.filter { it != senderEndpointId }
                    if (others.isNotEmpty()) {
                        transport.sendBytes(others, NearbyProtocol.encode(packet))
                    }
                }
            }
            is NearbyPacket.InventoryOffer -> {
                val localHashes = getLocalScoreHashes()
                val missing = packet.scoreHashes.filter { it.isBlank() || it !in localHashes }
                currentTransferTitle = packet.title
                val req = NearbyPacket.InventoryRequest(packet.offerId, missing)
                transport.sendBytes(listOf(senderEndpointId), NearbyProtocol.encode(req))
                if (missing.isEmpty() && packet.typeRequiresNoPayloadIfAllPresent()) {
                    _state.update { it.copy(statusMessage = "Déjà à jour (${packet.title})") }
                }
            }
            is NearbyPacket.InventoryRequest -> {
                val offer = pendingOffers[packet.offerId] ?: return
                val needPackage = packet.missingHashes.isNotEmpty() ||
                    offer.type != OstinatiPackageType.SCORE
                if (!needPackage) {
                    _state.update { it.copy(statusMessage = "Déjà à jour chez ce musicien") }
                    return
                }
                val bytes = buildDeltaPackageBytes(
                    packet.missingHashes,
                    offer.type,
                    offer.title,
                    offer.groupTag
                ) ?: return
                currentTransferTitle = offer.title
                val meta = NearbyPacket.TransferMetadata(
                    transferId = UUID.randomUUID().toString(),
                    offerId = offer.offerId,
                    packageType = offer.type,
                    title = offer.title,
                    groupTag = offer.groupTag,
                    totalBytes = bytes.size.toLong(),
                    scoreCount = packet.missingHashes.size
                )
                transport.sendBytes(listOf(senderEndpointId), NearbyProtocol.encode(meta))
                transport.sendFile(listOf(senderEndpointId), bytes)
                _state.update { it.copy(transferProgress = null, statusMessage = "Envoi terminé : ${offer.title}") }
            }
            is NearbyPacket.TransferMetadata -> {
                currentTransferTitle = packet.title
                _state.update {
                    it.copy(
                        transferProgress = NearbyTransferProgress(
                            title = packet.title,
                            transferredBytes = 0L,
                            totalBytes = packet.totalBytes,
                            isOutgoing = false
                        )
                    )
                }
            }
            is NearbyPacket.TransferAck -> {
                _state.update {
                    it.copy(
                        transferProgress = null,
                        statusMessage = "Synchronisé : ${packet.importedCount} ajoutée(s), ${packet.skippedCount} déjà présente(s)"
                    )
                }
            }
            is NearbyPacket.Leave -> {
                endpointToPeer.remove(senderEndpointId)
                refreshConnectedPeers()
                if (_state.value.mode == NearbySessionMode.HOSTING) {
                    broadcastPeerList()
                }
            }
        }
    }

    private fun NearbyPacket.InventoryOffer.typeRequiresNoPayloadIfAllPresent(): Boolean {
        return packageType == OstinatiPackageType.SCORE
    }

    private fun allProfilesForBroadcast(): List<NearbyProfile> {
        return listOf(_state.value.localProfile) + endpointToPeer.values.map { it.profile }
    }

    private suspend fun broadcastPeerList() {
        val update = NearbyPacket.PeerListUpdate(allProfilesForBroadcast())
        transport.sendBytes(endpointToPeer.keys.toList(), NearbyProtocol.encode(update))
    }

    private suspend fun applyIncomingPeersList(profiles: List<NearbyProfile>, hostPeerId: String?) {
        val myId = _state.value.localProfile.peerId
        val list = profiles.filter { it.peerId != myId }.map { p ->
            ConnectedPeer(
                endpointId = endpointToPeer.entries.firstOrNull { it.value.profile.peerId == p.peerId }?.key ?: p.peerId,
                profile = p,
                isHost = p.peerId == hostPeerId,
                isTrusted = isPeerTrusted(p.peerId)
            )
        }
        _state.update { it.copy(connectedPeers = list) }
    }

    private fun refreshConnectedPeers() {
        _state.update { it.copy(connectedPeers = endpointToPeer.values.toList()) }
    }

    companion object {
        private const val ADV_SEP = "\u001F"
        const val MAX_RECONNECT_ATTEMPTS = 3

        fun encodeAdvertisingName(roomName: String, isPinProtected: Boolean): String {
            val flag = if (isPinProtected) "1" else "0"
            return "${roomName.trim().ifEmpty { "Ostinati" }}$ADV_SEP$flag"
        }

        fun decodeAdvertisingName(raw: String): Pair<String, Boolean> {
            val parts = raw.split(ADV_SEP)
            val name = parts.firstOrNull().orEmpty().ifEmpty { "Ostinati" }
            val pinProtected = parts.getOrNull(1) == "1"
            return name to pinProtected
        }
    }
}
