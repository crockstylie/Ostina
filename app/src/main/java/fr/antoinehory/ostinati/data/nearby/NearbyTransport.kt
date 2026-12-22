package fr.antoinehory.ostinati.data.nearby

import android.content.Context
import android.net.Uri
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Événements remontés par un transport Nearby (Google Play Services ou loopback mémoire JVM). */
sealed interface NearbyTransportEvent {
    data class EndpointFound(val endpointId: String, val endpointName: String) : NearbyTransportEvent
    data class EndpointLost(val endpointId: String) : NearbyTransportEvent
    data class ConnectionInitiated(val endpointId: String, val endpointName: String, val authDigits: String) : NearbyTransportEvent
    data class ConnectionResult(val endpointId: String, val success: Boolean, val errorMessage: String? = null) : NearbyTransportEvent
    data class Disconnected(val endpointId: String) : NearbyTransportEvent
    data class BytesReceived(val endpointId: String, val bytes: ByteArray) : NearbyTransportEvent
    data class FileReceived(val endpointId: String, val fileBytes: ByteArray) : NearbyTransportEvent
    data class TransferProgress(val endpointId: String, val transferredBytes: Long, val totalBytes: Long) : NearbyTransportEvent
}

/** Interface abstraite permettant de tester la logique de session Nearby sur JVM sans appareil. */
interface NearbyTransport {
    val events: Flow<NearbyTransportEvent>

    suspend fun startAdvertising(endpointName: String, serviceId: String = NearbyProtocol.SERVICE_ID)
    suspend fun stopAdvertising()
    suspend fun startDiscovery(serviceId: String = NearbyProtocol.SERVICE_ID)
    suspend fun stopDiscovery()
    suspend fun requestConnection(endpointId: String, localEndpointName: String)
    suspend fun acceptConnection(endpointId: String)
    suspend fun rejectConnection(endpointId: String)
    suspend fun disconnectFromEndpoint(endpointId: String)
    suspend fun stopAllEndpoints()
    suspend fun sendBytes(endpointIds: List<String>, bytes: ByteArray)
    suspend fun sendFile(endpointIds: List<String>, fileBytes: ByteArray)
}

/**
 * Implémentation réelle Google Nearby Connections (`Strategy.P2P_STAR`, 100 % hors-ligne).
 */
class GoogleNearbyTransport(context: Context) : NearbyTransport {

    private val appContext = context.applicationContext
    private val client = Nearby.getConnectionsClient(appContext)
    private val tempDir = File(appContext.cacheDir, "nearby_transfers").apply { mkdirs() }

    private val _events = MutableSharedFlow<NearbyTransportEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val events: Flow<NearbyTransportEvent> = _events.asSharedFlow()

    private val incomingFilePayloads = ConcurrentHashMap<Long, Payload>()
    private val outgoingTempFiles = ConcurrentHashMap<Long, File>()

    init {
        cleanupStaleTempFiles()
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> {
                    payload.asBytes()?.let { bytes ->
                        _events.tryEmit(NearbyTransportEvent.BytesReceived(endpointId, bytes))
                    }
                }
                Payload.Type.FILE -> {
                    incomingFilePayloads[payload.id] = payload
                }
                else -> Unit
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (update.totalBytes > 0L) {
                _events.tryEmit(
                    NearbyTransportEvent.TransferProgress(
                        endpointId = endpointId,
                        transferredBytes = update.bytesTransferred,
                        totalBytes = update.totalBytes
                    )
                )
            }
            if (update.status == PayloadTransferUpdate.Status.SUCCESS) {
                deleteOutgoingTempFile(update.payloadId)
                val filePayload = incomingFilePayloads.remove(update.payloadId) ?: return
                val pfd = filePayload.asFile()?.asParcelFileDescriptor() ?: return
                runCatching {
                    val bytes = pfd.use {
                        FileInputStreamSafe.readAllBytes(it)
                    }
                    _events.tryEmit(NearbyTransportEvent.FileReceived(endpointId, bytes))
                }
            } else if (update.status == PayloadTransferUpdate.Status.FAILURE ||
                update.status == PayloadTransferUpdate.Status.CANCELED
            ) {
                deleteOutgoingTempFile(update.payloadId)
                incomingFilePayloads.remove(update.payloadId)
            }
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            _events.tryEmit(
                NearbyTransportEvent.ConnectionInitiated(
                    endpointId = endpointId,
                    endpointName = info.endpointName,
                    authDigits = info.authenticationDigits
                )
            )
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            val ok = result.status.isSuccess
            _events.tryEmit(
                NearbyTransportEvent.ConnectionResult(
                    endpointId = endpointId,
                    success = ok,
                    errorMessage = if (ok) null else result.status.statusMessage ?: "Connection failed"
                )
            )
        }

        override fun onDisconnected(endpointId: String) {
            _events.tryEmit(NearbyTransportEvent.Disconnected(endpointId))
        }
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            _events.tryEmit(NearbyTransportEvent.EndpointFound(endpointId, info.endpointName))
        }

        override fun onEndpointLost(endpointId: String) {
            _events.tryEmit(NearbyTransportEvent.EndpointLost(endpointId))
        }
    }

    override suspend fun startAdvertising(endpointName: String, serviceId: String) {
        val options = AdvertisingOptions.Builder()
            .setStrategy(Strategy.P2P_STAR)
            .build()
        client.startAdvertising(endpointName, serviceId, connectionLifecycleCallback, options).await()
    }

    override suspend fun stopAdvertising() {
        runCatching { client.stopAdvertising() }
    }

    override suspend fun startDiscovery(serviceId: String) {
        val options = DiscoveryOptions.Builder()
            .setStrategy(Strategy.P2P_STAR)
            .build()
        client.startDiscovery(serviceId, discoveryCallback, options).await()
    }

    override suspend fun stopDiscovery() {
        runCatching { client.stopDiscovery() }
    }

    override suspend fun requestConnection(endpointId: String, localEndpointName: String) {
        client.requestConnection(localEndpointName, endpointId, connectionLifecycleCallback).await()
    }

    override suspend fun acceptConnection(endpointId: String) {
        client.acceptConnection(endpointId, payloadCallback).await()
    }

    override suspend fun rejectConnection(endpointId: String) {
        runCatching { client.rejectConnection(endpointId).await() }
    }

    override suspend fun disconnectFromEndpoint(endpointId: String) {
        runCatching { client.disconnectFromEndpoint(endpointId) }
    }

    override suspend fun stopAllEndpoints() {
        runCatching { client.stopAllEndpoints() }
        incomingFilePayloads.clear()
        cleanupStaleTempFiles()
    }

    override suspend fun sendBytes(endpointIds: List<String>, bytes: ByteArray) {
        if (endpointIds.isEmpty()) return
        client.sendPayload(endpointIds, Payload.fromBytes(bytes)).await()
    }

    override suspend fun sendFile(endpointIds: List<String>, fileBytes: ByteArray) {
        if (endpointIds.isEmpty()) return
        val (tempFile, payload) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val file = File.createTempFile("ostinati_send_", ".ostinati", tempDir)
            file.writeBytes(fileBytes)
            val uri: Uri = Uri.fromFile(file)
            val p = appContext.contentResolver.openFileDescriptor(uri, "r")?.let { pfd ->
                Payload.fromFile(pfd)
            } ?: run {
                runCatching { file.delete() }
                error("Unable to open temp Nearby file payload")
            }
            file to p
        }
        outgoingTempFiles[payload.id] = tempFile
        try {
            client.sendPayload(endpointIds, payload).await()
        } catch (err: Throwable) {
            deleteOutgoingTempFile(payload.id)
            throw err
        }
    }

    private fun deleteOutgoingTempFile(payloadId: Long) {
        val file = outgoingTempFiles.remove(payloadId) ?: return
        runCatching { if (file.exists()) file.delete() }
    }

    private fun cleanupStaleTempFiles() {
        val tracked = outgoingTempFiles.values.toList()
        outgoingTempFiles.clear()
        tracked.forEach { file -> runCatching { if (file.exists()) file.delete() } }
        tempDir.listFiles { file ->
            file.name.startsWith("ostinati_send_") && file.name.endsWith(".ostinati")
        }?.forEach { file ->
            runCatching { file.delete() }
        }
    }

    private object FileInputStreamSafe {
        fun readAllBytes(pfd: android.os.ParcelFileDescriptor): ByteArray {
            return android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
        }
    }
}

/**
 * Bus loopback en mémoire pour tester hôte ↔ N clients sur JVM (sans Play Services ni Android).
 */
class InMemoryNearbyBus {
    private val nodes = ConcurrentHashMap<String, InMemoryNearbyTransport>()

    fun register(endpointId: String, transport: InMemoryNearbyTransport) {
        nodes[endpointId] = transport
    }

    fun get(endpointId: String): InMemoryNearbyTransport? = nodes[endpointId]

    fun allAdvertisers(serviceId: String): List<Pair<String, String>> {
        return nodes.entries.mapNotNull { (id, t) ->
            val adv = t.advertisingName ?: return@mapNotNull null
            if (t.advertisingServiceId == serviceId) id to adv else null
        }
    }

    fun notifyAdvertisingStarted(hostId: String, hostName: String, serviceId: String) {
        nodes.values.forEach { t ->
            if (t.endpointId != hostId && t.discoveringServiceId == serviceId) {
                t.emit(NearbyTransportEvent.EndpointFound(hostId, hostName))
            }
        }
    }

    fun notifyAdvertisingStopped(hostId: String, serviceId: String) {
        nodes.values.forEach { t ->
            if (t.endpointId != hostId && t.discoveringServiceId == serviceId) {
                t.emit(NearbyTransportEvent.EndpointLost(hostId))
            }
        }
    }
}

class InMemoryNearbyTransport(
    val endpointId: String,
    private val bus: InMemoryNearbyBus
) : NearbyTransport {

    private val _events = MutableSharedFlow<NearbyTransportEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val events: Flow<NearbyTransportEvent> = _events.asSharedFlow()

    @Volatile
    var advertisingName: String? = null
        private set

    @Volatile
    var advertisingServiceId: String? = null
        private set

    @Volatile
    var discoveringServiceId: String? = null
        private set

    private val connectedEndpoints = ConcurrentHashMap.newKeySet<String>()

    init {
        bus.register(endpointId, this)
    }

    internal fun emit(event: NearbyTransportEvent) {
        _events.tryEmit(event)
    }

    override suspend fun startAdvertising(endpointName: String, serviceId: String) {
        advertisingName = endpointName
        advertisingServiceId = serviceId
        bus.notifyAdvertisingStarted(endpointId, endpointName, serviceId)
    }

    override suspend fun stopAdvertising() {
        val svc = advertisingServiceId ?: return
        advertisingName = null
        advertisingServiceId = null
        bus.notifyAdvertisingStopped(endpointId, svc)
    }

    override suspend fun startDiscovery(serviceId: String) {
        discoveringServiceId = serviceId
        bus.allAdvertisers(serviceId).forEach { (hostId, hostName) ->
            if (hostId != endpointId) {
                emit(NearbyTransportEvent.EndpointFound(hostId, hostName))
            }
        }
    }

    override suspend fun stopDiscovery() {
        discoveringServiceId = null
    }

    override suspend fun requestConnection(endpointId: String, localEndpointName: String) {
        val target = bus.get(endpointId) ?: run {
            emit(NearbyTransportEvent.ConnectionResult(endpointId, false, "Endpoint not found"))
            return
        }
        val authDigits = "1234"
        emit(NearbyTransportEvent.ConnectionInitiated(endpointId, target.advertisingName ?: endpointId, authDigits))
        target.emit(NearbyTransportEvent.ConnectionInitiated(this.endpointId, localEndpointName, authDigits))
    }

    override suspend fun acceptConnection(endpointId: String) {
        val target = bus.get(endpointId) ?: return
        connectedEndpoints.add(endpointId)
        target.connectedEndpoints.add(this.endpointId)
        emit(NearbyTransportEvent.ConnectionResult(endpointId, true))
        target.emit(NearbyTransportEvent.ConnectionResult(this.endpointId, true))
    }

    override suspend fun rejectConnection(endpointId: String) {
        val target = bus.get(endpointId)
        emit(NearbyTransportEvent.ConnectionResult(endpointId, false, "Rejected"))
        target?.emit(NearbyTransportEvent.ConnectionResult(this.endpointId, false, "Rejected"))
    }

    override suspend fun disconnectFromEndpoint(endpointId: String) {
        if (connectedEndpoints.remove(endpointId)) {
            emit(NearbyTransportEvent.Disconnected(endpointId))
            bus.get(endpointId)?.let { peer ->
                peer.connectedEndpoints.remove(this.endpointId)
                peer.emit(NearbyTransportEvent.Disconnected(this.endpointId))
            }
        }
    }

    override suspend fun stopAllEndpoints() {
        val peers = connectedEndpoints.toList()
        peers.forEach { disconnectFromEndpoint(it) }
    }

    override suspend fun sendBytes(endpointIds: List<String>, bytes: ByteArray) {
        endpointIds.forEach { targetId ->
            bus.get(targetId)?.emit(NearbyTransportEvent.BytesReceived(this.endpointId, bytes))
        }
    }

    override suspend fun sendFile(endpointIds: List<String>, fileBytes: ByteArray) {
        endpointIds.forEach { targetId ->
            val target = bus.get(targetId) ?: return@forEach
            val total = fileBytes.size.toLong()
            emit(NearbyTransportEvent.TransferProgress(targetId, total, total))
            target.emit(NearbyTransportEvent.TransferProgress(this.endpointId, total, total))
            target.emit(NearbyTransportEvent.FileReceived(this.endpointId, fileBytes))
        }
    }
}
