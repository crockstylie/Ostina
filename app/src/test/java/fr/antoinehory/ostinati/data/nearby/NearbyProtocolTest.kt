package fr.antoinehory.ostinati.data.nearby

import fr.antoinehory.ostinati.domain.storage.OstinatiPackageType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class NearbyProtocolTest {

    @Test
    fun `round trip hello and welcome packets`() {
        val profile = NearbyProfile("peer-1", "Claire", "Trumpet Bb")
        val hello = NearbyPacket.Hello(profile, roomPin = "4821", role = NearbyRole.LEADER_READ_ONLY)
        val decodedHello = NearbyProtocol.decode(NearbyProtocol.encode(hello)).getOrThrow()
        assertEquals(hello, decodedHello)

        val sync = NearbySyncState(
            activeScoreHash = "abc123",
            activeScoreTitle = "Fanfare Royale",
            measureIndex = 12,
            loopStartMeasure = 8,
            loopEndMeasure = 16,
            tempoPercent = 90,
            isPlaying = true,
            updatedAtEpochMs = 42000L
        )
        val welcome = NearbyPacket.Welcome(
            accepted = true,
            roomName = "Pupitre Cuivres",
            roomMode = NearbyRoomMode.PRIVATE_PIN,
            role = NearbyRole.COLLABORATIVE,
            hostProfile = profile,
            peers = listOf(profile, NearbyProfile("peer-2", "Luc", "Tuba")),
            syncState = sync
        )
        val decodedWelcome = NearbyProtocol.decode(NearbyProtocol.encode(welcome)).getOrThrow()
        assertEquals(welcome, decodedWelcome)
    }

    @Test
    fun `round trip delta sync inventory and transfer ack packets`() {
        val offer = NearbyPacket.InventoryOffer(
            offerId = "offer-1",
            packageType = OstinatiPackageType.GROUP,
            title = "Fanfare",
            groupTag = "Fanfare",
            scoreHashes = listOf("hash-a", "hash-b", "hash-c")
        )
        assertEquals(offer, NearbyProtocol.decode(NearbyProtocol.encode(offer)).getOrThrow())

        val req = NearbyPacket.InventoryRequest("offer-1", listOf("hash-b"))
        assertEquals(req, NearbyProtocol.decode(NearbyProtocol.encode(req)).getOrThrow())

        val meta = NearbyPacket.TransferMetadata(
            transferId = "tx-1",
            offerId = "offer-1",
            packageType = OstinatiPackageType.GROUP,
            title = "Fanfare",
            groupTag = "Fanfare",
            totalBytes = 12345L,
            scoreCount = 1
        )
        assertEquals(meta, NearbyProtocol.decode(NearbyProtocol.encode(meta)).getOrThrow())

        val ack = NearbyPacket.TransferAck("tx-1", accepted = true, importedCount = 1, skippedCount = 2)
        assertEquals(ack, NearbyProtocol.decode(NearbyProtocol.encode(ack)).getOrThrow())
    }

    @Test
    fun `generatePin always produces 4 digits`() {
        val rng = Random(42)
        repeat(50) {
            val pin = NearbyProtocol.generatePin(rng)
            assertEquals(4, pin.length)
            assertTrue(pin.all(Char::isDigit))
        }
    }

    @Test
    fun `decode rejects unknown packet type`() {
        val bad = """{"v":1,"t":"unknown_type"}""".toByteArray(Charsets.UTF_8)
        assertTrue(NearbyProtocol.decode(bad).isFailure)
    }
}
