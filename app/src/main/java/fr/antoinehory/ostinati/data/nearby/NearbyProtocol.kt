package fr.antoinehory.ostinati.data.nearby

import fr.antoinehory.ostinati.domain.model.MiniJson
import fr.antoinehory.ostinati.domain.storage.OstinatiPackageType
import kotlin.random.Random

/** Mode d'accès d'un salon Nearby P2P. */
enum class NearbyRoomMode { PRIVATE_PIN, OPEN }

/** Rôle d'un pupitre dans un salon Nearby P2P. */
enum class NearbyRole { LEADER_READ_ONLY, COLLABORATIVE }

/** Profil musicien local diffusé dans le salon (Nom • Instrument). */
data class NearbyProfile(
    val peerId: String,
    val displayName: String,
    val instrumentLabel: String
) {
    fun summary(): String {
        val inst = instrumentLabel.trim()
        return if (inst.isEmpty()) displayName else "$displayName • $inst"
    }
}

/** État de synchronisation pupitre diffusé par le Chef (ou en mode Collaboratif). */
data class NearbySyncState(
    val activeScoreHash: String = "",
    val activeScoreTitle: String = "",
    val measureIndex: Int = 0,
    val loopStartMeasure: Int? = null,
    val loopEndMeasure: Int? = null,
    val tempoPercent: Int = 100,
    val isPlaying: Boolean = false,
    val updatedAtEpochMs: Long = 0L
)

/** Messages du protocole Ostinati Nearby v1 (JSON pur Kotlin sans réflexion R8). */
sealed interface NearbyPacket {
    data class Hello(
        val profile: NearbyProfile,
        val roomPin: String,
        val role: NearbyRole
    ) : NearbyPacket

    data class Welcome(
        val accepted: Boolean,
        val rejectReason: String = "",
        val roomName: String = "",
        val roomMode: NearbyRoomMode = NearbyRoomMode.PRIVATE_PIN,
        val role: NearbyRole = NearbyRole.LEADER_READ_ONLY,
        val hostProfile: NearbyProfile? = null,
        val peers: List<NearbyProfile> = emptyList(),
        val syncState: NearbySyncState? = null
    ) : NearbyPacket

    data class PeerListUpdate(
        val peers: List<NearbyProfile>
    ) : NearbyPacket

    data class RoomSettingsUpdate(
        val roomMode: NearbyRoomMode,
        val role: NearbyRole
    ) : NearbyPacket

    data class SyncStateUpdate(
        val syncState: NearbySyncState,
        val senderPeerId: String
    ) : NearbyPacket

    data class InventoryOffer(
        val offerId: String,
        val packageType: OstinatiPackageType,
        val title: String,
        val groupTag: String,
        val scoreHashes: List<String>
    ) : NearbyPacket

    data class InventoryRequest(
        val offerId: String,
        val missingHashes: List<String>
    ) : NearbyPacket

    data class TransferMetadata(
        val transferId: String,
        val offerId: String,
        val packageType: OstinatiPackageType,
        val title: String,
        val groupTag: String,
        val totalBytes: Long,
        val scoreCount: Int
    ) : NearbyPacket

    data class TransferAck(
        val transferId: String,
        val accepted: Boolean,
        val importedCount: Int,
        val skippedCount: Int
    ) : NearbyPacket

    data class Leave(
        val peerId: String
    ) : NearbyPacket
}

/**
 * Codec JSON pur Kotlin (`MiniJson`) pour le protocole Nearby Ostinati v1.
 * Garantit 0 réflexion à l'exécution sous R8 global et 100 % testabilité JVM.
 */
object NearbyProtocol {

    const val PROTOCOL_VERSION = 1
    const val SERVICE_ID = "fr.antoinehory.ostinati.nearby.v1"

    fun generatePin(random: Random = Random.Default): String {
        return random.nextInt(1000, 10000).toString()
    }

    fun encode(packet: NearbyPacket): ByteArray {
        val map = linkedMapOf<String, Any?>("v" to PROTOCOL_VERSION)
        when (packet) {
            is NearbyPacket.Hello -> {
                map["t"] = "hello"
                map["profile"] = encodeProfile(packet.profile)
                map["roomPin"] = packet.roomPin
                map["role"] = packet.role.name
            }
            is NearbyPacket.Welcome -> {
                map["t"] = "welcome"
                map["accepted"] = packet.accepted
                map["rejectReason"] = packet.rejectReason
                map["roomName"] = packet.roomName
                map["roomMode"] = packet.roomMode.name
                map["role"] = packet.role.name
                map["hostProfile"] = packet.hostProfile?.let(::encodeProfile)
                map["peers"] = packet.peers.map(::encodeProfile)
                map["syncState"] = packet.syncState?.let(::encodeSyncState)
            }
            is NearbyPacket.PeerListUpdate -> {
                map["t"] = "peers"
                map["peers"] = packet.peers.map(::encodeProfile)
            }
            is NearbyPacket.RoomSettingsUpdate -> {
                map["t"] = "room_settings"
                map["roomMode"] = packet.roomMode.name
                map["role"] = packet.role.name
            }
            is NearbyPacket.SyncStateUpdate -> {
                map["t"] = "sync"
                map["senderPeerId"] = packet.senderPeerId
                map["syncState"] = encodeSyncState(packet.syncState)
            }
            is NearbyPacket.InventoryOffer -> {
                map["t"] = "inv_offer"
                map["offerId"] = packet.offerId
                map["packageType"] = packet.packageType.name
                map["title"] = packet.title
                map["groupTag"] = packet.groupTag
                map["scoreHashes"] = packet.scoreHashes
            }
            is NearbyPacket.InventoryRequest -> {
                map["t"] = "inv_req"
                map["offerId"] = packet.offerId
                map["missingHashes"] = packet.missingHashes
            }
            is NearbyPacket.TransferMetadata -> {
                map["t"] = "xfer_meta"
                map["transferId"] = packet.transferId
                map["offerId"] = packet.offerId
                map["packageType"] = packet.packageType.name
                map["title"] = packet.title
                map["groupTag"] = packet.groupTag
                map["totalBytes"] = packet.totalBytes
                map["scoreCount"] = packet.scoreCount
            }
            is NearbyPacket.TransferAck -> {
                map["t"] = "xfer_ack"
                map["transferId"] = packet.transferId
                map["accepted"] = packet.accepted
                map["importedCount"] = packet.importedCount
                map["skippedCount"] = packet.skippedCount
            }
            is NearbyPacket.Leave -> {
                map["t"] = "leave"
                map["peerId"] = packet.peerId
            }
        }
        return MiniJson.stringify(map).toByteArray(Charsets.UTF_8)
    }

    @Suppress("UNCHECKED_CAST")
    fun decode(bytes: ByteArray): Result<NearbyPacket> = runCatching {
        val json = bytes.toString(Charsets.UTF_8)
        val map = MiniJson.parseObject(json)
        val type = (map["t"] as? String) ?: error("Missing packet type 't'")
        when (type) {
            "hello" -> NearbyPacket.Hello(
                profile = decodeProfile(map["profile"] as? Map<String, Any?> ?: error("Missing profile")),
                roomPin = (map["roomPin"] as? String).orEmpty(),
                role = parseEnum(map["role"] as? String, NearbyRole.LEADER_READ_ONLY)
            )
            "welcome" -> NearbyPacket.Welcome(
                accepted = (map["accepted"] as? Boolean) ?: false,
                rejectReason = (map["rejectReason"] as? String).orEmpty(),
                roomName = (map["roomName"] as? String).orEmpty(),
                roomMode = parseEnum(map["roomMode"] as? String, NearbyRoomMode.PRIVATE_PIN),
                role = parseEnum(map["role"] as? String, NearbyRole.LEADER_READ_ONLY),
                hostProfile = (map["hostProfile"] as? Map<String, Any?>)?.let(::decodeProfile),
                peers = (map["peers"] as? List<Map<String, Any?>>)?.map(::decodeProfile).orEmpty(),
                syncState = (map["syncState"] as? Map<String, Any?>)?.let(::decodeSyncState)
            )
            "peers" -> NearbyPacket.PeerListUpdate(
                peers = (map["peers"] as? List<Map<String, Any?>>)?.map(::decodeProfile).orEmpty()
            )
            "room_settings" -> NearbyPacket.RoomSettingsUpdate(
                roomMode = parseEnum(map["roomMode"] as? String, NearbyRoomMode.PRIVATE_PIN),
                role = parseEnum(map["role"] as? String, NearbyRole.LEADER_READ_ONLY)
            )
            "sync" -> NearbyPacket.SyncStateUpdate(
                syncState = decodeSyncState(map["syncState"] as? Map<String, Any?> ?: error("Missing syncState")),
                senderPeerId = (map["senderPeerId"] as? String).orEmpty()
            )
            "inv_offer" -> NearbyPacket.InventoryOffer(
                offerId = (map["offerId"] as? String).orEmpty(),
                packageType = parseEnum(map["packageType"] as? String, OstinatiPackageType.SCORE),
                title = (map["title"] as? String).orEmpty(),
                groupTag = (map["groupTag"] as? String).orEmpty(),
                scoreHashes = (map["scoreHashes"] as? List<Any?>)?.mapNotNull { it as? String }.orEmpty()
            )
            "inv_req" -> NearbyPacket.InventoryRequest(
                offerId = (map["offerId"] as? String).orEmpty(),
                missingHashes = (map["missingHashes"] as? List<Any?>)?.mapNotNull { it as? String }.orEmpty()
            )
            "xfer_meta" -> NearbyPacket.TransferMetadata(
                transferId = (map["transferId"] as? String).orEmpty(),
                offerId = (map["offerId"] as? String).orEmpty(),
                packageType = parseEnum(map["packageType"] as? String, OstinatiPackageType.SCORE),
                title = (map["title"] as? String).orEmpty(),
                groupTag = (map["groupTag"] as? String).orEmpty(),
                totalBytes = (map["totalBytes"] as? Number)?.toLong() ?: 0L,
                scoreCount = (map["scoreCount"] as? Number)?.toInt() ?: 0
            )
            "xfer_ack" -> NearbyPacket.TransferAck(
                transferId = (map["transferId"] as? String).orEmpty(),
                accepted = (map["accepted"] as? Boolean) ?: false,
                importedCount = (map["importedCount"] as? Number)?.toInt() ?: 0,
                skippedCount = (map["skippedCount"] as? Number)?.toInt() ?: 0
            )
            "leave" -> NearbyPacket.Leave(
                peerId = (map["peerId"] as? String).orEmpty()
            )
            else -> error("Unknown Nearby packet type: $type")
        }
    }

    private fun encodeProfile(p: NearbyProfile): Map<String, Any?> = linkedMapOf(
        "peerId" to p.peerId,
        "displayName" to p.displayName,
        "instrumentLabel" to p.instrumentLabel
    )

    private fun decodeProfile(map: Map<String, Any?>): NearbyProfile = NearbyProfile(
        peerId = (map["peerId"] as? String).orEmpty(),
        displayName = (map["displayName"] as? String).orEmpty(),
        instrumentLabel = (map["instrumentLabel"] as? String).orEmpty()
    )

    private fun encodeSyncState(s: NearbySyncState): Map<String, Any?> = linkedMapOf(
        "activeScoreHash" to s.activeScoreHash,
        "activeScoreTitle" to s.activeScoreTitle,
        "measureIndex" to s.measureIndex,
        "loopStartMeasure" to s.loopStartMeasure,
        "loopEndMeasure" to s.loopEndMeasure,
        "tempoPercent" to s.tempoPercent,
        "isPlaying" to s.isPlaying,
        "updatedAtEpochMs" to s.updatedAtEpochMs
    )

    private fun decodeSyncState(map: Map<String, Any?>): NearbySyncState = NearbySyncState(
        activeScoreHash = (map["activeScoreHash"] as? String).orEmpty(),
        activeScoreTitle = (map["activeScoreTitle"] as? String).orEmpty(),
        measureIndex = (map["measureIndex"] as? Number)?.toInt() ?: 0,
        loopStartMeasure = (map["loopStartMeasure"] as? Number)?.toInt(),
        loopEndMeasure = (map["loopEndMeasure"] as? Number)?.toInt(),
        tempoPercent = (map["tempoPercent"] as? Number)?.toInt() ?: 100,
        isPlaying = (map["isPlaying"] as? Boolean) ?: false,
        updatedAtEpochMs = (map["updatedAtEpochMs"] as? Number)?.toLong() ?: 0L
    )

    private inline fun <reified E : Enum<E>> parseEnum(raw: String?, fallback: E): E {
        if (raw.isNullOrBlank()) return fallback
        return runCatching { enumValueOf<E>(raw) }.getOrDefault(fallback)
    }
}
