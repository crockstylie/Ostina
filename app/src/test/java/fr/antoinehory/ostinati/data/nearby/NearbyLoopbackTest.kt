package fr.antoinehory.ostinati.data.nearby

import fr.antoinehory.ostinati.domain.storage.OstinatiPackageType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NearbyLoopbackTest {

    @Test
    fun `host with 2 clients supports PIN auth, sync broadcast, local pause, and SHA-256 delta sync`() = runTest(UnconfinedTestDispatcher()) {
        val bus = InMemoryNearbyBus()
        val hostTransport = InMemoryNearbyTransport("host", bus)
        val client1Transport = InMemoryNearbyTransport("client1", bus)
        val client2Transport = InMemoryNearbyTransport("client2", bus)

        val receivedSyncByC1 = mutableListOf<NearbySyncState>()
        val receivedSyncByC2 = mutableListOf<NearbySyncState>()
        val requestedMissingByHost = mutableListOf<List<String>>()
        var c1ReceivedBytes: ByteArray? = null
        var c2ReceivedBytes: ByteArray? = null

        val host = NearbySessionController(
            transport = hostTransport,
            scope = backgroundScope,
            buildDeltaPackageBytes = { missing, _, _, _ ->
                requestedMissingByHost.add(missing)
                "DELTA:${missing.joinToString(",")}".toByteArray(Charsets.UTF_8)
            }
        )
        host.updateLocalProfile("Chef Antoine", "Trompette")

        val client1 = NearbySessionController(
            transport = client1Transport,
            scope = backgroundScope,
            getLocalScoreHashes = { setOf("hash-1") }, // possède déjà hash-1
            onPackageReceived = { bytes ->
                c1ReceivedBytes = bytes
                1 to 1
            },
            onSyncStateApplied = { receivedSyncByC1.add(it) }
        )
        client1.updateLocalProfile("Claire", "Cor")

        val client2 = NearbySessionController(
            transport = client2Transport,
            scope = backgroundScope,
            getLocalScoreHashes = { emptySet() }, // ne possède rien
            onPackageReceived = { bytes ->
                c2ReceivedBytes = bytes
                2 to 0
            },
            onSyncStateApplied = { receivedSyncByC2.add(it) }
        )
        client2.updateLocalProfile("Luc", "Tuba")

        // Démarre les collecteurs d'événements dans le TestScope
        advanceUntilIdle()

        // 1. Hôte ouvre un salon Privé (PIN 4821)
        host.createRoom("Fanfare", NearbyRoomMode.PRIVATE_PIN, NearbyRole.LEADER_READ_ONLY, pin = "4821")
        client1.startDiscovery()
        client2.startDiscovery()
        advanceUntilIdle()

        assertEquals(1, client1.state.value.discoveredHosts.size)
        assertEquals(1, client2.state.value.discoveredHosts.size)

        // 2. Client 1 essaie un mauvais PIN -> rejeté
        client1.connectToHost("host", "0000")
        advanceUntilIdle()
        assertEquals(NearbySessionMode.DISCOVERING, client1.state.value.mode)
        assertEquals("Code PIN incorrect", client1.state.value.errorMessage)

        // 3. Client 1 & Client 2 se connectent avec le bon PIN
        client1.connectToHost("host", "4821")
        client2.connectToHost("host", "4821")
        advanceUntilIdle()

        assertEquals(NearbySessionMode.CONNECTED_CLIENT, client1.state.value.mode)
        assertEquals(NearbySessionMode.CONNECTED_CLIENT, client2.state.value.mode)
        assertEquals(2, host.state.value.connectedPeers.size)

        // 4. Synchro Pupitre du Chef -> les 2 clients reçoivent
        val sync1 = NearbySyncState(activeScoreHash = "hash-1", activeScoreTitle = "Marche", measureIndex = 8, tempoPercent = 95)
        host.publishSyncState(sync1)
        advanceUntilIdle()
        assertEquals(1, receivedSyncByC1.size)
        assertEquals(8, receivedSyncByC1.last().measureIndex)
        assertEquals(1, receivedSyncByC2.size)

        // 5. Client 1 met la synchro en pause locale en 1 tap -> n'est plus forcé
        client1.toggleLocalSyncPause()
        val sync2 = sync1.copy(measureIndex = 24)
        host.publishSyncState(sync2)
        advanceUntilIdle()
        assertEquals(1, receivedSyncByC1.size) // pause respectée
        assertEquals(2, receivedSyncByC2.size) // client2 suit toujours

        // 6. Client 1 rejoint la synchro -> rattrape la mesure 24
        client1.rejoinSync()
        assertEquals(2, receivedSyncByC1.size)
        assertEquals(24, receivedSyncByC1.last().measureIndex)

        // 7. Delta Sync SHA-256 : on propose hash-1 & hash-2
        host.sharePackageWithDeltaSync(
            type = OstinatiPackageType.GROUP,
            title = "Fanfare",
            groupTag = "Fanfare",
            scoreHashes = listOf("hash-1", "hash-2")
        )
        advanceUntilIdle()

        assertEquals("DELTA:hash-2", c1ReceivedBytes?.toString(Charsets.UTF_8))
        assertEquals("DELTA:hash-1,hash-2", c2ReceivedBytes?.toString(Charsets.UTF_8))
        assertTrue(requestedMissingByHost.any { it == listOf("hash-2") })
        assertTrue(requestedMissingByHost.any { it == listOf("hash-1", "hash-2") })

        // 8. Quitter proprement
        host.leaveRoom()
        advanceUntilIdle()
        assertEquals(NearbySessionMode.IDLE, host.state.value.mode)
        assertNull(host.state.value.activeLeaderName)
    }
}
