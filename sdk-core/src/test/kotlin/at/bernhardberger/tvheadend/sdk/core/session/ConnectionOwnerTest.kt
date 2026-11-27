@file:OptIn(SubscriptionInfrastructureApi::class,
    at.bernhardberger.tvheadend.sdk.playback.ExperimentalTvheadendApi::class)

package at.bernhardberger.tvheadend.sdk.core.session

import at.bernhardberger.tvheadend.sdk.core.ArtworkId
import at.bernhardberger.tvheadend.sdk.core.ArtworkLoadResult
import at.bernhardberger.tvheadend.sdk.core.AutorecRuleCreate
import at.bernhardberger.tvheadend.sdk.core.CachedArtworkReference
import at.bernhardberger.tvheadend.sdk.core.AutorecRuleId
import at.bernhardberger.tvheadend.sdk.core.AutorecRuleUpdate
import at.bernhardberger.tvheadend.sdk.core.CapabilityAccess
import at.bernhardberger.tvheadend.sdk.core.Channel
import at.bernhardberger.tvheadend.sdk.core.ChannelCatalog
import at.bernhardberger.tvheadend.sdk.core.ChannelRepositoryState
import java.io.File
import at.bernhardberger.tvheadend.sdk.core.cache.MetadataCacheStore
import at.bernhardberger.tvheadend.sdk.core.cache.MetadataCacheRuntime
import at.bernhardberger.tvheadend.sdk.core.cache.CacheNamespace
import at.bernhardberger.tvheadend.sdk.core.cache.FileArtworkCacheStore
import at.bernhardberger.tvheadend.sdk.core.cache.CachedCatalog
import at.bernhardberger.tvheadend.sdk.core.cache.CachedEpg
import at.bernhardberger.tvheadend.sdk.core.MetadataCachePolicy
import at.bernhardberger.tvheadend.sdk.core.CacheStatistics
import at.bernhardberger.tvheadend.sdk.core.CurrentSessionObservation
import at.bernhardberger.tvheadend.sdk.core.DvrConfigId
import at.bernhardberger.tvheadend.sdk.core.DvrConfiguration
import at.bernhardberger.tvheadend.sdk.core.DvrConfigurationsState
import at.bernhardberger.tvheadend.sdk.core.DvrCutpoint
import at.bernhardberger.tvheadend.sdk.core.DvrCutpointsResult
import at.bernhardberger.tvheadend.sdk.core.DvrDiskSpace
import at.bernhardberger.tvheadend.sdk.core.DvrDiskSpaceState
import at.bernhardberger.tvheadend.sdk.core.DvrEntryUpdate
import at.bernhardberger.tvheadend.sdk.core.DvrEntryState
import at.bernhardberger.tvheadend.sdk.core.EpgCoveragePolicy
import at.bernhardberger.tvheadend.sdk.core.SessionRegistry
import at.bernhardberger.tvheadend.sdk.core.TvheadendSession
import at.bernhardberger.tvheadend.sdk.core.DvrMutationResult
import at.bernhardberger.tvheadend.sdk.core.DvrPlaybackProgress
import at.bernhardberger.tvheadend.sdk.core.DvrProgressResult
import at.bernhardberger.tvheadend.sdk.core.DvrRepositoryState
import at.bernhardberger.tvheadend.sdk.core.DvrSnapshot
import at.bernhardberger.tvheadend.sdk.core.DvrSchedule
import at.bernhardberger.tvheadend.sdk.core.DvrScheduleRequest
import at.bernhardberger.tvheadend.sdk.core.EpgCoverageAcquisitionResult
import at.bernhardberger.tvheadend.sdk.core.EpgRepositoryState
import at.bernhardberger.tvheadend.sdk.core.EpgSnapshot
import at.bernhardberger.tvheadend.sdk.core.PlaybackBindingResult
import at.bernhardberger.tvheadend.sdk.core.RecordingProgressCapability
import at.bernhardberger.tvheadend.sdk.core.ServerAuthentication
import at.bernhardberger.tvheadend.sdk.core.ServerCapabilities
import at.bernhardberger.tvheadend.sdk.core.ServerProfile
import at.bernhardberger.tvheadend.sdk.core.SessionCommandResult
import at.bernhardberger.tvheadend.sdk.core.SessionFailure
import at.bernhardberger.tvheadend.sdk.core.SessionRecoveryDisposition
import at.bernhardberger.tvheadend.sdk.core.SessionState
import at.bernhardberger.tvheadend.sdk.core.TimerecRuleCreate
import at.bernhardberger.tvheadend.sdk.core.TimerecRuleId
import at.bernhardberger.tvheadend.sdk.core.TimerecRuleUpdate
import at.bernhardberger.tvheadend.sdk.core.ChannelId as SdkChannelId
import at.bernhardberger.tvheadend.sdk.core.gateway.ChannelId
import at.bernhardberger.tvheadend.sdk.core.gateway.DvrEntryId
import at.bernhardberger.tvheadend.sdk.core.gateway.EventId
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayConnectResult
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayChannelMetadata
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayConnection
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayConnectionFailure
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayConnectionFailureEvent
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayDvrEntry
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayEpgEvent
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayEpgQueryEvent
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayGeneration
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayRecordingFile
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayResult
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayServerFacts
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayState
import at.bernhardberger.tvheadend.sdk.core.gateway.MetadataEvent
import at.bernhardberger.tvheadend.sdk.core.gateway.ProtocolGateway
import at.bernhardberger.tvheadend.sdk.core.gateway.ServerConfiguration
import at.bernhardberger.tvheadend.sdk.playback.StreamIndex
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionConfirmation
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionChannelId
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionEvent
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionEventConsumer
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionId
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionInfrastructureApi
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionOpenResult
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionOperationResult
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionOptions
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionSeekTarget
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionStream
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionStreamType
import at.bernhardberger.tvheadend.sdk.playback.TvheadendFailure
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlin.time.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

@OptIn(ExperimentalCoroutinesApi::class)
internal class ConnectionOwnerTest {
    /** Artwork root for cache policies, so a regression can never write into the source tree. */
    @TempDir
    lateinit var cacheRoot: File

    @Test
    fun `fake failure latch retains first result before subscribers and isolates generations`() = runTest {
        val gateway = FakeProtocolGateway()
        val first = GatewayGeneration()
        val second = GatewayGeneration()
        gateway.emitFailure(GatewayConnectionFailureEvent(GatewayConnectionFailure.AUTHENTICATION_REJECTED, first))
        gateway.emitFailure(GatewayConnectionFailureEvent(GatewayConnectionFailure.TRANSPORT_UNAVAILABLE, first))
        val other = backgroundScope.async { gateway.awaitConnectionFailure(second) }
        runCurrent()
        assertFalse(other.isCompleted)
        assertEquals(GatewayConnectionFailure.AUTHENTICATION_REJECTED, gateway.awaitConnectionFailure(first))
        assertEquals(GatewayConnectionFailure.AUTHENTICATION_REJECTED, gateway.awaitConnectionFailure(first))
        gateway.emitFailure(GatewayConnectionFailureEvent(GatewayConnectionFailure.NETWORK_UNAVAILABLE, second))
        assertEquals(GatewayConnectionFailure.NETWORK_UNAVAILABLE, other.await())
    }

    @Test
    fun `session title only update resolves observed scheduled config through production wiring`() = runTest {
        withContext(Dispatchers.Default) {
            val generation = GatewayGeneration()
            val configId = DvrConfigId("current")
            val entry = GatewayDvrEntry(id = DvrEntryId(7), state = DvrEntryState.SCHEDULED, configId = configId)
            val gateway = FakeProtocolGateway().apply {
                defaultConnectResult = connected(generation, dvrAccess = true)
                enableBehavior = {
                    emitMetadata(MetadataEvent.DvrEntryAdded(generation, entry))
                    emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
                    GatewayResult.Ok(Unit)
                }
            }
            var lookups = 0
            gateway.dvrConfigsBehavior = {
                assertSame(generation, it)
                lookups++
                GatewayResult.Ok(listOf(DvrConfiguration(configId, "current name", "")))
            }
            val sentNames = mutableListOf<String?>()
            gateway.updateDvrBehavior = { commandGeneration, id, update, configName ->
                assertSame(generation, commandGeneration)
                assertEquals(entry.id, id)
                assertEquals(null, update.configId)
                assertEquals("edited", update.title)
                sentNames += configName
                gateway.emitMetadata(MetadataEvent.DvrEntryUpdated(generation,
                    GatewayDvrEntry(id = id, state = DvrEntryState.SCHEDULED, configId = configId, title = update.title)))
                GatewayResult.Ok(Unit)
            }
            val session: TvheadendSession = SessionRegistry.createOwner(
                EpgCoveragePolicy.create(),
                elapsedTimeSource = TimeSource.Monotonic,
                gatewayFactory = { _, _ -> gateway },
                childrenFactory = { _, _, _ -> RecordingSessionChildren(mutableListOf()) },
            )
            try {
                session.connect(ServerProfile("server"))
                val ready = withTimeout(5.seconds) {
                    session.observation.first { it.currentSession != null }
                }
                val result = withTimeout(5.seconds) {
                    session.dvrRepository.updateEntry(requireNotNull(ready.currentSession), entry.id, DvrEntryUpdate(title = "edited"))
                }
                assertTrue(result is DvrMutationResult.Confirmed)
                assertEquals(1, lookups)
                assertEquals(1, sentNames.size)
                assertTrue(sentNames.single() == "current name", "Session must preserve the observed config by name")
            } finally {
                session.shutdown()
            }
        }
    }

    @Test
    fun `successful initial sync with no channels still reaches ready`() = runTest {
        val generation = GatewayGeneration()
        val gateway = FakeProtocolGateway().apply { defaultConnectResult = connected(generation) }
        val owner = owner(gateway)
        try {
            owner.connect(ServerProfile("server"))
            runCurrent()
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
            assertTrue(owner.observation.value.sessionState is SessionState.Ready)
            assertTrue(owner.currentCatalog().channels.isEmpty())
            advanceTimeBy(60.seconds)
            runCurrent()
            assertEquals(1, gateway.connectCalls)
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `DVR ranking uses normalized account and replaces it on profile switch`() = runTest {
        val gateway = FakeProtocolGateway()
        val owner = owner(gateway)
        val profiles = listOf(
            ServerProfile("test-server", authentication = ServerAuthentication.Password(" test-account ", "test-password")),
            ServerProfile("test-server"),
        )
        for ((index, profile) in profiles.withIndex()) {
            val generation = GatewayGeneration()
            gateway.connectResults += connected(generation)
            owner.connect(profile)
            runCurrent()
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(1)))
            gateway.emitMetadata(MetadataEvent.EventAdded(generation, epgMetadata(1, 1)))
            gateway.emitMetadata(MetadataEvent.DvrEntryAdded(generation, GatewayDvrEntry(
                DvrEntryId(1), eventId = EventId(1), owner = "test-account",
                state = at.bernhardberger.tvheadend.sdk.core.DvrEntryState.SCHEDULED,
            )))
            gateway.emitMetadata(MetadataEvent.DvrEntryAdded(generation, GatewayDvrEntry(
                DvrEntryId(2), eventId = EventId(1), owner = "other-account",
                state = at.bernhardberger.tvheadend.sdk.core.DvrEntryState.RECORDING,
            )))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
            val observed = owner.observation.value
            val eventId = at.bernhardberger.tvheadend.sdk.core.EventId(1)
            assertEquals((index + 1).toLong(), observed.dvrEntryForEvent(eventId)?.id?.value)
            owner.disconnect()
            assertEquals((index + 1).toLong(), owner.observation.value.dvrEntryForEvent(eventId)?.id?.value)
            // Already published observations retain their original ranking account.
            assertEquals((index + 1).toLong(), observed.dvrEntryForEvent(eventId)?.id?.value)
        }
        owner.shutdown()
    }

    @Test
    fun `direct account switch resets DVR ranking while old observations and same profile reconnect retain it`() = runTest {
        val gateway = FakeProtocolGateway()
        val owner = owner(gateway)
        val firstProfile = ServerProfile(
            "test-server", authentication = ServerAuthentication.Password("account-a", "test-password"),
        )
        val secondProfile = ServerProfile(
            "test-server", authentication = ServerAuthentication.Password("account-b", "test-password"),
        )
        val eventId = at.bernhardberger.tvheadend.sdk.core.EventId(1)
        val observations = listOf(firstProfile, secondProfile).map { profile ->
            val generation = GatewayGeneration()
            gateway.connectResults += connected(generation)
            assertEquals(SessionCommandResult.STARTED, owner.connect(profile))
            runCurrent()
            assertEquals(SessionState.Synchronizing, owner.observation.value.sessionState)
            assertNull(owner.observation.value.dvrEntryForEvent(eventId))
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(1)))
            gateway.emitMetadata(MetadataEvent.EventAdded(generation, epgMetadata(1, 1)))
            for ((index, account) in listOf("account-a", "account-b").withIndex()) {
                gateway.emitMetadata(MetadataEvent.DvrEntryAdded(generation, GatewayDvrEntry(
                    DvrEntryId((index + 1).toLong()), eventId = EventId(1), owner = account,
                    state = at.bernhardberger.tvheadend.sdk.core.DvrEntryState.SCHEDULED,
                )))
            }
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
            owner.observation.value.also {
                assertTrue(it.sessionState is SessionState.Ready)
                assertEquals(if (profile === firstProfile) 1L else 2L, it.dvrEntryForEvent(eventId)?.id?.value)
            }
        }
        // Equal DVR snapshots must still use each observation's captured account after a direct switch.
        assertEquals(observations[0].dvrState, observations[1].dvrState)
        assertEquals(1L, observations[0].dvrEntryForEvent(eventId)?.id?.value)
        assertEquals(2L, owner.observation.value.dvrEntryForEvent(eventId)?.id?.value)

        owner.disconnect()
        gateway.connectResults += connected(GatewayGeneration())
        assertEquals(SessionCommandResult.STARTED, owner.connect(secondProfile))
        runCurrent()
        assertEquals(SessionState.Synchronizing, owner.observation.value.sessionState)
        assertNull(owner.observation.value.currentSession)
        assertEquals(2L, owner.observation.value.dvrEntryForEvent(eventId)?.id?.value)
        assertEquals(1L, observations[0].dvrEntryForEvent(eventId)?.id?.value)
        owner.shutdown()
    }

    @Test
    fun `construction is idle and readiness waits for the SDK metadata fence`() = runTest {
        val order = mutableListOf<String>()
        val gateway = FakeProtocolGateway(order)
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation, streaming = true, dvrAccess = false)
        val metadata = PhaseOneSessionMetadata()
        val owner = owner(
            gateway = gateway,
            children = RecordingSessionChildren(order),
            metadata = metadata,
        )

        assertEquals(SessionState.Disconnected, owner.observation.value.sessionState)
        assertSame(metadata.observation, owner.observation)
        assertSame(metadata.epgRepository, owner.epgRepository)
        assertSame(metadata.dvrRepository, owner.dvrRepository)
        assertEquals(ChannelRepositoryState.Empty, metadata.channelsAndTags.value)
        assertEquals(EpgRepositoryState.Empty, owner.observation.value.epgState)
        assertEquals(DvrRepositoryState.Empty, owner.observation.value.dvrState)
        assertTrue(order.isEmpty(), "Construction must not launch lifecycle work")

        assertEquals(SessionCommandResult.STARTED, owner.connect(ServerProfile(" server ")))
        runCurrent()

        assertEquals(SessionState.Synchronizing, owner.observation.value.sessionState)
        assertEquals(
            listOf(
                "connect",
                "failures.collect",
                "generation.bind",
                "metadata.collect",
                "admission.start",
                "enable",
            ),
            order,
        )
        assertTrue("admission.start" in order, "Live admission did not start before metadata sync")
        assertTrue(metadata.channelsAndTags.value is ChannelRepositoryState.Synchronizing)
        assertTrue(owner.observation.value.epgState is EpgRepositoryState.Synchronizing)
        assertTrue(owner.observation.value.dvrState is DvrRepositoryState.Synchronizing)

        gateway.emitMetadata(
            MetadataEvent.ChannelAdded(generation, channelMetadata(id = 1)),
        )
        gateway.emitMetadata(
            MetadataEvent.DvrEntryAdded(generation, dvrMetadata(id = 8)),
        )
        assertTrue(metadata.channelsAndTags.value is ChannelRepositoryState.Synchronizing)

        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
        runCurrent()

        assertEquals(
            SessionState.Ready(
                ServerCapabilities.create(
                    streaming = CapabilityAccess.ALLOWED,
                    dvrWrite = CapabilityAccess.DENIED,
                ),
            ),
            owner.observation.value.sessionState,
        )
        assertTrue(metadata.channelsAndTags.value is ChannelRepositoryState.Current)
        assertTrue(owner.observation.value.epgState is EpgRepositoryState.Current)
        assertTrue(owner.observation.value.dvrState is DvrRepositoryState.Current)
        assertTrue(
            owner.observation.value.dvrConfigurationsState is DvrConfigurationsState.Synchronizing,
        )
        assertTrue(owner.observation.value.dvrDiskSpaceState is DvrDiskSpaceState.Synchronizing)
        assertEquals(listOf(1L), owner.currentCatalog().channels.map { it.id.value })
        assertEquals(listOf(8L), owner.currentDvrSnapshot().entries.map { it.id.value })
        assertEquals(
            listOf(
                "connect",
                "failures.collect",
                "generation.bind",
                "metadata.collect",
                "admission.start",
                "enable",
                "background.prepare",
                "background.start",
            ),
            order,
        )
        owner.shutdown()
    }

    @Test
    fun `artwork survives owner restart without gateway traffic and isolates profile switches`(
        @org.junit.jupiter.api.io.TempDir root: File,
    ) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        fun create(gateway: FakeProtocolGateway): ConnectionOwner {
            val metadata = PhaseOneSessionMetadata()
            return owner(
                gateway = gateway,
                metadata = metadata,
                children = PlaybackSessionChildren(gateway, metadata, dispatcher, Clock.System),
                cacheRuntime = MetadataCacheRuntime(
                    at.bernhardberger.tvheadend.sdk.core.cache.FileMetadataCacheStore(root),
                    MetadataCachePolicy.create(root), dispatcher, Clock.System,
                ),
            )
        }
        suspend fun ready(owner: ConnectionOwner, gateway: FakeProtocolGateway, profile: ServerProfile) {
            val generation = GatewayGeneration()
            gateway.connectResults += connected(generation)
            owner.connect(profile)
            runCurrent()
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
        }
        val id = at.bernhardberger.tvheadend.sdk.core.ArtworkId(1)
        val firstGateway = FakeProtocolGateway()
        val first = create(firstGateway)
        ready(first, firstGateway, ServerProfile("fixture"))
        val firstProof = requireNotNull(first.observation.value.currentSession)
        val firstKey = requireNotNull(first.artwork.cacheKey(firstProof, id))
        assertTrue(first.artwork.loadArtwork(firstProof, id) is at.bernhardberger.tvheadend.sdk.core.ArtworkLoadResult.Available)
        assertEquals(1, firstGateway.artworkCalls)
        first.shutdown()

        val nextGateway = FakeProtocolGateway()
        val next = create(nextGateway)
        ready(next, nextGateway, ServerProfile("fixture"))
        val nextProof = requireNotNull(next.observation.value.currentSession)
        assertEquals(firstKey, next.artwork.cacheKey(nextProof, id))
        assertTrue(next.artwork.loadArtwork(nextProof, id) is at.bernhardberger.tvheadend.sdk.core.ArtworkLoadResult.Available)
        assertEquals(0, nextGateway.artworkCalls)
        ready(next, nextGateway, ServerProfile("other"))
        val otherProof = requireNotNull(next.observation.value.currentSession)
        assertTrue(firstKey != next.artwork.cacheKey(otherProof, id), "Different profiles must not share keys")
        assertNull(next.artwork.cacheKey(nextProof, id))
        assertTrue(next.artwork.loadArtwork(nextProof, id) is at.bernhardberger.tvheadend.sdk.core.ArtworkLoadResult.Unavailable)
        assertTrue(next.artwork.loadArtwork(otherProof, id) is at.bernhardberger.tvheadend.sdk.core.ArtworkLoadResult.Available)
        assertEquals(1, nextGateway.artworkCalls)
        next.shutdown()
    }

    @Test
    fun `cached artwork is disk only and bound to its profile in every session state`(
        @org.junit.jupiter.api.io.TempDir root: File,
    ) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val gateway = FakeProtocolGateway()
        val metadata = PhaseOneSessionMetadata()
        val owner = owner(
            gateway = gateway,
            metadata = metadata,
            children = PlaybackSessionChildren(gateway, metadata, dispatcher, Clock.System),
            cacheRuntime = MetadataCacheRuntime(
                at.bernhardberger.tvheadend.sdk.core.cache.FileMetadataCacheStore(root),
                MetadataCachePolicy.create(root), dispatcher, Clock.System,
            ),
        )
        val id = ArtworkId(1)
        val first = ServerProfile("fixture")
        val second = ServerProfile("other")
        val now = Clock.System.now()
        FileArtworkCacheStore(root).apply {
            store(first.cacheNamespace(), id, byteArrayOf(1), now, now - 1.days, Long.MAX_VALUE)
            store(second.cacheNamespace(), id, byteArrayOf(2), now, now - 1.days, Long.MAX_VALUE)
        }
        suspend fun bytes(reference: CachedArtworkReference): ByteArray? =
            (owner.artwork.loadCachedArtwork(reference) as? ArtworkLoadResult.Available)?.content?.openStream()?.readBytes()
        suspend fun failure(reference: CachedArtworkReference): TvheadendFailure? =
            (owner.artwork.loadCachedArtwork(reference) as? ArtworkLoadResult.Unavailable)?.failure

        assertNull(owner.artwork.cachedArtwork(owner.observation.value, id), "No active profile")
        owner.connect(first)
        runCurrent()
        assertTrue(owner.observation.value.sessionState is SessionState.Unavailable)
        val observedA = owner.observation.value
        val reference = requireNotNull(owner.artwork.cachedArtwork(observedA, id))
        assertArrayEquals(byteArrayOf(1), bytes(reference))
        assertEquals(TvheadendFailure.NOT_READY, failure(requireNotNull(owner.artwork.cachedArtwork(observedA, ArtworkId(2)))))
        assertEquals("CachedArtworkReference(<redacted>)", reference.toString())

        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation)
        assertEquals(SessionCommandResult.STARTED, owner.retry())
        runCurrent()
        assertTrue(owner.observation.value.sessionState is SessionState.Synchronizing)
        assertEquals(reference, owner.artwork.cachedArtwork(observedA, id), "Same-profile retry keeps the identity")
        assertEquals(reference, owner.artwork.cachedArtwork(owner.observation.value, id))
        assertArrayEquals(byteArrayOf(1), bytes(reference))
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
        runCurrent()
        val readyA = owner.observation.value
        val proof = requireNotNull(readyA.currentSession)
        assertEquals(owner.artwork.cacheKey(proof, id), reference.cacheKey)

        gateway.connectResults += connected(GatewayGeneration())
        owner.connect(second)
        runCurrent()
        // Both profiles saved bytes for the same server-scoped id: A's models never resolve B's.
        assertNull(owner.artwork.cachedArtwork(observedA, id), "Profile A ids never map to profile B")
        assertNull(owner.artwork.cachedArtwork(readyA, id), "Profile A ids never map to profile B")
        assertEquals(TvheadendFailure.OBSERVATION_EXPIRED, failure(reference), "Profile A never reads under B")
        val observedB = owner.observation.value
        val switched = requireNotNull(owner.artwork.cachedArtwork(observedB, id))
        assertNotEquals(reference, switched)
        assertNotEquals(reference.cacheKey, switched.cacheKey)
        assertArrayEquals(byteArrayOf(2), bytes(switched))
        owner.connect(first)
        runCurrent()
        assertEquals(reference, owner.artwork.cachedArtwork(readyA, id), "A observations resolve once A is active")
        assertNull(owner.artwork.cachedArtwork(observedB, id))
        assertArrayEquals(byteArrayOf(1), bytes(reference), "A reference reads again once A is active")
        assertEquals(TvheadendFailure.OBSERVATION_EXPIRED, failure(switched))
        owner.connect(second)
        runCurrent()

        owner.cache.clear()
        assertEquals(TvheadendFailure.NOT_READY, failure(switched))
        owner.disconnect()
        assertNull(owner.artwork.cachedArtwork(owner.observation.value, id))
        assertNull(owner.artwork.cachedArtwork(observedB, id))
        assertEquals(TvheadendFailure.OBSERVATION_EXPIRED, failure(switched))
        assertEquals(0, gateway.artworkCalls)
        owner.shutdown()

        val uncached = owner(FakeProtocolGateway())
        uncached.connect(first)
        runCurrent()
        assertNull(uncached.artwork.cachedArtwork(uncached.observation.value, id), "No cache policy")
        assertEquals(
            TvheadendFailure.OBSERVATION_EXPIRED,
            (uncached.artwork.loadCachedArtwork(reference) as ArtworkLoadResult.Unavailable).failure,
        )
        var cancellation: Throwable? = null
        launch(start = CoroutineStart.UNDISPATCHED) {
            kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]!!.cancel()
            cancellation = runCatching { uncached.artwork.loadCachedArtwork(reference) }.exceptionOrNull()
        }.join()
        uncached.shutdown()
        assertTrue(cancellation is CancellationException)
    }

    @Test
    fun `observations never pair one profile's data with another profile's identity`() = runTest {
        val gateway = FakeProtocolGateway()
        val owner = owner(gateway)
        val first = ServerProfile("fixture")
        val second = ServerProfile("other")
        val observed = mutableListOf<at.bernhardberger.tvheadend.sdk.core.SessionObservation>()
        backgroundScope.launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) {
            owner.observation.collect(observed::add)
        }
        for ((index, profile) in listOf(first, second, first).withIndex()) {
            val generation = GatewayGeneration()
            gateway.connectResults += connected(generation)
            owner.connect(profile)
            runCurrent()
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(if (index == 1) 2 else 1)))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
            assertEquals(profile.cacheNamespace(), owner.observation.value.profileIdentity)
            if (index == 0) {
                // A same-profile reconnect retains both the snapshot and its identity.
                gateway.emitFailure(GatewayConnectionFailureEvent(GatewayConnectionFailure.TRANSPORT_UNAVAILABLE, generation))
                runCurrent()
                assertTrue(owner.observation.value.sessionState !is SessionState.Ready)
                assertNotNull(owner.observation.value.channel(SdkChannelId(1)))
                assertEquals(first.cacheNamespace(), owner.observation.value.profileIdentity)
            }
        }
        owner.shutdown()

        val identities = observed.map { observation ->
            observation.profileIdentity to observation.channelCatalogForDisplay?.channels.orEmpty().map { it.id.value }
        }
        assertTrue(identities.any { (identity, channels) -> identity == second.cacheNamespace() && channels == listOf(2L) })
        identities.forEach { (identity, channels) ->
            if (1L in channels) assertEquals(first.cacheNamespace(), identity, "Profile A data carries A identity")
            if (2L in channels) assertEquals(second.cacheNamespace(), identity, "Profile B data carries B identity")
        }
        assertNull(owner.observation.value.profileIdentity, "Shutdown clears the identity with the data")
    }

    @Test
    fun `restored cache seeds carry their profile identity through disconnect and switches`(
        @org.junit.jupiter.api.io.TempDir root: File,
    ) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = GatedMetadataCacheStore(at.bernhardberger.tvheadend.sdk.core.cache.FileMetadataCacheStore(root))
        val gateway = FakeProtocolGateway()
        val metadata = PhaseOneSessionMetadata()
        val owner = owner(
            gateway = gateway,
            metadata = metadata,
            children = PlaybackSessionChildren(gateway, metadata, dispatcher, Clock.System),
            cacheRuntime = MetadataCacheRuntime(store, MetadataCachePolicy.create(root), dispatcher, Clock.System),
        )
        val id = ArtworkId(1)
        val first = ServerProfile("fixture")
        val second = ServerProfile("other")
        val now = Clock.System.now()
        // Both profiles saved a catalog and bytes for the same server-scoped artwork id.
        for ((profile, channel) in listOf(first to 11L, second to 22L)) {
            store.storeCatalog(
                profile.cacheNamespace(),
                CachedCatalog(ChannelCatalog.create(channels = listOf(Channel.create(SdkChannelId(channel), "Cached")))),
                now,
            )
        }
        FileArtworkCacheStore(root).apply {
            store(first.cacheNamespace(), id, byteArrayOf(1), now, now - 1.days, Long.MAX_VALUE)
            store(second.cacheNamespace(), id, byteArrayOf(2), now, now - 1.days, Long.MAX_VALUE)
        }
        val observed = mutableListOf<at.bernhardberger.tvheadend.sdk.core.SessionObservation>()
        backgroundScope.launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) {
            owner.observation.collect(observed::add)
        }
        fun channels(observation: at.bernhardberger.tvheadend.sdk.core.SessionObservation): List<Long> =
            observation.channelCatalogForDisplay?.channels.orEmpty().map { it.id.value }
        suspend fun bytes(reference: CachedArtworkReference): ByteArray? =
            (owner.artwork.loadCachedArtwork(reference) as? ArtworkLoadResult.Available)?.content?.openStream()?.readBytes()
        // Returns the observation published while synchronizing, which carries the restored seed.
        suspend fun syncLive(profile: ServerProfile, channel: Long): at.bernhardberger.tvheadend.sdk.core.SessionObservation {
            val generation = GatewayGeneration()
            gateway.connectResults += connected(generation)
            owner.connect(profile)
            runCurrent()
            val seeded = owner.observation.value
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(channel)))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
            return seeded
        }

        try {
            // Restore finishing after Ready keeps A's identity with A's data.
            val lateA = CompletableDeferred<Unit>().also { store.gates[first.cacheNamespace()] = it }
            syncLive(first, 1)
            assertTrue(owner.observation.value.sessionState is SessionState.Ready)
            lateA.complete(Unit)
            runCurrent()
            val readyA = owner.observation.value
            assertEquals(first.cacheNamespace(), readyA.profileIdentity)
            val reference = requireNotNull(owner.artwork.cachedArtwork(readyA, id))
            assertArrayEquals(byteArrayOf(1), bytes(reference))

            // Disconnect retains A; connecting B takes the explicit clear path and restores B's seed.
            owner.disconnect()
            runCurrent()
            assertEquals(first.cacheNamespace(), owner.observation.value.profileIdentity)
            gateway.connectResults += connected(GatewayGeneration())
            owner.connect(second)
            runCurrent()
            val seededB = owner.observation.value
            assertEquals(listOf(22L), channels(seededB), "B's cache seed is published")
            assertEquals(second.cacheNamespace(), seededB.profileIdentity)
            assertNull(owner.artwork.cachedArtwork(readyA, id), "Profile A ids never map to profile B")
            assertEquals(TvheadendFailure.OBSERVATION_EXPIRED, (owner.artwork.loadCachedArtwork(reference) as ArtworkLoadResult.Unavailable).failure)
            assertArrayEquals(byteArrayOf(2), bytes(requireNotNull(owner.artwork.cachedArtwork(seededB, id))))

            // Direct switches with a cache: B -> A seeds A's persisted catalog, A -> B seeds B's.
            val seededA = syncLive(first, 1)
            assertEquals(listOf(1L), channels(seededA), "A's persisted live catalog is restored")
            assertEquals(first.cacheNamespace(), seededA.profileIdentity)
            assertNull(owner.artwork.cachedArtwork(seededB, id))
            val reseededB = syncLive(second, 2)
            assertTrue(channels(reseededB).isNotEmpty(), "B's cache seed is published")
            assertEquals(second.cacheNamespace(), reseededB.profileIdentity)
            assertNull(owner.artwork.cachedArtwork(seededA, id), "A's seed never maps to profile B")
            assertNull(owner.artwork.cachedArtwork(readyA, id))

            // A's disk read finishing while the switch to B joins it never publishes A's seed under B.
            val pendingA = CompletableDeferred<Unit>().also { store.gates[first.cacheNamespace()] = it }
            gateway.connectResults += connected(GatewayGeneration())
            owner.connect(first)
            runCurrent()
            val generation = GatewayGeneration()
            gateway.connectResults += connected(generation)
            val switching = async { owner.connect(second) }
            runCurrent()
            assertFalse(switching.isCompleted, "The switch joins the in-flight restore")
            pendingA.complete(Unit)
            runCurrent()
            switching.await()
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(2)))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
            assertEquals(second.cacheNamespace(), owner.observation.value.profileIdentity)
            assertEquals(listOf(2L), channels(owner.observation.value))
        } finally {
            store.gates.values.forEach { it.complete(Unit) }
            owner.shutdown()
        }

        assertTrue(observed.any { it.profileIdentity == second.cacheNamespace() && 22L in channels(it) })
        observed.forEach { observation ->
            val ids = channels(observation)
            if (ids.any { it == 1L || it == 11L }) {
                assertEquals(first.cacheNamespace(), observation.profileIdentity, "Profile A data carries A identity")
            }
            if (ids.any { it == 2L || it == 22L }) {
                assertEquals(second.cacheNamespace(), observation.profileIdentity, "Profile B data carries B identity")
            }
        }
    }

    @Test
    fun `a profile switch racing a cached artwork read returns no bytes`(
        @org.junit.jupiter.api.io.TempDir root: File,
    ) = runTest {
        val owner = owner(
            FakeProtocolGateway(),
            cacheRuntime = MetadataCacheRuntime(
                at.bernhardberger.tvheadend.sdk.core.cache.FileMetadataCacheStore(root),
                MetadataCachePolicy.create(root), StandardTestDispatcher(testScheduler), Clock.System,
            ),
        )
        val id = ArtworkId(1)
        val first = ServerProfile("fixture")
        val now = Clock.System.now()
        FileArtworkCacheStore(root).store(first.cacheNamespace(), id, byteArrayOf(1), now, now - 1.days, Long.MAX_VALUE)
        owner.connect(first)
        runCurrent()
        val reference = requireNotNull(owner.artwork.cachedArtwork(owner.observation.value, id))
        // Passes the entry check, then suspends while dispatching the read to the IO dispatcher.
        val pending = async(start = CoroutineStart.UNDISPATCHED) { owner.artwork.loadCachedArtwork(reference) }
        owner.connect(ServerProfile("other"))
        assertEquals(
            TvheadendFailure.CONNECTION_CHANGED,
            (pending.await() as ArtworkLoadResult.Unavailable).failure,
        )
        owner.shutdown()
    }

    @Test
    fun `a cached catalog is browsable during synchronization and persisted after sync`() = runTest {
        val gateway = FakeProtocolGateway(mutableListOf())
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation, streaming = true, dvrAccess = false)
        val cachedCatalog = ChannelCatalog.create(
            channels = listOf(Channel.create(id = SdkChannelId(9), name = "Cached")),
        )
        val store = InMemoryMetadataCacheStore(catalog = cachedCatalog, epg = EpgSnapshot.create())
        val cacheRuntime = MetadataCacheRuntime(
            store = store,
            policy = MetadataCachePolicy.create(cacheRoot),
            ioDispatcher = StandardTestDispatcher(testScheduler),
            clock = object : Clock {
                override fun now(): Instant = Instant.fromEpochMilliseconds(testScheduler.currentTime)
            },
        )
        val metadata = PhaseOneSessionMetadata()
        val owner = owner(gateway = gateway, metadata = metadata, cacheRuntime = cacheRuntime)
        assertSame(cacheRuntime, owner.cache)

        assertEquals(SessionCommandResult.STARTED, owner.connect(ServerProfile("server")))
        runCurrent()

        assertEquals(SessionState.Synchronizing, owner.observation.value.sessionState)
        val synchronizing = metadata.channelsAndTags.value as ChannelRepositoryState.Synchronizing
        assertSame(cachedCatalog, synchronizing.staleCatalog)
        assertTrue(store.writes.isEmpty(), "Nothing is persisted before the first synchronisation")

        gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(id = 1)))
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
        runCurrent()

        assertEquals(listOf(1L), owner.currentCatalog().channels.map { it.id.value })
        assertSame(owner.currentCatalog(), store.catalog)
        advanceTimeBy(60.seconds)
        runCurrent()
        assertSame(owner.currentEpgSnapshot(), store.epg)

        owner.cache.clear()
        runCurrent()
        assertTrue(store.cleared, "Clear must reach the store")
        assertSame(owner.currentCatalog(), store.catalog)

        owner.shutdown()
    }

    @Test
    fun `retained guide skips cache decoding on reconnect and explicit retry`() = runTest {
        val gateway = FakeProtocolGateway()
        val first = GatewayGeneration()
        val second = GatewayGeneration()
        gateway.connectResults += connected(first)
        gateway.connectResults += failed(GatewayConnectionFailure.SERVER_UNREACHABLE)
        gateway.connectResults += connected(second)
        gateway.connectResults += connected(GatewayGeneration())
        val store = InMemoryMetadataCacheStore(null, null)
        val runtime = MetadataCacheRuntime(store, MetadataCachePolicy.create(cacheRoot),
            StandardTestDispatcher(testScheduler), Clock.System)
        val owner = owner(gateway, cacheRuntime = runtime)
        try {
            owner.connect(ServerProfile("first"))
            runCurrent()
            assertEquals(1, store.epgLoads)
            gateway.emitMetadata(MetadataEvent.ChannelAdded(first, channelMetadata(id = 1)))
            gateway.emitMetadata(MetadataEvent.EventAdded(first, epgMetadata(1, 1)))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(first))
            runCurrent()
            val retained = owner.currentEpgSnapshot()

            owner.disconnect()
            owner.connect(ServerProfile("first"))
            runCurrent()
            assertSame(retained, owner.observedEpgSnapshot())
            assertEquals(1, store.epgLoads, "Retained reconnect must not decode a discarded guide")
            assertEquals(SessionCommandResult.STARTED, owner.retry())
            runCurrent()
            assertSame(retained, owner.observedEpgSnapshot())
            assertEquals(1, store.epgLoads, "Explicit retry must not decode a discarded guide")
            gateway.emitMetadata(MetadataEvent.ChannelAdded(second, channelMetadata(id = 2)))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(second))
            runCurrent()
            advanceTimeBy(61.seconds)
            runCurrent()
            assertSame(owner.currentEpgSnapshot(), store.epg, "Persistence must resume after retry")

            owner.connect(ServerProfile("different"))
            runCurrent()
            assertEquals(2, store.epgLoads, "A different profile still restores its own cache")
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `catalog is visible before EPG decoding both before bind and during sync`() = runTest {
        for (bound in listOf(false, true)) {
            val authenticate = CompletableDeferred<Unit>()
            val releaseEpg = CompletableDeferred<Unit>()
            val generation = GatewayGeneration()
            val gateway = FakeProtocolGateway().apply {
                connectBehavior = { if (!bound) authenticate.await(); connected(generation) }
            }
            val catalog = ChannelCatalog.create(channels = listOf(Channel.create(SdkChannelId(9), "Cached")))
            val epg = EpgSnapshot.create()
            val store = InMemoryMetadataCacheStore(catalog, epg).apply { beforeEpgLoad = { releaseEpg.await() } }
            val metadata = PhaseOneSessionMetadata()
            val owner = owner(gateway, metadata = metadata, cacheRuntime = cacheRuntime(store))
            try {
                owner.connect(ServerProfile("first"))
                runCurrent()
                assertSame(catalog, owner.observation.value.channelCatalogForDisplay)
                assertNull(owner.observation.value.epgSnapshotForDisplay)
                assertEquals(bound, owner.observation.value.channelState is ChannelRepositoryState.Synchronizing)
                val catalogState = owner.observation.value.channelState
                releaseEpg.complete(Unit)
                runCurrent()
                assertSame(catalogState, owner.observation.value.channelState)
                assertSame(epg, owner.observation.value.epgSnapshotForDisplay)
                assertNull(metadata.publishedSnapshots.value)
                assertTrue(metadata.initialEpgCoverage(generation).isEmpty())
            } finally { owner.shutdown() }
        }
    }

    @Test
    fun `catalog survives absent or failed EPG restore`() = runTest {
        for (fail in listOf(false, true)) {
            val catalog = ChannelCatalog.create()
            val store = InMemoryMetadataCacheStore(catalog, null).apply {
                beforeEpgLoad = { if (fail) error("Synthetic restore failure") }
            }
            val gateway = FakeProtocolGateway().apply { connectResults += connected(GatewayGeneration()) }
            val owner = owner(gateway, cacheRuntime = cacheRuntime(store))
            try {
                owner.connect(ServerProfile("first"))
                runCurrent()
                assertSame(catalog, owner.observation.value.channelCatalogForDisplay)
                assertNull(owner.observation.value.epgSnapshotForDisplay)
            } finally { owner.shutdown() }
        }
    }

    @Test
    fun `second restore step is fenced by clear or completed live sync`() = runTest {
        for (clear in listOf(false, true)) {
            val releaseEpg = CompletableDeferred<Unit>()
            val catalog = ChannelCatalog.create()
            val store = InMemoryMetadataCacheStore(catalog, EpgSnapshot.create()).apply {
                beforeEpgLoad = { releaseEpg.await() }
            }
            val generation = GatewayGeneration()
            val gateway = FakeProtocolGateway().apply { connectResults += connected(generation) }
            val runtime = cacheRuntime(store)
            val owner = owner(gateway, cacheRuntime = runtime)
            try {
                owner.connect(ServerProfile("first"))
                runCurrent()
                assertSame(catalog, owner.observation.value.channelCatalogForDisplay)
                val clearing = if (clear) launch { runtime.clear() } else null
                if (!clear) {
                    gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(1)))
                    gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
                }
                runCurrent()
                val channels = owner.observation.value.channelState
                val epg = owner.observation.value.epgState
                releaseEpg.complete(Unit)
                runCurrent()
                clearing?.join()
                assertSame(channels, owner.observation.value.channelState)
                assertSame(epg, owner.observation.value.epgState)
            } finally { owner.shutdown() }
        }
    }

    @Test
    fun `slow restore does not delay connect and seeds only retained data during sync`() = runTest {
        val release = CompletableDeferred<Unit>()
        val catalog = ChannelCatalog.create(channels = listOf(Channel.create(SdkChannelId(9), "Cached")))
        val cachedEpg = EpgSnapshot.create()
        val store = InMemoryMetadataCacheStore(catalog, cachedEpg) { release.await() }
        val gateway = FakeProtocolGateway()
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation)
        val metadata = PhaseOneSessionMetadata()
        val owner = owner(gateway, metadata = metadata, cacheRuntime = cacheRuntime(store))
        try {
            owner.connect(ServerProfile("first"))
            runCurrent()
            assertEquals(1, gateway.connectCalls, "Connecting must not wait for cache IO")
            assertEquals(SessionState.Synchronizing, owner.observation.value.sessionState)
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(1)))
            gateway.emitMetadata(MetadataEvent.EventAdded(generation, epgMetadata(1, 1)))
            runCurrent()
            release.complete(Unit)
            runCurrent()
            assertSame(catalog, (owner.observation.value.channelState as ChannelRepositoryState.Synchronizing).staleCatalog)
            assertSame(cachedEpg, (owner.observation.value.epgState as EpgRepositoryState.Synchronizing).staleSnapshot)
            assertNull(metadata.publishedSnapshots.value, "A retained seed must not become a live publication")
            assertTrue(metadata.initialEpgCoverage(generation).isEmpty())
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation, Instant.fromEpochSeconds(100)))
            runCurrent()
            assertEquals(listOf(1L), owner.currentCatalog().channels.map { it.id.value })
            assertNotSame(cachedEpg, owner.currentEpgSnapshot())
            assertEquals(mapOf(ChannelId(1) to Instant.fromEpochSeconds(100)), metadata.initialEpgCoverage(generation))
            assertTrue(requireNotNull(metadata.publishedSnapshots.value).epgLastQueriedAt.isEmpty())
            assertSame(owner.currentCatalog(), store.catalog)
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `restore before authentication retains the pre-bind stale seed`() = runTest {
        val authenticate = CompletableDeferred<Unit>()
        val generation = GatewayGeneration()
        val gateway = FakeProtocolGateway().apply {
            connectBehavior = { authenticate.await(); connected(generation) }
        }
        val catalog = ChannelCatalog.create(channels = listOf(Channel.create(SdkChannelId(9), "Cached")))
        val store = InMemoryMetadataCacheStore(catalog, EpgSnapshot.create())
        val owner = owner(gateway, cacheRuntime = cacheRuntime(store))
        try {
            owner.connect(ServerProfile("first"))
            runCurrent()
            assertEquals(1, gateway.connectCalls)
            assertEquals(SessionState.Connecting, owner.observation.value.sessionState)
            assertSame(catalog, (owner.observation.value.channelState as ChannelRepositoryState.Stale).catalog)
            authenticate.complete(Unit)
            runCurrent()
            assertSame(catalog, (owner.observation.value.channelState as ChannelRepositoryState.Synchronizing).staleCatalog)
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `restore after initial sync is discarded but persistence starts`() = runTest {
        val release = CompletableDeferred<Unit>()
        val store = InMemoryMetadataCacheStore(ChannelCatalog.create(), EpgSnapshot.create()) { release.await() }
        val generation = GatewayGeneration()
        val gateway = FakeProtocolGateway().apply { connectResults += connected(generation) }
        val owner = owner(gateway, cacheRuntime = cacheRuntime(store))
        try {
            owner.connect(ServerProfile("first"))
            runCurrent()
            assertEquals(1, gateway.connectCalls)
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(1)))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
            val live = owner.currentCatalog()
            release.complete(Unit)
            runCurrent()
            assertSame(live, owner.currentCatalog())
            assertSame(live, store.catalog, "A rejected seed must not suppress persistence")
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `late restore from a failed attempt remains browsable during an unbound retry`() = runTest {
        val release = CompletableDeferred<Unit>()
        val retryAuthentication = CompletableDeferred<Unit>()
        val store = InMemoryMetadataCacheStore(ChannelCatalog.create(), EpgSnapshot.create()) { release.await() }
        val gateway = FakeProtocolGateway().apply {
            connectBehavior = {
                if (connectCalls == 1) failed(GatewayConnectionFailure.SERVER_UNREACHABLE)
                else { retryAuthentication.await(); connected(GatewayGeneration()) }
            }
        }
        val owner = owner(gateway, cacheRuntime = cacheRuntime(store))
        try {
            owner.connect(ServerProfile("first"))
            runCurrent()
            assertEquals(1, gateway.connectCalls)
            advanceTimeBy(2.seconds)
            runCurrent()
            assertEquals(2, gateway.connectCalls)
            release.complete(Unit)
            runCurrent()
            assertSame(store.catalog, (owner.observation.value.channelState as ChannelRepositoryState.Stale).catalog)
            assertSame(store.epg, (owner.observation.value.epgState as EpgRepositoryState.Stale).snapshot)
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `profile replacement and shutdown join a cancelled restore before retiring persistence`() = runTest {
        for (replaceProfile in listOf(true, false)) {
            val release = CompletableDeferred<Unit>()
            var restoring = false
            val store = InMemoryMetadataCacheStore(ChannelCatalog.create(), EpgSnapshot.create()) {
                restoring = true
                try { withContext(kotlinx.coroutines.NonCancellable) { release.await() } }
                finally { restoring = false }
            }
            val gateway = FakeProtocolGateway().apply { defaultConnectResult = connected(GatewayGeneration()) }
            val owner = owner(gateway, cacheRuntime = cacheRuntime(store))
            owner.connect(ServerProfile("first"))
            runCurrent()
            assertTrue(restoring)
            val retiring = launch {
                if (replaceProfile) owner.connect(ServerProfile("second")) else owner.shutdown()
            }
            runCurrent()
            assertFalse(retiring.isCompleted, "Restore must be joined before teardown completes")
            assertTrue(store.writes.isEmpty())
            store.catalog = null
            store.epg = null
            release.complete(Unit)
            retiring.join()
            runCurrent()
            assertFalse(restoring)
            if (replaceProfile) {
                assertNull((owner.observation.value.channelState as ChannelRepositoryState.Synchronizing).staleCatalog)
                assertEquals(2, gateway.connectCalls)
            } else {
                assertSame(ChannelRepositoryState.Empty, owner.observation.value.channelState)
            }
            owner.shutdown()
            assertTrue(store.writes.isEmpty(), "Retired restore must never start a stale writer")
        }
    }

    @Test
    fun `cache clear fences an in-flight restore without stopping the connection`() = runTest {
        val release = CompletableDeferred<Unit>()
        val store = InMemoryMetadataCacheStore(ChannelCatalog.create(), EpgSnapshot.create()) { release.await() }
        val generation = GatewayGeneration()
        val gateway = FakeProtocolGateway().apply { connectResults += connected(generation) }
        val owner = owner(gateway, cacheRuntime = cacheRuntime(store))
        try {
            owner.connect(ServerProfile("first"))
            runCurrent()
            val clearing = launch { owner.cache.clear() }
            runCurrent()
            release.complete(Unit)
            clearing.join()
            runCurrent()
            assertTrue(store.cleared)
            assertNull((owner.observation.value.channelState as ChannelRepositoryState.Synchronizing).staleCatalog)
            assertNull((owner.observation.value.epgState as EpgRepositoryState.Synchronizing).staleSnapshot)
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(1)))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
            assertSame(owner.currentCatalog(), store.catalog)
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `restore failure does not fail connecting or suppress persistence`() = runTest {
        val store = InMemoryMetadataCacheStore(null, null) { throw IllegalStateException("cache failure") }
        val generation = GatewayGeneration()
        val gateway = FakeProtocolGateway().apply { connectResults += connected(generation) }
        val owner = owner(gateway, cacheRuntime = cacheRuntime(store))
        try {
            owner.connect(ServerProfile("first"))
            runCurrent()
            assertEquals(1, gateway.connectCalls)
            assertEquals(SessionState.Synchronizing, owner.observation.value.sessionState)
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
            assertSame(owner.currentCatalog(), store.catalog)
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `retry preserves a cache seed even before the first successful sync`() = runTest {
        val loading = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val gateway = FakeProtocolGateway().apply {
            connectBehavior = { loading.await(); failed(GatewayConnectionFailure.SERVER_UNREACHABLE) }
        }
        val seed = EpgSnapshot.create()
        val store = InMemoryMetadataCacheStore(null, seed) { loading.complete(Unit); release.await() }
        val runtime = MetadataCacheRuntime(store, MetadataCachePolicy.create(cacheRoot),
            StandardTestDispatcher(testScheduler), Clock.System)
        val owner = owner(gateway, cacheRuntime = runtime)
        try {
            owner.connect(ServerProfile("first"))
            runCurrent()
            assertTrue(owner.observation.value.sessionState is SessionState.Unavailable)
            assertSame(EpgRepositoryState.Empty, owner.observation.value.epgState)
            release.complete(Unit)
            runCurrent()
            assertSame(seed, (owner.observation.value.epgState as EpgRepositoryState.Stale).snapshot,
                "A slow cold-start restore must remain browsable while offline")
            assertEquals(SessionCommandResult.STARTED, owner.retry())
            runCurrent()
            assertSame(seed, owner.observedEpgSnapshot())
            assertEquals(1, store.epgLoads)
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `guide restore finishing after initial sync installs and persists carryover`() = runTest {
        val releaseEpg = CompletableDeferred<Unit>()
        val base = Instant.fromEpochSeconds(1_800_000_000)
        val cached = EpgSnapshot.create(listOf(
            at.bernhardberger.tvheadend.sdk.core.EpgEvent.create(
                id = EventId(3), channelId = ChannelId(1), start = base + 8.hours, stop = base + 9.hours,
            ),
        ))
        val store = InMemoryMetadataCacheStore(null, cached).apply { beforeEpgLoad = { releaseEpg.await() } }
        val generation = GatewayGeneration()
        val gateway = FakeProtocolGateway().apply { connectResults += connected(generation) }
        val owner = owner(gateway, cacheRuntime = virtualClockCacheRuntime(store))
        try {
            owner.connect(ServerProfile("first"))
            runCurrent()
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(1)))
            gateway.emitMetadata(MetadataEvent.EventAdded(generation, GatewayEpgEvent(
                id = EventId(1), channelId = ChannelId(1), start = base, stop = base + 6.hours,
            )))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation, base + 6.hours))
            runCurrent()
            assertEquals(listOf(1L), owner.currentEpgSnapshot().events.map { it.id.value })

            releaseEpg.complete(Unit)
            runCurrent()
            assertEquals(listOf(1L, 3L), owner.currentEpgSnapshot().events.map { it.id.value })
            assertEquals(base + 6.hours, owner.currentEpgSnapshot().coverages.single().coveredTo)
            advanceTimeBy(61.seconds)
            runCurrent()
            assertEquals(listOf(1L, 3L), store.epg?.events?.map { it.id.value }, "The deferred write keeps the restored carryover")
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `a guide restore outlasting the deferred write is persisted by the first guide write`() = runTest {
        val releaseEpg = CompletableDeferred<Unit>()
        val base = Instant.fromEpochSeconds(1_800_000_000)
        val cached = EpgSnapshot.create(listOf(
            at.bernhardberger.tvheadend.sdk.core.EpgEvent.create(
                id = EventId(3), channelId = ChannelId(1), start = base + 8.hours, stop = base + 9.hours,
            ),
        ))
        val store = InMemoryMetadataCacheStore(null, cached).apply { beforeEpgLoad = { releaseEpg.await() } }
        val generation = GatewayGeneration()
        val gateway = FakeProtocolGateway().apply { connectResults += connected(generation) }
        val owner = owner(gateway, cacheRuntime = virtualClockCacheRuntime(store))
        try {
            owner.connect(ServerProfile("first"))
            runCurrent()
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(1)))
            gateway.emitMetadata(MetadataEvent.EventAdded(generation, GatewayEpgEvent(
                id = EventId(1), channelId = ChannelId(1), start = base, stop = base + 6.hours,
            )))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation, base + 6.hours))
            runCurrent()
            advanceTimeBy(61.seconds)
            runCurrent()
            assertTrue(store.epgWrites.isEmpty(), "No guide write while the restore decodes")

            releaseEpg.complete(Unit)
            runCurrent()
            assertEquals(listOf(listOf(1L, 3L)), store.epgWrites.map { (_, epg) -> epg.events.map { it.id.value } },
                "The first guide write waits for the restore and includes its carryover")
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `guide restore finishing after a failed attempt never installs carryover into the retry`() = runTest {
        val releaseEpg = CompletableDeferred<Unit>()
        val base = Instant.fromEpochSeconds(1_800_000_000)
        val cached = EpgSnapshot.create(listOf(
            at.bernhardberger.tvheadend.sdk.core.EpgEvent.create(
                id = EventId(3), channelId = ChannelId(1), start = base + 8.hours, stop = base + 9.hours,
            ),
        ))
        val store = InMemoryMetadataCacheStore(null, cached).apply { beforeEpgLoad = { releaseEpg.await() } }
        val generation = GatewayGeneration()
        val gateway = FakeProtocolGateway().apply {
            connectResults += failed(GatewayConnectionFailure.SERVER_UNREACHABLE)
            connectResults += connected(generation)
        }
        val owner = owner(gateway, cacheRuntime = cacheRuntime(store))
        try {
            owner.connect(ServerProfile("first"))
            runCurrent()
            advanceTimeBy(2.seconds)
            runCurrent()
            assertEquals(2, gateway.connectCalls)
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(1)))
            gateway.emitMetadata(MetadataEvent.EventAdded(generation, GatewayEpgEvent(
                id = EventId(1), channelId = ChannelId(1), start = base, stop = base + 6.hours,
            )))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation, base + 6.hours))
            runCurrent()
            releaseEpg.complete(Unit)
            runCurrent()
            assertEquals(listOf(1L), owner.currentEpgSnapshot().events.map { it.id.value })
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `late restore from a failed attempt cannot seed a bound retry`() = runTest {
        val release = CompletableDeferred<Unit>()
        val store = InMemoryMetadataCacheStore(ChannelCatalog.create(), EpgSnapshot.create()) { release.await() }
        val generation = GatewayGeneration()
        val gateway = FakeProtocolGateway().apply {
            connectResults += failed(GatewayConnectionFailure.SERVER_UNREACHABLE)
            connectResults += connected(generation)
        }
        val owner = owner(gateway, cacheRuntime = cacheRuntime(store))
        try {
            owner.connect(ServerProfile("first"))
            runCurrent()
            advanceTimeBy(2.seconds)
            runCurrent()
            assertEquals(2, gateway.connectCalls)
            assertEquals(SessionState.Synchronizing, owner.observation.value.sessionState)
            release.complete(Unit)
            runCurrent()
            assertNull((owner.observation.value.channelState as ChannelRepositoryState.Synchronizing).staleCatalog)
            assertNull((owner.observation.value.epgState as EpgRepositoryState.Synchronizing).staleSnapshot)
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `restore acceptance rejects stale token and wrong namespace independently of cancellation`() = runTest {
        val authenticate = CompletableDeferred<Unit>()
        val gateway = FakeProtocolGateway().apply {
            connectBehavior = {
                if (connectCalls > 1) authenticate.await()
                connected(GatewayGeneration())
            }
        }
        val runtime = cacheRuntime(InMemoryMetadataCacheStore(null, null))
        val owner = owner(gateway, cacheRuntime = runtime)
        val profile = ServerProfile("first")
        val restored = at.bernhardberger.tvheadend.sdk.core.cache.RestoredSnapshots(
            CachedCatalog(ChannelCatalog.create()), CachedEpg(EpgSnapshot.create()),
        )
        try {
            owner.connect(profile)
            runCurrent()
            val oldToken = owner.cacheRestoreAcceptance(profile.cacheNamespace())
            owner.disconnect()
            owner.connect(profile)
            runCurrent()
            assertEquals(SessionState.Connecting, owner.observation.value.sessionState)
            // No bound generation: attempt revision is deliberately not a fence here. Namespace
            // matches, and direct acceptance is not a coroutine that teardown could cancel.
            oldToken(restored)
            assertSame(ChannelRepositoryState.Empty, owner.observation.value.channelState)

            val wrongNamespace = owner.cacheRestoreAcceptance(ServerProfile("different").cacheNamespace())
            wrongNamespace(restored)
            assertSame(ChannelRepositoryState.Empty, owner.observation.value.channelState)

            val current = owner.cacheRestoreAcceptance(profile.cacheNamespace())
            current(at.bernhardberger.tvheadend.sdk.core.cache.RestoredSnapshots(
                restored.catalog, restored.epgSnapshot, isCurrent = { false },
            ))
            assertSame(ChannelRepositoryState.Empty, owner.observation.value.channelState)
            current(restored)
            assertSame(restored.catalog?.catalog, (owner.observation.value.channelState as ChannelRepositoryState.Stale).catalog)
            assertSame(restored.epgSnapshot?.snapshot, (owner.observation.value.epgState as EpgRepositoryState.Stale).snapshot)
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `clear after restore admission permits only a display seed until live publication`() = runTest {
        val authenticate = CompletableDeferred<Unit>()
        val generation = GatewayGeneration()
        val gateway = FakeProtocolGateway().apply {
            connectBehavior = { authenticate.await(); connected(generation) }
        }
        val store = InMemoryMetadataCacheStore(null, null)
        val runtime = MetadataCacheRuntime(
            store, MetadataCachePolicy.create(cacheRoot),
            kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler),
            object : Clock {
                override fun now(): Instant = Instant.fromEpochMilliseconds(testScheduler.currentTime)
            },
        )
        val owner = owner(gateway, cacheRuntime = runtime)
        val profile = ServerProfile("first")
        try {
            owner.connect(profile)
            runCurrent()
            store.catalog = ChannelCatalog.create(channels = listOf(Channel.create(SdkChannelId(9), "Cached")))
            store.epg = EpgSnapshot.create()
            val restored = runtime.restore(profile.cacheNamespace())
            val accept = owner.cacheRestoreAcceptance(profile.cacheNamespace())
            accept(at.bernhardberger.tvheadend.sdk.core.cache.RestoredSnapshots(
                restored.catalog, restored.epgSnapshot,
                isCurrent = {
                    val admitted = restored.isCurrent()
                    // Deterministically finish clear after the epoch read but before the seed
                    // mutates any state. Unconfined cache IO keeps this synchronous test bounded.
                    kotlinx.coroutines.runBlocking { runtime.clear() }
                    assertTrue(store.cleared)
                    admitted
                },
            ))
            assertSame(restored.catalog?.catalog, (owner.observation.value.channelState as ChannelRepositoryState.Stale).catalog)
            assertSame(restored.epgSnapshot?.snapshot, (owner.observation.value.epgState as EpgRepositoryState.Stale).snapshot)
            assertNull(store.catalog)
            assertNull(store.epg)
            assertTrue(store.writes.isEmpty(), "The accepted seed must never repopulate disk")

            authenticate.complete(Unit)
            runCurrent()
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(1)))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
            assertEquals(listOf(1L), store.catalog?.channels?.map { it.id.value })
            advanceTimeBy(60.seconds)
            runCurrent()
            assertSame(owner.currentEpgSnapshot(), store.epg)
            assertEquals(setOf(profile.cacheNamespace()), store.writtenNamespaces)
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `early teardown persists a live sync even while restore is blocked`() = runTest {
        for (action in listOf("disconnect", "replace", "shutdown")) {
            val release = CompletableDeferred<Unit>()
            val store = InMemoryMetadataCacheStore(null, null) { release.await() }
            val generation = GatewayGeneration()
            val gateway = FakeProtocolGateway().apply {
                connectResults += connected(generation)
                connectResults += connected(GatewayGeneration())
            }
            val owner = owner(gateway, cacheRuntime = cacheRuntime(store))
            val profile = ServerProfile("first")
            try {
                owner.connect(profile)
                runCurrent()
                gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(1)))
                gateway.emitMetadata(MetadataEvent.EventAdded(generation, epgMetadata(1, 1)))
                gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
                runCurrent()
                val catalog = owner.currentCatalog()
                val guide = owner.currentEpgSnapshot()
                assertTrue(store.writes.isEmpty(), "The store is held by restore")
                when (action) {
                    "disconnect" -> owner.disconnect()
                    "replace" -> owner.connect(ServerProfile("second"))
                    else -> owner.shutdown()
                }
                runCurrent()
                assertSame(catalog, store.catalog, "Early $action must flush live data")
                assertSame(guide, store.epg)
                assertEquals(setOf(profile.cacheNamespace()), store.writtenNamespaces,
                    "The retired publication belongs only to the outgoing namespace")
            } finally {
                owner.shutdown()
            }
        }
    }

    @Test
    fun `inline observer cache clear cannot deadlock a concurrent restore commit`() = runTest {
        val allowRestore = CountDownLatch(1)
        val cleared = CountDownLatch(1)
        val restoringThread = java.util.concurrent.atomic.AtomicReference<Thread>()
        val observerFailure = java.util.concurrent.atomic.AtomicReference<Throwable>()
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor { task ->
            Thread(task, "cache-restore-test").apply { isDaemon = true }
        }
        val io = executor.asCoroutineDispatcher()
        val store = InMemoryMetadataCacheStore(ChannelCatalog.create(), EpgSnapshot.create()) {
            restoringThread.set(Thread.currentThread())
            check(allowRestore.await(5, java.util.concurrent.TimeUnit.SECONDS))
        }
        val runtime = MetadataCacheRuntime(store, MetadataCachePolicy.create(cacheRoot), io, Clock.System)
        val gateway = FakeProtocolGateway().apply { defaultConnectResult = connected(GatewayGeneration()) }
        val owner = owner(gateway, cacheRuntime = runtime, defaultDispatcher = Dispatchers.Default)
        val observerScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Unconfined)
        val observer = observerScope.launch {
            owner.observation.collect { observation ->
                if (observation.sessionState == SessionState.Connecting) {
                    try {
                        allowRestore.countDown()
                        // Waits for the restore thread's real BLOCKED state on the owner monitor:
                        // a monitor wait raises no other signal. This is not a clock settle, so the
                        // detekt test baseline keeps its nanoTime and sleep entries for this poll.
                        val deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5)
                        while (restoringThread.get()?.state != Thread.State.BLOCKED && System.nanoTime() < deadline) {
                            Thread.sleep(1)
                        }
                        check(restoringThread.get()?.state == Thread.State.BLOCKED) {
                            "Restore did not reach the owner lock held by inline publication"
                        }
                        owner.cache.clear()
                    } catch (failure: Throwable) {
                        observerFailure.set(failure)
                    } finally {
                        cleared.countDown()
                    }
                }
            }
        }
        var completed = false
        try {
            owner.connect(ServerProfile("first"))
            completed = cleared.await(10, java.util.concurrent.TimeUnit.SECONDS)
            assertTrue(completed, "Inline cache clear deadlocked with restore commit")
            observerFailure.get()?.let { throw it }
            assertTrue(store.cleared)
        } finally {
            // The red implementation holds JVM monitors forever. Its daemon threads must not
            // strand the test process attempting teardown through those same monitors.
            if (completed) {
                observer.cancel()
                owner.shutdown()
            }
            io.close()
        }
    }

    @Test
    fun `a replacement profile never persists the previous profile's snapshots`() = runTest {
        val gateway = FakeProtocolGateway(mutableListOf())
        val firstGeneration = GatewayGeneration()
        val secondGeneration = GatewayGeneration()
        gateway.connectResults += connected(firstGeneration, streaming = true, dvrAccess = false)
        gateway.connectResults += connected(secondGeneration, streaming = true, dvrAccess = false)
        val store = InMemoryMetadataCacheStore(catalog = null, epg = null)
        val cacheRuntime = MetadataCacheRuntime(
            store = store,
            policy = MetadataCachePolicy.create(cacheRoot),
            ioDispatcher = StandardTestDispatcher(testScheduler),
            clock = Clock.System,
        )
        val owner = owner(gateway = gateway, cacheRuntime = cacheRuntime)

        owner.connect(ServerProfile("first"))
        runCurrent()
        gateway.emitMetadata(MetadataEvent.ChannelAdded(firstGeneration, channelMetadata(id = 1)))
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(firstGeneration))
        runCurrent()
        val firstCatalog = owner.currentCatalog()
        assertSame(firstCatalog, store.catalog)
        val firstNamespace = store.writtenNamespaces.single()

        owner.connect(ServerProfile("second"))
        runCurrent()
        assertEquals(SessionState.Synchronizing, owner.observation.value.sessionState)
        assertEquals(setOf(firstNamespace), store.writtenNamespaces)
        assertSame(firstCatalog, store.catalog, "The second profile must not persist the first catalog")

        gateway.emitMetadata(MetadataEvent.ChannelAdded(secondGeneration, channelMetadata(id = 2)))
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(secondGeneration))
        runCurrent()
        assertEquals(listOf(2L), store.catalog?.channels?.map { it.id.value })
        assertEquals(2, store.writtenNamespaces.size)

        owner.shutdown()
    }

    @Test
    fun `profile switch and shutdown flush the outgoing profile's pending guide to its own namespace`() = runTest {
        val gateway = FakeProtocolGateway(mutableListOf())
        val firstGeneration = GatewayGeneration()
        val secondGeneration = GatewayGeneration()
        gateway.connectResults += connected(firstGeneration, streaming = true, dvrAccess = false)
        gateway.connectResults += connected(secondGeneration, streaming = true, dvrAccess = false)
        val store = InMemoryMetadataCacheStore(catalog = null, epg = null)
        val schedulerClock = object : Clock {
            override fun now(): Instant = Instant.fromEpochMilliseconds(testScheduler.currentTime)
        }
        val cacheRuntime = MetadataCacheRuntime(
            store = store,
            policy = MetadataCachePolicy.create(cacheRoot),
            ioDispatcher = StandardTestDispatcher(testScheduler),
            clock = schedulerClock,
        )
        val owner = owner(gateway = gateway, cacheRuntime = cacheRuntime)

        owner.connect(ServerProfile("first"))
        runCurrent()
        gateway.emitMetadata(MetadataEvent.ChannelAdded(firstGeneration, channelMetadata(id = 1)))
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(firstGeneration))
        runCurrent()
        val firstNamespace = store.writtenNamespaces.single()
        gateway.emitMetadata(MetadataEvent.EventAdded(firstGeneration, epgMetadata(1, 1)))
        runCurrent()
        val firstPendingEpg = owner.currentEpgSnapshot()
        assertTrue(firstPendingEpg !== store.epg, "The guide update waits for the write interval")

        owner.connect(ServerProfile("second"))
        runCurrent()
        val (switchNamespace, switchEpg) = store.epgWrites.last()
        assertSame(firstPendingEpg, switchEpg, "A profile switch flushes the outgoing guide")
        assertEquals(firstNamespace, switchNamespace)
        assertEquals(setOf(firstNamespace), store.writtenNamespaces)

        gateway.emitMetadata(MetadataEvent.ChannelAdded(secondGeneration, channelMetadata(id = 2)))
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(secondGeneration))
        runCurrent()
        val secondNamespace = (store.writtenNamespaces - firstNamespace).single()
        gateway.emitMetadata(MetadataEvent.EventAdded(secondGeneration, epgMetadata(2, 2)))
        runCurrent()
        val secondPendingEpg = owner.currentEpgSnapshot()
        assertTrue(secondPendingEpg !== store.epg, "The guide update waits for the write interval")

        owner.shutdown()

        val (shutdownNamespace, shutdownEpg) = store.epgWrites.last()
        assertSame(secondPendingEpg, shutdownEpg, "Shutdown flushes the outgoing guide")
        assertEquals(secondNamespace, shutdownNamespace)
        assertEquals(setOf(firstNamespace, secondNamespace), store.writtenNamespaces)
    }

    @Test
    fun `cancelling disconnect during a blocked final flush still completes the flush first`() = runTest {
        val gateway = FakeProtocolGateway(mutableListOf())
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation, streaming = true, dvrAccess = false)
        val store = InMemoryMetadataCacheStore(catalog = null, epg = null)
        var blockEpgWrites = false
        val flushing = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val blockingStore = object : MetadataCacheStore by store {
            override suspend fun storeEpg(namespace: CacheNamespace, snapshot: CachedEpg, storedAt: Instant) {
                if (blockEpgWrites) {
                    flushing.complete(Unit)
                    release.await()
                }
                store.storeEpg(namespace, snapshot, storedAt)
            }
        }
        val schedulerClock = object : Clock {
            override fun now(): Instant = Instant.fromEpochMilliseconds(testScheduler.currentTime)
        }
        val cacheRuntime = MetadataCacheRuntime(
            store = blockingStore,
            policy = MetadataCachePolicy.create(cacheRoot),
            ioDispatcher = StandardTestDispatcher(testScheduler),
            clock = schedulerClock,
        )
        val owner = owner(gateway = gateway, cacheRuntime = cacheRuntime)
        owner.connect(ServerProfile("first"))
        runCurrent()
        gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(id = 1)))
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
        runCurrent()
        gateway.emitMetadata(MetadataEvent.EventAdded(generation, epgMetadata(1, 1)))
        runCurrent()
        val pendingEpg = owner.currentEpgSnapshot()
        assertTrue(pendingEpg !== store.epg, "The guide update waits for the write interval")
        blockEpgWrites = true

        val disconnecting = launch { owner.disconnect() }
        flushing.await()
        disconnecting.cancel()
        runCurrent()
        assertFalse(disconnecting.isCompleted, "Teardown must wait for the final flush")

        release.complete(Unit)
        disconnecting.join()

        assertTrue(disconnecting.isCancelled)
        assertSame(pendingEpg, store.epgWrites.last().second)
        owner.shutdown()
    }

    @Test
    fun `EPG requester is bound before ready and network work starts afterward`() = runTest {
        val order = mutableListOf<String>()
        val gateway = FakeProtocolGateway(order)
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation)
        val metadata = PhaseOneSessionMetadata()
        val children = PlaybackSessionChildren(
            gateway = gateway,
            metadata = metadata,
            dispatcher = StandardTestDispatcher(testScheduler),
            clock = object : Clock {
                override fun now(): Instant = Instant.fromEpochSeconds(0)
            },
        )
        lateinit var owner: ConnectionOwner
        gateway.beforeReadyCommit = {
            assertEquals(SessionState.Synchronizing, owner.observation.value.sessionState)
            assertFalse("epg.query" in order, "Background network work started before Ready")
        }
        owner = owner(gateway, children, metadata)

        try {
            owner.connect(ServerProfile("server"))
            runCurrent()
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(1)))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()

            assertTrue(owner.observation.value.sessionState is SessionState.Ready)
            assertTrue("epg.query" in order, "Background network work did not start after Ready")
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `readiness does not wait for independently supervised configuration and disk refresh`() = runTest {
        val holdConfigs = CompletableDeferred<Unit>()
        val holdDisk = CompletableDeferred<Unit>()
        val configFinished = CompletableDeferred<Unit>()
        val diskFinished = CompletableDeferred<Unit>()
        val diskStarted = CompletableDeferred<Unit>()
        val gateway = FakeProtocolGateway()
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation, streaming = true, dvrAccess = true)
        gateway.dvrConfigsBehavior = {
            try {
                holdConfigs.await()
                GatewayResult.Ok(emptyList())
            } finally {
                configFinished.complete(Unit)
            }
        }
        gateway.diskSpaceBehavior = {
            diskStarted.complete(Unit)
            try {
                holdDisk.await()
                GatewayResult.Ok(DvrDiskSpace(1, 2, 3))
            } finally {
                diskFinished.complete(Unit)
            }
        }
        val metadata = PhaseOneSessionMetadata()
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        val owner = owner(gateway, children, metadata)

        owner.connect(ServerProfile("server"))
        runCurrent()
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
        runCurrent()

        assertTrue(owner.observation.value.sessionState is SessionState.Ready)
        assertTrue(
            owner.observation.value.dvrConfigurationsState is DvrConfigurationsState.Synchronizing,
        )
        assertTrue(diskStarted.isCompleted, "Disk enrichment was serialized behind configuration")
        assertTrue(owner.observation.value.dvrDiskSpaceState is DvrDiskSpaceState.Synchronizing)
        owner.shutdown()
        assertTrue(configFinished.isCompleted, "Configuration enrichment was not joined")
        assertTrue(diskFinished.isCompleted, "Disk enrichment was not joined")
    }

    @Test
    fun `configuration access denial latches denied writes without blocking ready`() = runTest {
        val gateway = FakeProtocolGateway()
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation, streaming = true, dvrAccess = true)
        gateway.dvrConfigsBehavior = { GatewayResult.AccessDenied }
        gateway.diskSpaceBehavior = { GatewayResult.Timeout }
        val metadata = PhaseOneSessionMetadata()
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        val owner = owner(gateway, children, metadata)

        owner.connect(ServerProfile("server"))
        runCurrent()
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
        runCurrent()

        assertEquals(
            SessionState.Ready(
                ServerCapabilities.create(
                    streaming = CapabilityAccess.ALLOWED,
                    dvrWrite = CapabilityAccess.DENIED,
                ),
            ),
            owner.observation.value.sessionState,
        )
        assertEquals(DvrConfigurationsState.Denied, owner.observation.value.dvrConfigurationsState)
        assertEquals(DvrDiskSpaceState.Unknown, owner.observation.value.dvrDiskSpaceState)
        owner.shutdown()
    }

    @Test
    fun `mutation admission and proof republish capabilities for only the ready generation`() = runTest {
        val gateway = FakeProtocolGateway()
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation, dvrAccess = null)
        gateway.dvrConfigsBehavior = { GatewayResult.Timeout }
        lateinit var owner: ConnectionOwner
        lateinit var metadata: PhaseOneSessionMetadata
        val coordinator = DvrMutationCoordinator(
            gateway = gateway,
            currentEntry = { _, _ -> null },
            isSessionReady = { commandGeneration ->
                owner.isDvrMutationReady(commandGeneration)
            },
            onDvrAccessProof = { proofGeneration, allowed ->
                owner.applyDvrAccessProof(proofGeneration, allowed)
            },
        )
        metadata = PhaseOneSessionMetadata(
            mutationCommands = coordinator,
            onDvrMetadataAccepted = coordinator::acceptMetadata,
        )
        owner = owner(
            gateway = gateway,
            metadata = metadata,
            dvrMutations = coordinator,
        )
        val request = DvrScheduleRequest(DvrSchedule.Programme(EventId(1)))
        val expired = CurrentSessionObservation.create(
            Any(),
            Any(),
            at.bernhardberger.tvheadend.sdk.core.SessionGenerationIdentity.create(),
        )

        assertEquals(
            DvrMutationResult.Failed(TvheadendFailure.OBSERVATION_EXPIRED, mayHaveApplied = false),
            owner.dvrRepository.scheduleEntry(expired, request),
        )
        owner.connect(ServerProfile("server"))
        runCurrent()
        assertEquals(
            DvrMutationResult.Failed(TvheadendFailure.OBSERVATION_EXPIRED, mayHaveApplied = false),
            owner.dvrRepository.scheduleEntry(expired, request),
        )
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
        runCurrent()
        val currentSession = requireNotNull(owner.observation.value.currentSession)
        assertEquals(
            CapabilityAccess.UNKNOWN,
            (owner.observation.value.sessionState as SessionState.Ready).capabilities.dvrWrite,
        )

        gateway.scheduleDvrBehavior = { _, _ -> GatewayResult.AccessDenied }
        assertEquals(
            DvrMutationResult.Failed(TvheadendFailure.ACCESS_DENIED, mayHaveApplied = false),
            owner.dvrRepository.scheduleEntry(currentSession, request),
        )
        assertEquals(
            CapabilityAccess.DENIED,
            (owner.observation.value.sessionState as SessionState.Ready).capabilities.dvrWrite,
        )

        gateway.scheduleDvrBehavior = { commandGeneration, _ ->
            gateway.emitMetadata(
                MetadataEvent.DvrEntryAdded(commandGeneration, dvrMetadata(7)),
            )
            GatewayResult.Ok(DvrEntryId(7))
        }
        val confirmed = owner.dvrRepository.scheduleEntry(currentSession, request)
        assertTrue(confirmed is DvrMutationResult.Confirmed)
        assertEquals(listOf(7L), owner.currentDvrSnapshot().entries.map { entry -> entry.id.value })
        assertEquals(
            CapabilityAccess.ALLOWED,
            (owner.observation.value.sessionState as SessionState.Ready).capabilities.dvrWrite,
        )

        owner.disconnect()
        assertEquals(
            DvrMutationResult.Failed(TvheadendFailure.OBSERVATION_EXPIRED, mayHaveApplied = false),
            owner.dvrRepository.scheduleEntry(currentSession, request),
        )
        owner.shutdown()
    }

    @Test
    fun `owner preserves stale DVR observations across disconnect shutdown and connection retirement`() = runTest {
        for (action in listOf("failure", "disconnect", "shutdown")) {
            val gateway = FakeProtocolGateway()
            val generation = GatewayGeneration()
            gateway.connectResults += connected(generation)
            val mutations = DvrMutationCoordinator(gateway, currentEntry = { _, _ -> null })
            val progress = DvrProgressCoordinator(gateway)
            val previous = GatewayGeneration()
            mutations.bindGeneration(previous)
            progress.bindGeneration(previous, 43)
            val owner = owner(gateway, dvrMutations = mutations, dvrProgress = progress)
            try {
                owner.connect(ServerProfile("server"))
                runCurrent()
                gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
                runCurrent()
                when (action) {
                    "failure" -> {
                        gateway.emitFailure(
                            GatewayConnectionFailureEvent(GatewayConnectionFailure.TRANSPORT_UNAVAILABLE, generation),
                        )
                        runCurrent()
                    }
                    "disconnect" -> owner.disconnect()
                    else -> owner.shutdown()
                }
                val expected = if (action == "failure") {
                    TvheadendFailure.CONNECTION_CHANGED
                } else {
                    TvheadendFailure.NOT_READY
                }
                assertEquals(
                    DvrMutationResult.Failed(expected, false),
                    mutations.scheduleEntry(generation, DvrScheduleRequest(DvrSchedule.Programme(EventId(1)))),
                    action,
                )
                assertEquals(
                    DvrProgressResult.Failed(expected, false),
                    progress.reportProgress(generation, DvrEntryId(7), DvrPlaybackProgress.checkpoint(30.seconds)),
                    action,
                )
                assertEquals(
                    DvrMutationResult.Failed(TvheadendFailure.OBSERVATION_EXPIRED, false),
                    mutations.scheduleEntry(previous, DvrScheduleRequest(DvrSchedule.Programme(EventId(1)))),
                    action,
                )
                assertEquals(
                    DvrProgressResult.Failed(TvheadendFailure.OBSERVATION_EXPIRED, false),
                    progress.reportProgress(previous, DvrEntryId(7), DvrPlaybackProgress.checkpoint(30.seconds)),
                    action,
                )
                assertEquals(
                    DvrCutpointsResult.Failed(TvheadendFailure.OBSERVATION_EXPIRED),
                    progress.getCutpoints(previous, DvrEntryId(7)),
                    action,
                )
            } finally {
                owner.shutdown()
            }
        }
    }

    @Test
    fun `later progress proof cannot be overwritten by an earlier mutation publication`() = runTest {
        val earlierProofPrepared = CompletableDeferred<Unit>()
        val releaseEarlierProof = CompletableDeferred<Unit>()
        val gateway = FakeProtocolGateway()
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation, dvrAccess = null)
        gateway.dvrConfigsBehavior = { GatewayResult.Timeout }
        lateinit var owner: ConnectionOwner
        lateinit var metadata: PhaseOneSessionMetadata
        val onProof: suspend (GatewayGeneration, Boolean) -> Unit = { proofGeneration, allowed ->
            owner.applyDvrAccessProof(proofGeneration, allowed)
        }
        val mutations = DvrMutationCoordinator(
            gateway = gateway,
            currentEntry = { _, _ -> null },
            isSessionReady = { commandGeneration -> owner.isDvrMutationReady(commandGeneration) },
            onDvrAccessProof = onProof,
        )
        val progress = DvrProgressCoordinator(
            gateway = gateway,
            isSessionReady = { commandGeneration -> owner.isDvrMutationReady(commandGeneration) },
            onDvrAccessProof = onProof,
            onProgressNotSupported = { commandGeneration ->
                owner.applyRecordingProgressNotSupported(commandGeneration)
            },
        )
        metadata = PhaseOneSessionMetadata(
            mutationCommands = mutations,
            progressCommands = progress,
            onDvrMetadataAccepted = mutations::acceptMetadata,
        )
        owner = owner(
            gateway = gateway,
            metadata = metadata,
            dvrMutations = mutations,
            dvrProgress = progress,
            beforeDvrCapabilityPublication = { allowed ->
                if (allowed) {
                    earlierProofPrepared.complete(Unit)
                    releaseEarlierProof.await()
                }
            },
        )
        val request = DvrScheduleRequest(DvrSchedule.Programme(EventId(1)))
        val report = DvrPlaybackProgress.checkpoint(30.seconds)

        owner.connect(ServerProfile("server"))
        runCurrent()
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
        runCurrent()
        val currentSession = requireNotNull(owner.observation.value.currentSession)
        assertEquals(
            CapabilityAccess.UNKNOWN,
            (owner.observation.value.sessionState as SessionState.Ready).capabilities.dvrWrite,
        )

        gateway.scheduleDvrBehavior = { commandGeneration, _ ->
            gateway.emitMetadata(MetadataEvent.DvrEntryAdded(commandGeneration, dvrMetadata(7)))
            GatewayResult.Ok(DvrEntryId(7))
        }
        gateway.reportDvrProgressBehavior = { _, _, _ -> GatewayResult.AccessDenied }
        val earlierMutation = async { owner.dvrRepository.scheduleEntry(currentSession, request) }
        earlierProofPrepared.await()

        assertEquals(
            DvrProgressResult.Failed(TvheadendFailure.ACCESS_DENIED, mayHaveApplied = false),
            metadata.reportProgress(generation, DvrEntryId(7), report),
        )
        assertEquals(
            CapabilityAccess.DENIED,
            (owner.observation.value.sessionState as SessionState.Ready).capabilities.dvrWrite,
        )

        releaseEarlierProof.complete(Unit)
        runCurrent()
        assertTrue(earlierMutation.await() is DvrMutationResult.Confirmed)
        assertEquals(
            CapabilityAccess.DENIED,
            (owner.observation.value.sessionState as SessionState.Ready).capabilities.dvrWrite,
        )
        owner.shutdown()
    }

    @Test
    fun `progress reports require ready v27 and latch not supported until reconnect`() = runTest {
        val gateway = FakeProtocolGateway()
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation, protocolVersion = 26)
        lateinit var owner: ConnectionOwner
        lateinit var metadata: PhaseOneSessionMetadata
        val onProof: suspend (GatewayGeneration, Boolean) -> Unit = { proofGeneration, allowed ->
            owner.applyDvrAccessProof(proofGeneration, allowed)
        }
        val mutations = DvrMutationCoordinator(
            gateway = gateway,
            currentEntry = { _, _ -> null },
            isSessionReady = { commandGeneration -> owner.isDvrMutationReady(commandGeneration) },
            onDvrAccessProof = onProof,
        )
        val progress = DvrProgressCoordinator(
            gateway = gateway,
            isSessionReady = { commandGeneration -> owner.isDvrMutationReady(commandGeneration) },
            onDvrAccessProof = onProof,
            onProgressNotSupported = { commandGeneration ->
                owner.applyRecordingProgressNotSupported(commandGeneration)
            },
        )
        metadata = PhaseOneSessionMetadata(
            mutationCommands = mutations,
            progressCommands = progress,
            onDvrMetadataAccepted = mutations::acceptMetadata,
        )
        owner = owner(
            gateway = gateway,
            metadata = metadata,
            dvrMutations = mutations,
            dvrProgress = progress,
        )
        val report = DvrPlaybackProgress.checkpoint(30.seconds)
        val expired = CurrentSessionObservation.create(
            Any(),
            Any(),
            at.bernhardberger.tvheadend.sdk.core.SessionGenerationIdentity.create(),
        )

        assertSame(
            RecordingProgressCapability.UNKNOWN,
            owner.observation.value.recordingProgressCapability,
        )
        assertSame(
            PlaybackBindingResult.ObservationExpired,
            owner.bindRecordingPlayback(expired, DvrEntryId(7)),
        )
        owner.connect(ServerProfile("server"))
        runCurrent()
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
        runCurrent()
        assertSame(
            RecordingProgressCapability.UNSUPPORTED,
            owner.observation.value.recordingProgressCapability,
        )
        assertEquals(
            DvrProgressResult.Failed(TvheadendFailure.NOT_SUPPORTED, mayHaveApplied = false),
            metadata.reportProgress(generation, DvrEntryId(7), report),
        )
        assertEquals(0, gateway.progressReportCount)

        owner.disconnect()
        runCurrent()
        assertSame(
            RecordingProgressCapability.UNKNOWN,
            owner.observation.value.recordingProgressCapability,
        )
        val next = GatewayGeneration()
        gateway.connectResults += connected(next, protocolVersion = 27)
        owner.connect(ServerProfile("server"))
        runCurrent()
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(next))
        runCurrent()
        assertSame(
            RecordingProgressCapability.SUPPORTED,
            owner.observation.value.recordingProgressCapability,
        )
        gateway.reportDvrProgressBehavior = { _, _, _ -> GatewayResult.NotSupported }
        assertEquals(
            DvrProgressResult.Failed(TvheadendFailure.NOT_SUPPORTED, mayHaveApplied = false),
            metadata.reportProgress(next, DvrEntryId(7), report),
        )
        assertEquals(1, gateway.progressReportCount)
        assertSame(
            RecordingProgressCapability.UNSUPPORTED,
            owner.observation.value.recordingProgressCapability,
        )
        assertEquals(
            DvrProgressResult.Failed(TvheadendFailure.NOT_SUPPORTED, mayHaveApplied = false),
            metadata.reportProgress(next, DvrEntryId(7), report),
        )
        assertEquals(1, gateway.progressReportCount)

        owner.disconnect()
        runCurrent()
        assertSame(
            RecordingProgressCapability.UNKNOWN,
            owner.observation.value.recordingProgressCapability,
        )
        val restored = GatewayGeneration()
        gateway.connectResults += connected(restored, protocolVersion = 27)
        owner.connect(ServerProfile("server"))
        runCurrent()
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(restored))
        runCurrent()
        assertSame(
            RecordingProgressCapability.SUPPORTED,
            owner.observation.value.recordingProgressCapability,
        )
        gateway.reportDvrProgressBehavior = { _, _, _ -> GatewayResult.Ok(Unit) }
        assertSame(
            DvrProgressResult.Accepted,
            metadata.reportProgress(restored, DvrEntryId(7), report),
        )
        assertEquals(2, gateway.progressReportCount)
        assertEquals(
            DvrRepositoryState.Current(DvrSnapshot.create()),
            owner.observation.value.dvrState,
        )
        owner.shutdown()
    }

    @Test
    fun `unknown negotiated version keeps recording progress capability fail closed`() = runTest {
        val gateway = FakeProtocolGateway()
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation, protocolVersion = null)
        val owner = owner(gateway)

        owner.connect(ServerProfile("server"))
        runCurrent()
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
        runCurrent()

        assertTrue(owner.observation.value.sessionState is SessionState.Ready)
        assertSame(
            RecordingProgressCapability.UNKNOWN,
            owner.observation.value.recordingProgressCapability,
        )
        owner.shutdown()
    }

    @Test
    fun `hundreds of channels start EPG enrichment without delaying ready`() = runTest {
        val queryStarted = CompletableDeferred<Unit>()
        val releaseQuery = CompletableDeferred<Unit>()
        val gateway = FakeProtocolGateway()
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation)
        gateway.queryBehavior = { queryGeneration, _, _ ->
            assertSame(generation, queryGeneration)
            queryStarted.complete(Unit)
            releaseQuery.await()
            GatewayResult.Ok(emptyList())
        }
        val metadata = PhaseOneSessionMetadata()
        val children = PlaybackSessionChildren(
            gateway = gateway,
            metadata = metadata,
            dispatcher = StandardTestDispatcher(testScheduler),
            clock = object : Clock {
                override fun now(): Instant = Instant.fromEpochSeconds(0)
            },
        )
        val owner = owner(gateway, children, metadata)

        try {
            owner.connect(ServerProfile("server"))
            runCurrent()
            (1L..500L).forEach { channelId ->
                gateway.emitMetadata(
                    MetadataEvent.ChannelAdded(generation, channelMetadata(channelId)),
                )
            }
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()

            assertTrue(queryStarted.isCompleted, "EPG background query did not start")
            assertTrue(owner.observation.value.sessionState is SessionState.Ready)

            releaseQuery.complete(Unit)
            advanceTimeBy(250)
            runCurrent()

            assertTrue(owner.observation.value.sessionState is SessionState.Ready)
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `persistent EPG query rejection still reaches ready`() = runTest {
        val gateway = FakeProtocolGateway()
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation)
        var rejectedQueries = 0
        gateway.queryBehavior = { _, _, _ ->
            rejectedQueries += 1
            GatewayResult.NotSupported
        }
        val metadata = PhaseOneSessionMetadata()
        val children = PlaybackSessionChildren(
            gateway = gateway,
            metadata = metadata,
            dispatcher = StandardTestDispatcher(testScheduler),
            clock = object : Clock {
                override fun now(): Instant = Instant.fromEpochSeconds(0)
            },
        )
        val owner = owner(gateway, children, metadata)

        try {
            owner.connect(ServerProfile("server"))
            runCurrent()
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(1)))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
            advanceTimeBy(250)
            runCurrent()

            assertTrue(rejectedQueries > 0)
            assertTrue(owner.observation.value.sessionState is SessionState.Ready)
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `independent EPG query cancellation keeps enrichment live and ready`() = runTest {
        val order = mutableListOf<String>()
        val gateway = FakeProtocolGateway(order)
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation)
        var queryAttempts = 0
        gateway.queryBehavior = { _, _, _ ->
            queryAttempts += 1
            if (queryAttempts == 1) {
                throw CancellationException("fixed independent cancellation")
            }
            GatewayResult.Ok(emptyList())
        }
        val metadata = PhaseOneSessionMetadata()
        val children = PlaybackSessionChildren(
            gateway = gateway,
            metadata = metadata,
            dispatcher = StandardTestDispatcher(testScheduler),
            clock = object : Clock {
                override fun now(): Instant = Instant.fromEpochSeconds(0)
            },
        )
        val owner = owner(gateway, children, metadata)

        try {
            owner.connect(ServerProfile("server"))
            runCurrent()
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(1)))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
            advanceTimeBy(250)
            runCurrent()

            assertTrue(owner.observation.value.sessionState is SessionState.Ready)
            assertFalse("disconnect" in order, "Cancelled background EPG work tore down transport")
            assertTrue(metadata.observation.value.epgState is EpgRepositoryState.Current)
            val currentSession = requireNotNull(owner.observation.value.currentSession)
            val acquisition = async {
                metadata.epgRepository.acquireCoverage(
                    currentSession,
                    SdkChannelId(1),
                    Instant.fromEpochSeconds(0) + 8.hours,
                )
            }
            runCurrent()
            assertEquals(2, queryAttempts, "An explicit request must not wait for the top-up cooldown")
            assertTrue(acquisition.await() is EpgCoverageAcquisitionResult.CoveredEmpty)
            assertTrue(owner.observation.value.sessionState is SessionState.Ready)
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `reconnect performs a fresh sync and rejects stale generation signals`() = runTest {
        val gateway = FakeProtocolGateway()
        val firstGeneration = GatewayGeneration()
        val secondGeneration = GatewayGeneration()
        gateway.connectResults += connected(firstGeneration)
        gateway.connectResults += connected(secondGeneration)
        val metadata = PhaseOneSessionMetadata()
        val owner = owner(gateway, metadata = metadata)

        owner.connect(ServerProfile("server"))
        runCurrent()
        gateway.emitMetadata(
            MetadataEvent.ChannelAdded(firstGeneration, channelMetadata(id = 1)),
        )
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(firstGeneration))
        runCurrent()
        assertTrue(owner.observation.value.sessionState is SessionState.Ready)
        val firstCurrent = requireNotNull(owner.observation.value.currentSession)
        val firstSnapshot =
            (metadata.channelsAndTags.value as ChannelRepositoryState.Current).catalog

        gateway.emitFailure(
            GatewayConnectionFailureEvent(
                failure = GatewayConnectionFailure.TRANSPORT_UNAVAILABLE,
                generation = firstGeneration,
            ),
        )
        runCurrent()
        assertEquals(
            SessionState.Unavailable(SessionFailure.TRANSPORT_UNAVAILABLE),
            owner.observation.value.sessionState,
        )
        assertNull(owner.observation.value.currentSession)
        assertSame(
            firstSnapshot,
            (metadata.channelsAndTags.value as ChannelRepositoryState.Stale).catalog,
        )

        advanceTimeBy(1.seconds)
        runCurrent()
        assertEquals(SessionState.Synchronizing, owner.observation.value.sessionState)
        assertNull(owner.observation.value.currentSession)
        assertEquals(2, gateway.connectCalls)
        assertSame(
            firstSnapshot,
            (metadata.channelsAndTags.value as ChannelRepositoryState.Synchronizing).staleCatalog,
        )

        gateway.emitMetadata(
            MetadataEvent.ChannelAdded(firstGeneration, channelMetadata(id = 99)),
        )
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(firstGeneration))
        gateway.emitFailure(
            GatewayConnectionFailureEvent(
                failure = GatewayConnectionFailure.TRANSPORT_UNAVAILABLE,
                generation = firstGeneration,
            ),
        )
        runCurrent()
        assertEquals(SessionState.Synchronizing, owner.observation.value.sessionState)

        gateway.emitMetadata(
            MetadataEvent.ChannelAdded(secondGeneration, channelMetadata(id = 2)),
        )
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(secondGeneration))
        runCurrent()
        assertTrue(owner.observation.value.sessionState is SessionState.Ready)
        assertNotSame(firstCurrent, owner.observation.value.currentSession)
        assertEquals(
            listOf(2L),
            (metadata.channelsAndTags.value as ChannelRepositoryState.Current)
                .catalog.channels.map { it.id.value },
        )
        owner.shutdown()
    }

    @Test
    fun `failure after early admission joins subscriptions before replacement bind`() = runTest {
        val gateway = FakeProtocolGateway()
        val cleanupEntered = CompletableDeferred<Unit>()
        val releaseCleanup = CompletableDeferred<Unit>()
        val streamDrained = CompletableDeferred<Unit>()
        gateway.subscribeResult = SubscriptionOperationResult.Ok(SubscriptionConfirmation(null, null, null, null))
        gateway.subscriptionEvents = flow {
            emit(SubscriptionEvent.Started(listOf(SubscriptionStream(
                StreamIndex(0),
                SubscriptionStreamType.H264,
                null, null, null, null, null, null, null, null, null, null, null, null, null,
            )), null))
            streamDrained.await()
        }
        gateway.unsubscribeBehavior = {
            cleanupEntered.complete(Unit)
            releaseCleanup.await()
            // Successful unsubscribe drains and completes the subscription's event stream.
            streamDrained.complete(Unit)
            SubscriptionOperationResult.Ok(Unit)
        }
        val firstGeneration = GatewayGeneration()
        val secondGeneration = GatewayGeneration()
        gateway.connectResults += connected(firstGeneration, streaming = true)
        gateway.connectResults += connected(secondGeneration)
        val metadata = PhaseOneSessionMetadata()
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        val owner = owner(gateway, children, metadata)

        try {
            owner.connect(ServerProfile("server"))
            runCurrent()
            assertEquals(SessionState.Synchronizing, owner.observation.value.sessionState)
            assertTrue(metadata.seedRetainedSnapshots(
                CachedCatalog(ChannelCatalog.create(channels = listOf(Channel.create(SdkChannelId(1), "Cached")))),
                null,
                expectedGeneration = firstGeneration,
            ))
            val opening = async {
                children.open(firstGeneration, SubscriptionChannelId(1), SubscriptionEventConsumer {}, SubscriptionOptions())
            }
            runCurrent()
            val opened = opening.await()
            assertTrue(opened is SubscriptionOpenResult.Opened)

            gateway.emitFailure(
                GatewayConnectionFailureEvent(
                    failure = GatewayConnectionFailure.TRANSPORT_UNAVAILABLE,
                    generation = firstGeneration,
                ),
            )
            runCurrent()
            assertTrue(cleanupEntered.isCompleted)
            assertEquals(
                SessionState.Unavailable(SessionFailure.TRANSPORT_UNAVAILABLE),
                owner.observation.value.sessionState,
            )
            advanceTimeBy(1.seconds)
            runCurrent()
            assertEquals(1, gateway.connectCalls)
            releaseCleanup.complete(Unit)
            runCurrent()
            assertEquals(
                SessionState.Unavailable(SessionFailure.TRANSPORT_UNAVAILABLE),
                owner.observation.value.sessionState,
            )
            advanceTimeBy(1.seconds)
            runCurrent()
            assertEquals(2, gateway.connectCalls)
            assertEquals(SessionState.Synchronizing, owner.observation.value.sessionState)
        } finally {
            releaseCleanup.complete(Unit)
            owner.shutdown()
        }
    }

    @Test
    fun `ready publication is committed atomically only while generation is live`() = runTest {
        val gateway = FakeProtocolGateway()
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation)
        gateway.invalidateOnReadyCommit = true
        val metadata = PhaseOneSessionMetadata()
        val owner = owner(gateway, metadata = metadata)

        owner.connect(ServerProfile("server"))
        runCurrent()
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
        runCurrent()

        assertEquals(
            SessionState.Unavailable(SessionFailure.TRANSPORT_UNAVAILABLE),
            owner.observation.value.sessionState,
        )
        assertTrue(metadata.channelsAndTags.value is ChannelRepositoryState.Stale)
        owner.shutdown()
    }

    @Test
    fun `shutdown excludes ready while a commit is waiting at the state barrier`() = runTest {
        val readyCommitReached = CompletableDeferred<Unit>()
        val releaseReadyCommit = CountDownLatch(1)
        val gateway = FakeProtocolGateway()
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation)
        gateway.beforeReadyCommit = {
            readyCommitReached.complete(Unit)
            releaseReadyCommit.await()
        }
        val owner = owner(
            gateway = gateway,
            metadata = PhaseOneSessionMetadata(),
            defaultDispatcher = Dispatchers.Default,
        )

        try {
            owner.connect(ServerProfile("server"))
            withContext(Dispatchers.Default) {
                withTimeout(5.seconds) {
                    owner.observation.first { observation ->
                        observation.sessionState is SessionState.Synchronizing
                    }
                }
            }
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            readyCommitReached.await()

            val shutdown = async { owner.shutdown() }
            withContext(Dispatchers.Default) {
                withTimeout(5.seconds) {
                    owner.observation.first { observation ->
                        observation.sessionState is SessionState.Disconnected
                    }
                }
            }
            releaseReadyCommit.countDown()
            shutdown.await()

            assertEquals(false, gateway.readyCommitResult)
            assertEquals(SessionState.Disconnected, owner.observation.value.sessionState)
        } finally {
            releaseReadyCommit.countDown()
            owner.shutdown()
        }
    }

    @Test
    fun `runtime loss marks the published catalog stale before cleanup can suspend`() = runTest {
        val order = mutableListOf<String>()
        val cleanupStarted = CompletableDeferred<Unit>()
        val releaseCleanup = CompletableDeferred<Unit>()
        val children = BlockingSessionChildren(order, cleanupStarted, releaseCleanup)
        val gateway = FakeProtocolGateway(order)
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation)
        val metadata = PhaseOneSessionMetadata()
        val owner = owner(gateway, children, metadata)

        owner.connect(ServerProfile("server"))
        runCurrent()
        gateway.emitMetadata(
            MetadataEvent.ChannelAdded(generation, channelMetadata(id = 1)),
        )
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
        runCurrent()
        assertTrue(metadata.channelsAndTags.value is ChannelRepositoryState.Current)

        gateway.emitFailure(
            GatewayConnectionFailureEvent(
                failure = GatewayConnectionFailure.TRANSPORT_UNAVAILABLE,
                generation = generation,
            ),
        )
        runCurrent()
        cleanupStarted.await()

        assertEquals(
            SessionState.Unavailable(SessionFailure.TRANSPORT_UNAVAILABLE),
            owner.observation.value.sessionState,
        )
        assertTrue(metadata.channelsAndTags.value is ChannelRepositoryState.Stale)

        releaseCleanup.complete(Unit)
        runCurrent()
        owner.shutdown()
    }

    @Test
    fun `transient failures use exact capped backoff and explicit retry interrupts delay`() = runTest {
        val gateway = FakeProtocolGateway().apply {
            defaultConnectResult = failed(GatewayConnectionFailure.SERVER_UNREACHABLE)
        }
        val owner = owner(gateway)

        owner.connect(ServerProfile("server"))
        runCurrent()
        assertEquals(1, gateway.connectCalls)
        assertEquals(
            SessionState.Unavailable(SessionFailure.SERVER_UNREACHABLE),
            owner.observation.value.sessionState,
        )

        listOf(1L, 2L, 4L, 8L, 16L, 30L, 30L).forEachIndexed { index, delaySeconds ->
            advanceTimeBy(delaySeconds.seconds)
            runCurrent()
            assertEquals(index + 2, gateway.connectCalls)
        }

        assertEquals(SessionCommandResult.STARTED, owner.retry())
        runCurrent()
        assertEquals(9, gateway.connectCalls)
        owner.shutdown()
    }

    @Test
    fun `metadata overflow attribution survives either sync failure or ready commit winning delivery`() = runTest {
        for (syncFails in listOf(false, true)) for (eventFirst in listOf(false, true)) {
            val generation = GatewayGeneration()
            val releaseSync = CompletableDeferred<Unit>()
            val overflow = GatewayConnectionFailureEvent(GatewayConnectionFailure.METADATA_OVERFLOW, generation)
            val gateway = FakeProtocolGateway().apply {
                defaultConnectResult = connected(generation)
                enableBehavior = {
                    releaseSync.await()
                    if (syncFails) GatewayResult.TransportUnavailable else GatewayResult.Ok(Unit)
                }
            }
            val owner = owner(gateway)
            owner.connect(ServerProfile("server"))
            runCurrent()
            gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(id = 1)))
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            if (eventFirst) {
                gateway.emitFailure(overflow)
                runCurrent()
            } else if (syncFails) {
                gateway.retire(overflow)
            } else {
                gateway.beforeReadyCommit = { gateway.retire(overflow) }
            }
            releaseSync.complete(Unit)
            runCurrent()
            assertEquals(SessionState.Unavailable(SessionFailure.METADATA_OVERFLOW),
                owner.observation.value.sessionState)
            if (!eventFirst) gateway.emitFailure(overflow)
            owner.shutdown()
        }
    }

    @Test
    fun `repeated metadata overflow grows backoff during sync and after Ready`() = runTest {
        for (reachReady in listOf(false, true)) {
            var generation = GatewayGeneration()
            val gateway = FakeProtocolGateway().apply {
                connectBehavior = {
                    generation = GatewayGeneration()
                    connected(generation)
                }
            }
            val owner = owner(gateway)
            owner.connect(ServerProfile("server"))
            runCurrent()
            listOf(1L, 2L, 4L, 8L).forEachIndexed { index, seconds ->
                if (reachReady) {
                    gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(id = 1)))
                    gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
                    runCurrent()
                    assertTrue(owner.observation.value.sessionState is SessionState.Ready)
                }
                gateway.emitFailure(GatewayConnectionFailureEvent(
                    GatewayConnectionFailure.METADATA_OVERFLOW, generation,
                ))
                runCurrent()
                assertEquals(SessionState.Unavailable(SessionFailure.METADATA_OVERFLOW),
                    owner.observation.value.sessionState)
                advanceTimeBy(seconds.seconds - 1.milliseconds)
                runCurrent()
                assertEquals(index + 1, gateway.connectCalls)
                advanceTimeBy(1.milliseconds)
                runCurrent()
                assertEquals(index + 2, gateway.connectCalls)
            }
            owner.shutdown()
        }
    }

    @Test
    fun `connection failure policies are complete and terminal failures require profile change`() = runTest {
        val cases = listOf(
            ConnectionFailureCase(
                GatewayConnectionFailure.AUTHENTICATION_REJECTED,
                SessionFailure.AUTHENTICATION_REJECTED,
                SessionCommandResult.RETRY_NOT_ALLOWED,
            ),
            ConnectionFailureCase(
                GatewayConnectionFailure.SERVER_UNREACHABLE,
                SessionFailure.SERVER_UNREACHABLE,
                SessionCommandResult.STARTED,
            ),
            ConnectionFailureCase(
                GatewayConnectionFailure.NETWORK_UNAVAILABLE,
                SessionFailure.NETWORK_UNAVAILABLE,
                SessionCommandResult.STARTED,
            ),
            ConnectionFailureCase(
                GatewayConnectionFailure.INCOMPATIBLE_SERVER,
                SessionFailure.INCOMPATIBLE_SERVER,
                SessionCommandResult.RETRY_NOT_ALLOWED,
            ),
            ConnectionFailureCase(
                GatewayConnectionFailure.UNSUPPORTED_SERVER_VERSION,
                SessionFailure.SERVER_UPGRADE_REQUIRED,
                SessionCommandResult.STARTED,
            ),
            ConnectionFailureCase(
                GatewayConnectionFailure.METADATA_OVERFLOW,
                SessionFailure.METADATA_OVERFLOW,
                SessionCommandResult.STARTED,
            ),
            ConnectionFailureCase(
                GatewayConnectionFailure.TRANSPORT_UNAVAILABLE,
                SessionFailure.TRANSPORT_UNAVAILABLE,
                SessionCommandResult.STARTED,
            ),
        )

        cases.forEachIndexed { index, case ->
            val gateway = FakeProtocolGateway().apply {
                defaultConnectResult = failed(case.gatewayFailure)
            }
            val owner = owner(gateway)
            val profile = ServerProfile("server-$index")
            owner.connect(profile)
            runCurrent()

            assertEquals(
                SessionState.Unavailable(case.sessionFailure),
                owner.observation.value.sessionState,
            )
            assertEquals(case.retryResult, owner.retry())
            if (case.retryResult == SessionCommandResult.STARTED) {
                runCurrent()
                assertEquals(2, gateway.connectCalls)
            } else {
                assertEquals(1, gateway.connectCalls)
                assertEquals(SessionCommandResult.NO_CHANGE, owner.connect(profile))
                assertEquals(
                    SessionCommandResult.STARTED,
                    owner.connect(ServerProfile("replacement-$index")),
                )
                runCurrent()
                assertEquals(2, gateway.connectCalls)
            }
            owner.shutdown()
        }
    }

    @Test
    fun `synchronization outcomes keep safe policy and payload-free failures`() = runTest {
        val cases = listOf(
            SynchronizationFailureCase(
                GatewayResult.ServerRejected(),
                TvheadendFailure.SERVER_REJECTED,
                SessionCommandResult.STARTED,
            ),
            SynchronizationFailureCase(
                GatewayResult.AccessDenied,
                TvheadendFailure.ACCESS_DENIED,
                SessionCommandResult.RETRY_NOT_ALLOWED,
            ),
            SynchronizationFailureCase(
                GatewayResult.ConnectionLimit,
                TvheadendFailure.CONNECTION_LIMIT,
                SessionCommandResult.STARTED,
            ),
            SynchronizationFailureCase(
                GatewayResult.Timeout,
                TvheadendFailure.TIMEOUT,
                SessionCommandResult.STARTED,
            ),
            SynchronizationFailureCase(
                GatewayResult.TransportUnavailable,
                TvheadendFailure.TRANSPORT_UNAVAILABLE,
                SessionCommandResult.STARTED,
            ),
            SynchronizationFailureCase(
                GatewayResult.MalformedReply,
                TvheadendFailure.MALFORMED_RESPONSE,
                SessionCommandResult.STARTED,
            ),
            SynchronizationFailureCase(
                GatewayResult.NotSupported,
                TvheadendFailure.NOT_SUPPORTED,
                SessionCommandResult.RETRY_NOT_ALLOWED,
            ),
        )

        cases.forEachIndexed { index, case ->
            val gateway = FakeProtocolGateway().apply {
                defaultConnectResult = connected(GatewayGeneration())
                enableResult = case.gatewayResult
            }
            val owner = owner(gateway)
            owner.connect(ServerProfile("server-$index"))
            runCurrent()

            assertEquals(
                SessionState.Unavailable(
                    SessionFailure.synchronizationFailed(case.operationFailure),
                ),
                owner.observation.value.sessionState,
            )
            assertEquals(case.retryResult, owner.retry())
            owner.shutdown()
        }
    }

    @Test
    fun `malformed sync response and unsupported server never automatically reconnect`() = runTest {
        for (unsupported in listOf(false, true)) {
            val gateway = FakeProtocolGateway().apply {
                defaultConnectResult = if (unsupported) failed(GatewayConnectionFailure.UNSUPPORTED_SERVER_VERSION)
                    else connected(GatewayGeneration())
                enableResult = GatewayResult.MalformedReply
            }
            val owner = owner(gateway)
            try {
                owner.connect(ServerProfile("server"))
                runCurrent()
                val disposition = SessionRecoveryDisposition.EXPLICIT_RETRY
                assertTrue(owner.observation.value.sessionState is SessionState.Unavailable)
                val failure = (owner.observation.value.sessionState as SessionState.Unavailable).reason
                assertEquals(disposition, failure.recoveryDisposition)
                advanceTimeBy(60.seconds)
                runCurrent()
                assertEquals(1, gateway.connectCalls)
            } finally {
                owner.shutdown()
            }
        }
    }

    @Test
    fun `profile replacement joins a suspended connect before starting its successor`() = runTest {
        val gateway = FakeProtocolGateway()
        val firstStarted = CompletableDeferred<Unit>()
        gateway.connectBehavior = {
            if (connectCalls == 1) {
                firstStarted.complete(Unit)
                awaitCancellation()
            }
            failed(GatewayConnectionFailure.UNSUPPORTED_SERVER_VERSION)
        }
        val owner = owner(gateway)

        owner.connect(ServerProfile("first"))
        runCurrent()
        firstStarted.await()
        val replacement = launch(start = CoroutineStart.UNDISPATCHED) {
            assertEquals(SessionCommandResult.STARTED, owner.connect(ServerProfile("second")))
        }
        runCurrent()
        replacement.join()
        runCurrent()

        assertEquals(2, gateway.connectCalls)
        assertEquals(1, gateway.maximumConcurrentConnects)
        owner.shutdown()
    }

    @Test
    fun `profile replacement and a different post-disconnect profile clear the prior catalog`() = runTest {
        val gateway = FakeProtocolGateway()
        val firstGeneration = GatewayGeneration()
        val secondGeneration = GatewayGeneration()
        gateway.connectResults += connected(firstGeneration)
        gateway.connectResults += failed(GatewayConnectionFailure.UNSUPPORTED_SERVER_VERSION)
        gateway.connectResults += connected(secondGeneration)
        gateway.connectResults += failed(GatewayConnectionFailure.UNSUPPORTED_SERVER_VERSION)
        val owner = owner(gateway)

        owner.connect(ServerProfile("first"))
        runCurrent()
        gateway.emitMetadata(
            MetadataEvent.ChannelAdded(firstGeneration, channelMetadata(id = 1)),
        )
        gateway.emitMetadata(MetadataEvent.EventAdded(firstGeneration, epgMetadata(1, 1)))
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(firstGeneration))
        runCurrent()
        assertEquals(listOf(1L), owner.currentCatalog().channels.map { it.id.value })
        assertEquals(listOf(1L), owner.currentEpgSnapshot().events.map { it.id.value })
        gateway.emitMetadata(MetadataEvent.DvrEntryAdded(firstGeneration, dvrMetadata(1)))
        runCurrent()
        assertEquals(listOf(1L), owner.currentDvrSnapshot().entries.map { it.id.value })

        owner.connect(ServerProfile("second"))
        runCurrent()
        assertEquals(
            SessionState.Unavailable(SessionFailure.SERVER_UPGRADE_REQUIRED),
            owner.observation.value.sessionState,
        )
        assertEquals(ChannelRepositoryState.Empty, owner.observation.value.channelState)
        assertEquals(EpgRepositoryState.Empty, owner.observation.value.epgState)
        assertEquals(DvrRepositoryState.Empty, owner.observation.value.dvrState)
        assertEquals(DvrConfigurationsState.Unknown, owner.observation.value.dvrConfigurationsState)
        assertEquals(DvrDiskSpaceState.Unknown, owner.observation.value.dvrDiskSpaceState)

        owner.connect(ServerProfile("first"))
        runCurrent()
        gateway.emitMetadata(
            MetadataEvent.ChannelAdded(secondGeneration, channelMetadata(id = 2)),
        )
        gateway.emitMetadata(MetadataEvent.EventAdded(secondGeneration, epgMetadata(2, 2)))
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(secondGeneration))
        runCurrent()
        assertEquals(listOf(2L), owner.currentCatalog().channels.map { it.id.value })
        assertEquals(listOf(2L), owner.currentEpgSnapshot().events.map { it.id.value })

        owner.disconnect()
        assertTrue(owner.observation.value.channelState is ChannelRepositoryState.Stale)
        assertTrue(owner.observation.value.epgState is EpgRepositoryState.Stale)
        assertTrue(owner.observation.value.dvrState is DvrRepositoryState.Stale)
        owner.connect(ServerProfile("third"))
        runCurrent()
        assertEquals(
            SessionState.Unavailable(SessionFailure.SERVER_UPGRADE_REQUIRED),
            owner.observation.value.sessionState,
        )
        assertEquals(ChannelRepositoryState.Empty, owner.observation.value.channelState)
        assertEquals(EpgRepositoryState.Empty, owner.observation.value.epgState)
        assertEquals(DvrRepositoryState.Empty, owner.observation.value.dvrState)
        owner.shutdown()
    }

    @Test
    fun `explicit disconnect retains snapshots only for the same normalized profile`() = runTest {
        val gateway = FakeProtocolGateway()
        val firstGeneration = GatewayGeneration()
        val secondGeneration = GatewayGeneration()
        gateway.connectResults += connected(firstGeneration)
        gateway.connectResults += connected(secondGeneration)
        val owner = owner(gateway)
        val initialProfile = ServerProfile(
            host = " server ",
            authentication = ServerAuthentication.Password(" user ", "secret"),
        )

        owner.connect(initialProfile)
        runCurrent()
        gateway.emitMetadata(MetadataEvent.ChannelAdded(firstGeneration, channelMetadata(id = 1)))
        gateway.emitMetadata(MetadataEvent.EventAdded(firstGeneration, epgMetadata(1, 1)))
        gateway.emitMetadata(MetadataEvent.DvrEntryAdded(firstGeneration, dvrMetadata(1)))
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(firstGeneration))
        runCurrent()

        owner.disconnect()

        assertEquals(SessionState.Disconnected, owner.observation.value.sessionState)
        assertTrue(owner.observation.value.channelState is ChannelRepositoryState.Stale)
        assertTrue(owner.observation.value.epgState is EpgRepositoryState.Stale)
        assertTrue(owner.observation.value.dvrState is DvrRepositoryState.Stale)
        assertEquals(
            RecordingProgressCapability.UNKNOWN,
            owner.observation.value.recordingProgressCapability,
        )

        owner.disconnect()

        assertEquals(
            SessionCommandResult.STARTED,
            owner.connect(
                ServerProfile(
                    host = "server",
                    authentication = ServerAuthentication.Password("user", "secret"),
                ),
            ),
        )
        runCurrent()

        assertEquals(SessionState.Synchronizing, owner.observation.value.sessionState)
        assertTrue(owner.observation.value.channelState is ChannelRepositoryState.Synchronizing)
        assertTrue(owner.observation.value.epgState is EpgRepositoryState.Synchronizing)
        assertTrue(owner.observation.value.dvrState is DvrRepositoryState.Synchronizing)
        assertTrue(
            owner.observation.value.dvrConfigurationsState is DvrConfigurationsState.Synchronizing,
        )
        assertTrue(owner.observation.value.dvrDiskSpaceState is DvrDiskSpaceState.Synchronizing)
        assertEquals(listOf(1L), owner.observedCatalog().channels.map { channel -> channel.id.value })
        assertEquals(listOf(1L), owner.observedEpgSnapshot().events.map { event -> event.id.value })
        assertEquals(listOf(1L), owner.observedDvrSnapshot().entries.map { entry -> entry.id.value })

        owner.shutdown()
        assertEquals(ChannelRepositoryState.Empty, owner.observation.value.channelState)
        assertEquals(EpgRepositoryState.Empty, owner.observation.value.epgState)
        assertEquals(DvrRepositoryState.Empty, owner.observation.value.dvrState)
        assertEquals(DvrConfigurationsState.Unknown, owner.observation.value.dvrConfigurationsState)
        assertEquals(DvrDiskSpaceState.Unknown, owner.observation.value.dvrDiskSpaceState)
    }

    @Test
    fun `credential change after disconnect clears retained snapshots`() = runTest {
        val gateway = FakeProtocolGateway()
        val generation = GatewayGeneration()
        gateway.connectResults += connected(generation)
        gateway.connectResults += failed(GatewayConnectionFailure.UNSUPPORTED_SERVER_VERSION)
        val owner = owner(gateway)
        val original = ServerProfile(
            host = "server",
            authentication = ServerAuthentication.Password("user", "secret"),
        )

        owner.connect(original)
        runCurrent()
        gateway.emitMetadata(MetadataEvent.ChannelAdded(generation, channelMetadata(id = 1)))
        gateway.emitMetadata(MetadataEvent.EventAdded(generation, epgMetadata(1, 1)))
        gateway.emitMetadata(MetadataEvent.DvrEntryAdded(generation, dvrMetadata(1)))
        gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
        runCurrent()
        owner.disconnect()

        assertEquals(
            SessionCommandResult.STARTED,
            owner.connect(
                ServerProfile(
                    host = "server",
                    authentication = ServerAuthentication.Password("user", "different"),
                ),
            ),
        )
        runCurrent()

        assertEquals(
            SessionState.Unavailable(SessionFailure.SERVER_UPGRADE_REQUIRED),
            owner.observation.value.sessionState,
        )
        assertEquals(ChannelRepositoryState.Empty, owner.observation.value.channelState)
        assertEquals(EpgRepositoryState.Empty, owner.observation.value.epgState)
        assertEquals(DvrRepositoryState.Empty, owner.observation.value.dvrState)
        assertEquals(DvrConfigurationsState.Unknown, owner.observation.value.dvrConfigurationsState)
        assertEquals(DvrDiskSpaceState.Unknown, owner.observation.value.dvrDiskSpaceState)
        owner.shutdown()
    }

    @Test
    fun `same normalized profile is a no-op while credential changes replace it`() = runTest {
        val gateway = FakeProtocolGateway().apply {
            defaultConnectResult = failed(GatewayConnectionFailure.UNSUPPORTED_SERVER_VERSION)
        }
        val owner = owner(gateway)
        val original = ServerProfile(
            host = " server ",
            authentication = ServerAuthentication.Password(" user ", "secret"),
        )

        owner.connect(original)
        runCurrent()
        assertEquals(
            SessionCommandResult.NO_CHANGE,
            owner.connect(
                ServerProfile(
                    host = "server",
                    authentication = ServerAuthentication.Password("user", "secret"),
                ),
            ),
        )
        assertEquals(
            SessionCommandResult.STARTED,
            owner.connect(
                ServerProfile(
                    host = "server",
                    authentication = ServerAuthentication.Password("user", "different"),
                ),
            ),
        )
        runCurrent()
        assertEquals(2, gateway.connectCalls)
        owner.shutdown()
    }

    @Test
    fun `disconnect is reusable and shutdown is exactly ordered and idempotent`() = runTest {
        val order = mutableListOf<String>()
        val gateway = FakeProtocolGateway(order).apply {
            defaultConnectResult = failed(GatewayConnectionFailure.UNSUPPORTED_SERVER_VERSION)
        }
        val owner = owner(gateway, RecordingSessionChildren(order))

        owner.connect(ServerProfile("server"))
        runCurrent()
        owner.disconnect()
        owner.disconnect()
        assertEquals(SessionState.Disconnected, owner.observation.value.sessionState)
        assertEquals(SessionCommandResult.STARTED, owner.connect(ServerProfile("server")))
        runCurrent()

        order.clear()
        owner.shutdown()
        owner.shutdown()

        assertEquals(
            listOf("admission.stop", "epg.join", "subscriptions.join", "disconnect", "shutdown"),
            order,
        )
        assertEquals(SessionState.Disconnected, owner.observation.value.sessionState)
        assertEquals(SessionCommandResult.SHUT_DOWN, owner.connect(ServerProfile("other")))
        assertEquals(SessionCommandResult.SHUT_DOWN, owner.retry())
    }

    @Test
    fun `admitted disconnect finishes after caller cancellation`() = runTest {
        val order = mutableListOf<String>()
        val releaseCleanup = CompletableDeferred<Unit>()
        val cleanupStarted = CompletableDeferred<Unit>()
        val children = BlockingSessionChildren(order, cleanupStarted, releaseCleanup)
        val gateway = FakeProtocolGateway(order).apply {
            defaultConnectResult = failed(GatewayConnectionFailure.UNSUPPORTED_SERVER_VERSION)
        }
        val owner = owner(gateway, children)
        owner.connect(ServerProfile("server"))
        runCurrent()

        var outcome: Throwable? = null
        val disconnect = launch(start = CoroutineStart.UNDISPATCHED) {
            outcome = runCatching { owner.disconnect() }.exceptionOrNull()
        }
        cleanupStarted.await()
        disconnect.cancel()
        releaseCleanup.complete(Unit)
        runCurrent()
        disconnect.join()
        assertTrue(outcome is CancellationException, "Cancelled caller must not observe a normal return")

        assertEquals(SessionState.Disconnected, owner.observation.value.sessionState)
        assertTrue("disconnect" in order, "Admitted disconnect did not close the gateway")
        assertEquals(SessionCommandResult.STARTED, owner.connect(ServerProfile("server")))
        runCurrent()
        owner.shutdown()
    }

    @Test
    fun `failed replacement or retry teardown does not retain an active profile`() = runTest {
        for (retry in listOf(false, true)) {
            val gateway = FakeProtocolGateway()
            var failCleanup = true
            val children = object : SessionChildren by SessionChildren.None {
                override suspend fun cancelAndJoinBackgroundEnrichment() {
                    if (failCleanup) {
                        failCleanup = false
                        error("Synthetic cleanup failure")
                    }
                }
            }
            val owner = owner(gateway, children)
            val profile = ServerProfile("fixture")
            try {
                owner.connect(profile)
                runCurrent()
                val result = runCatching {
                    if (retry) owner.retry() else owner.connect(ServerProfile("other"))
                }
                assertTrue(result.isFailure)
                assertEquals(SessionCommandResult.STARTED, owner.connect(profile))
            } finally {
                owner.shutdown()
            }
        }
    }

    @Test
    fun `retry is a no-op throughout the next automatic connection attempt`() = runTest {
        val connecting = CompletableDeferred<Unit>()
        val gateway = FakeProtocolGateway()
        var attempts = 0
        gateway.connectBehavior = {
            if (++attempts == 1) failed(GatewayConnectionFailure.SERVER_UNREACHABLE)
            else {
                connecting.complete(Unit)
                awaitCancellation()
            }
        }
        val owner = owner(gateway)
        try {
            owner.connect(ServerProfile("fixture"))
            runCurrent()
            advanceTimeBy(1.seconds)
            runCurrent()
            connecting.await()
            assertEquals(SessionCommandResult.NO_CHANGE, owner.retry())
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `explicit retry preserves the selected profile for a later retry`() = runTest {
        val owner = owner(FakeProtocolGateway())
        try {
            owner.connect(ServerProfile("fixture"))
            runCurrent()
            assertEquals(SessionCommandResult.STARTED, owner.retry())
            runCurrent()
            assertEquals(SessionCommandResult.STARTED, owner.retry())
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `admitted replacement retry and shutdown propagate caller cancellation`() = runTest {
        for (command in listOf("connect", "retry", "shutdown")) {
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val gateway = FakeProtocolGateway()
            val owner = owner(gateway, BlockingSessionChildren(mutableListOf(), started, release))
            try {
                owner.connect(ServerProfile("fixture"))
                runCurrent()
                var outcome: Throwable? = null
                val caller = launch(start = CoroutineStart.UNDISPATCHED) {
                    outcome = runCatching {
                        when (command) {
                            "connect" -> owner.connect(ServerProfile("other"))
                            "retry" -> owner.retry()
                            else -> owner.shutdown()
                        }
                    }.exceptionOrNull()
                }
                started.await()
                caller.cancel()
                release.complete(Unit)
                caller.join()
                assertTrue(outcome is CancellationException, "Cancelled caller must not observe a normal return")
            } finally {
                release.complete(Unit)
                owner.shutdown()
            }
        }
    }

    @Test
    fun `admission stop failures reach disconnect and shutdown callers`() = runTest {
        for (shutdown in listOf(false, true)) for (firstStage in listOf(false, true)) {
            val failure = IllegalStateException("Synthetic admission failure")
            var fail = false
            val mutations = object : DvrMutationLifecycle by DvrMutationLifecycle.None {
                override fun stopAdmission(connectionRetired: Boolean) {
                    if (fail && firstStage) throw failure
                }
            }
            val children = object : SessionChildren by SessionChildren.None {
                override fun stopAdmission() {
                    if (fail && !firstStage) throw failure
                }
            }
            val owner = owner(FakeProtocolGateway(), children, dvrMutations = mutations)
            try {
                owner.connect(ServerProfile("fixture"))
                runCurrent()
                fail = true
                val result = runCatching { if (shutdown) owner.shutdown() else owner.disconnect() }
                // Coroutine stack-trace recovery may hand the caller a copy, so compare type and message.
                val thrown = result.exceptionOrNull()
                assertTrue(thrown is IllegalStateException)
                assertEquals(failure.message, thrown?.message)
            } finally {
                fail = false
                // A completed shutdown replays its captured failure to every later shutdown caller.
                runCatching { owner.shutdown() }
            }
        }
    }

    @Test
    fun `ordinary transport loss after ready resets accumulated backoff`() = runTest {
        var generation = GatewayGeneration()
        var attempts = 0
        val gateway = FakeProtocolGateway().apply {
            connectBehavior = {
                if (++attempts < 3) failed(GatewayConnectionFailure.SERVER_UNREACHABLE)
                else {
                    generation = GatewayGeneration()
                    connected(generation)
                }
            }
        }
        val owner = owner(gateway)
        try {
            owner.connect(ServerProfile("fixture"))
            runCurrent()
            advanceTimeBy(3.seconds)
            runCurrent()
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
            gateway.emitFailure(GatewayConnectionFailureEvent(GatewayConnectionFailure.TRANSPORT_UNAVAILABLE, generation))
            runCurrent()
            advanceTimeBy(1.seconds)
            runCurrent()
            assertEquals(4, gateway.connectCalls)
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `automatic loss exposes an admission stop failure instead of retrying normally`() = runTest {
        val generation = GatewayGeneration()
        val gateway = FakeProtocolGateway().apply { defaultConnectResult = connected(generation) }
        var fail = false
        val children = object : SessionChildren by SessionChildren.None {
            override fun stopAdmission() {
                if (fail) {
                    fail = false
                    error("Synthetic admission failure")
                }
            }
        }
        val owner = owner(gateway, children)
        try {
            owner.connect(ServerProfile("fixture"))
            runCurrent()
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
            fail = true
            gateway.emitFailure(GatewayConnectionFailureEvent(GatewayConnectionFailure.TRANSPORT_UNAVAILABLE, generation))
            runCurrent()
            assertEquals(SessionState.Unavailable(SessionFailure.UNEXPECTED_FAILURE), owner.observation.value.sessionState)
        } finally {
            owner.shutdown()
        }
    }

    @Test
    fun `artwork completing after generation retirement reports a connection change`(
        @org.junit.jupiter.api.io.TempDir root: File,
    ) = runTest {
        val generation = GatewayGeneration()
        val gateway = FakeProtocolGateway().apply { defaultConnectResult = connected(generation) }
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val children = object : SessionChildren by SessionChildren.None {
            override suspend fun loadArtwork(currentSession: CurrentSessionObservation, artworkId: ArtworkId): ArtworkLoadResult {
                started.complete(Unit)
                release.await()
                return ArtworkLoadResult.Available(at.bernhardberger.tvheadend.sdk.core.ArtworkContent.create(byteArrayOf(1)))
            }
        }
        // A real artwork cache under a temporary root: a regression that serves stale artwork stores it there.
        val owner = owner(
            gateway, children,
            cacheRuntime = MetadataCacheRuntime(
                at.bernhardberger.tvheadend.sdk.core.cache.FileMetadataCacheStore(root),
                MetadataCachePolicy.create(root), StandardTestDispatcher(testScheduler), Clock.System,
            ),
        )
        try {
            owner.connect(ServerProfile("fixture"))
            runCurrent()
            gateway.emitMetadata(MetadataEvent.InitialSyncCompleted(generation))
            runCurrent()
            val proof = requireNotNull(owner.observation.value.currentSession)
            val artwork = async { owner.artwork.loadArtwork(proof, ArtworkId(1)) }
            started.await()
            owner.disconnect()
            release.complete(Unit)
            assertEquals(ArtworkLoadResult.Unavailable(TvheadendFailure.CONNECTION_CHANGED), artwork.await())
        } finally {
            release.complete(Unit)
            owner.shutdown()
        }
    }

    @Test
    fun `shutdown completes later stages and all callers when one stage fails`() = runTest {
        val order = mutableListOf<String>()
        val gateway = FakeProtocolGateway(order)
        val owner = owner(gateway, ThrowingSessionChildren(order))

        val first = runCatching { owner.shutdown() }
        val second = runCatching { owner.shutdown() }

        assertTrue(first.isFailure, "Shutdown failure was not reported")
        assertTrue(second.isFailure, "Concurrent shutdown result was not retained")
        assertEquals(
            listOf("admission.stop", "epg.join", "subscriptions.join", "disconnect", "shutdown"),
            order,
        )
        assertEquals(SessionCommandResult.SHUT_DOWN, owner.connect(ServerProfile("server")))
    }

    @Test
    fun `profiles and authentication validate normalize and redact secrets`() {
        val authentication = ServerAuthentication.Password(" user ", " exact password ")
        val profile = ServerProfile(" server ", authentication = authentication)

        assertTrue(profile.host == "server", "Host normalization failed")
        assertTrue(authentication.username == "user", "Username normalization failed")
        assertTrue(authentication.password == " exact password ", "Password preservation failed")
        assertTrue(profile.toString() == "ServerProfile(<redacted>)", "Profile rendering was not redacted")
        assertTrue(
            authentication.toString() == "ServerAuthentication.Password(<redacted>)",
            "Authentication rendering was not redacted",
        )
        assertFalse(profile.toString().contains("server"), "Profile rendering exposed its host")
        assertFalse(authentication.toString().contains("user"), "Authentication rendering exposed a username")
    }

    @Test
    fun `password credential accessors are hidden from Java source`() {
        val exposedStringAccessor = ServerAuthentication.Password::class.java.declaredMethods.any { method ->
            method.parameterCount == 0 &&
                method.returnType == String::class.java &&
                method.name != "toString" &&
                !method.isSynthetic
        }

        assertFalse(exposedStringAccessor, "Credential accessors must be JVM-synthetic")
    }

    private fun TestScope.cacheRuntime(store: MetadataCacheStore): MetadataCacheRuntime = MetadataCacheRuntime(
        store, MetadataCachePolicy.create(cacheRoot), StandardTestDispatcher(testScheduler), Clock.System,
    )

    private fun TestScope.virtualClockCacheRuntime(store: MetadataCacheStore): MetadataCacheRuntime = MetadataCacheRuntime(
        store, MetadataCachePolicy.create(cacheRoot), StandardTestDispatcher(testScheduler),
        object : Clock {
            override fun now(): Instant = Instant.fromEpochMilliseconds(testScheduler.currentTime)
        },
    )

    private fun TestScope.owner(
        gateway: FakeProtocolGateway,
        children: SessionChildren = SessionChildren.None,
        metadata: PhaseOneSessionMetadata = PhaseOneSessionMetadata(),
        dvrMutations: DvrMutationLifecycle = DvrMutationLifecycle.None,
        dvrProgress: DvrProgressLifecycle = DvrProgressLifecycle.None,
        defaultDispatcher: CoroutineDispatcher = StandardTestDispatcher(testScheduler),
        beforeDvrCapabilityPublication: suspend (Boolean) -> Unit = {},
        cacheRuntime: MetadataCacheRuntime? = null,
    ): ConnectionOwner = ConnectionOwner(
        gateway = gateway,
        metadata = metadata,
        children = children,
        dvrMutations = dvrMutations,
        dvrProgress = dvrProgress,
        defaultDispatcher = defaultDispatcher,
        cacheRuntime = cacheRuntime,
        backoff = ExponentialReconnectBackoff(nextJitter = { 0.5 }),
        beforeDvrCapabilityPublication = beforeDvrCapabilityPublication,
    )
}

private class InMemoryMetadataCacheStore(
    var catalog: ChannelCatalog?,
    var epg: EpgSnapshot?,
    private val beforeLoad: suspend () -> Unit = {},
) : MetadataCacheStore {
    override suspend fun clear(namespace: CacheNamespace) = clear()
    var beforeEpgLoad: suspend () -> Unit = {}
    val writes = mutableListOf<Any>()
    val writtenNamespaces = mutableSetOf<CacheNamespace>()
    val epgWrites = mutableListOf<Pair<CacheNamespace, EpgSnapshot>>()
    var cleared = false
    var epgLoads = 0

    override suspend fun loadCatalog(namespace: CacheNamespace, notBefore: Instant): CachedCatalog? {
        beforeLoad()
        return catalog?.let { CachedCatalog(it) }
    }

    override suspend fun loadEpg(namespace: CacheNamespace, notBefore: Instant): CachedEpg? {
        epgLoads++
        beforeEpgLoad()
        return epg?.let { CachedEpg(it) }
    }

    override suspend fun storeCatalog(namespace: CacheNamespace, catalog: CachedCatalog, storedAt: Instant) {
        writes += catalog.catalog
        writtenNamespaces += namespace
        this.catalog = catalog.catalog
    }

    override suspend fun storeEpg(namespace: CacheNamespace, snapshot: CachedEpg, storedAt: Instant) {
        writes += snapshot.snapshot
        epgWrites += namespace to snapshot.snapshot
        writtenNamespaces += namespace
        epg = snapshot.snapshot
    }

    override suspend fun clear() {
        cleared = true
        catalog = null
        epg = null
    }

    override suspend fun statistics(): CacheStatistics = CacheStatistics.EMPTY
}

/** Delays one namespace's catalog restore until its gate completes, like an uninterruptible disk read. */
private class GatedMetadataCacheStore(private val delegate: MetadataCacheStore) : MetadataCacheStore by delegate {
    val gates = mutableMapOf<CacheNamespace, CompletableDeferred<Unit>>()

    override suspend fun loadCatalog(namespace: CacheNamespace, notBefore: Instant): CachedCatalog? {
        gates[namespace]?.let { gate -> withContext(NonCancellable) { gate.await() } }
        return delegate.loadCatalog(namespace, notBefore)
    }
}

private fun ConnectionOwner.currentCatalog(): ChannelCatalog =
    (observation.value.channelState as ChannelRepositoryState.Current).catalog

private fun ConnectionOwner.currentEpgSnapshot(): EpgSnapshot =
    (observation.value.epgState as EpgRepositoryState.Current).snapshot

private fun ConnectionOwner.currentDvrSnapshot(): DvrSnapshot =
    (observation.value.dvrState as DvrRepositoryState.Current).snapshot

private fun ConnectionOwner.observedCatalog(): ChannelCatalog = when (
    val state = observation.value.channelState
) {
    ChannelRepositoryState.Empty -> error("No observed channel catalog")
    is ChannelRepositoryState.Synchronizing -> requireNotNull(state.staleCatalog)
    is ChannelRepositoryState.Current -> state.catalog
    is ChannelRepositoryState.Stale -> state.catalog
}

private fun ConnectionOwner.observedEpgSnapshot(): EpgSnapshot = when (
    val state = observation.value.epgState
) {
    EpgRepositoryState.Empty -> error("No observed EPG snapshot")
    is EpgRepositoryState.Synchronizing -> requireNotNull(state.staleSnapshot)
    is EpgRepositoryState.Current -> state.snapshot
    is EpgRepositoryState.Stale -> state.snapshot
}

private fun ConnectionOwner.observedDvrSnapshot(): DvrSnapshot = when (
    val state = observation.value.dvrState
) {
    DvrRepositoryState.Empty -> error("No observed DVR snapshot")
    is DvrRepositoryState.Synchronizing -> requireNotNull(state.staleSnapshot)
    is DvrRepositoryState.Current -> state.snapshot
    is DvrRepositoryState.Stale -> state.snapshot
}

private fun channelMetadata(id: Long): GatewayChannelMetadata = GatewayChannelMetadata(
    id = ChannelId(id),
    name = null,
    uuid = null,
    number = null,
    numberMinor = null,
    icon = null,
    currentEventId = null,
    nextEventId = null,
    services = null,
    tagIds = null,
)

private fun epgMetadata(id: Long, channelId: Long): GatewayEpgEvent = GatewayEpgEvent(
    id = EventId(id),
    channelId = ChannelId(channelId),
    start = Instant.fromEpochSeconds(10),
    stop = Instant.fromEpochSeconds(20),
)

private fun dvrMetadata(id: Long): GatewayDvrEntry = GatewayDvrEntry(
    id = DvrEntryId(id),
    title = "entry",
)

private class ConnectionFailureCase(
    internal val gatewayFailure: GatewayConnectionFailure,
    internal val sessionFailure: SessionFailure,
    internal val retryResult: SessionCommandResult,
)

private class SynchronizationFailureCase(
    internal val gatewayResult: GatewayResult<Unit>,
    internal val operationFailure: TvheadendFailure,
    internal val retryResult: SessionCommandResult,
)

private fun connected(
    generation: GatewayGeneration,
    streaming: Boolean? = null,
    dvrAccess: Boolean? = null,
    protocolVersion: Int? = 43,
): GatewayConnectResult.Connected = GatewayConnectResult.Connected(
    GatewayConnection(
        generation = generation,
        protocolVersion = protocolVersion?.toLong(),
        dvrAccess = dvrAccess,
        serverFacts = GatewayServerFacts(
            serverName = null,
            serverVersion = null,
            webRoot = null,
            language = null,
            serverCapabilities = null,
            apiVersion = null,
            admin = null,
            streaming = streaming,
            dvr = null,
            failedDvr = null,
            anonymous = null,
            limitAll = null,
            limitDvr = null,
            limitStreaming = null,
            uiLevel = null,
            uiLanguage = null,
        ),
    ),
)

private fun failed(failure: GatewayConnectionFailure): GatewayConnectResult.Failed =
    GatewayConnectResult.Failed(failure)

private class FakeProtocolGateway(
    private val order: MutableList<String> = mutableListOf(),
) : ProtocolGateway {
    private val metadataEvents = MutableSharedFlow<MetadataEvent>()
    private val failureResults = IdentityHashMap<GatewayGeneration, CompletableDeferred<GatewayConnectionFailure>>()
    private val liveGenerations = Collections.newSetFromMap(
        IdentityHashMap<GatewayGeneration, Boolean>(),
    )
    private var concurrentConnects = 0
    private var liveCommitCalls = 0
    private val retirementFailures = IdentityHashMap<GatewayGeneration, GatewayConnectionFailure>()

    internal val connectResults = ArrayDeque<GatewayConnectResult>()
    internal var defaultConnectResult: GatewayConnectResult =
        failed(GatewayConnectionFailure.TRANSPORT_UNAVAILABLE)
    internal var enableResult: GatewayResult<Unit> = GatewayResult.Ok(Unit)
    internal var enableBehavior: (suspend () -> GatewayResult<Unit>)? = null
    internal var connectBehavior: (suspend FakeProtocolGateway.() -> GatewayConnectResult)? = null
    internal var queryBehavior: suspend (
        GatewayGeneration,
        ChannelId,
        Instant,
    ) -> GatewayResult<List<GatewayEpgQueryEvent>> = { _, _, _ -> GatewayResult.Ok(emptyList()) }
    internal var dvrConfigsBehavior: suspend (
        GatewayGeneration,
    ) -> GatewayResult<List<DvrConfiguration>> = { GatewayResult.Ok(emptyList()) }
    internal var diskSpaceBehavior: suspend (
        GatewayGeneration,
    ) -> GatewayResult<DvrDiskSpace> = { GatewayResult.Ok(DvrDiskSpace(1, 2, 3)) }
    internal var scheduleDvrBehavior: suspend (
        GatewayGeneration,
        DvrScheduleRequest,
    ) -> GatewayResult<DvrEntryId> = { _, _ -> GatewayResult.NotSupported }
    internal var updateDvrBehavior: suspend (
        GatewayGeneration,
        DvrEntryId,
        DvrEntryUpdate,
        String?,
    ) -> GatewayResult<Unit> = { _, _, _, _ -> GatewayResult.NotSupported }
    internal var reportDvrProgressBehavior: suspend (
        GatewayGeneration,
        DvrEntryId,
        DvrPlaybackProgress,
    ) -> GatewayResult<Unit> = { _, _, _ -> GatewayResult.NotSupported }
    internal var progressReportCount: Int = 0
    internal var connectCalls: Int = 0
    internal var artworkCalls: Int = 0
    internal var subscriptionEvents: Flow<SubscriptionEvent> = emptyFlow()
    internal var subscribeResult: SubscriptionOperationResult<SubscriptionConfirmation> =
        SubscriptionOperationResult.Failed(TvheadendFailure.TRANSPORT_UNAVAILABLE)
    internal var unsubscribeBehavior: suspend () -> SubscriptionOperationResult<Unit> = {
        SubscriptionOperationResult.Failed(TvheadendFailure.TRANSPORT_UNAVAILABLE)
    }

    override suspend fun loadArtwork(
        generation: GatewayGeneration,
        id: at.bernhardberger.tvheadend.sdk.core.ArtworkId,
    ): GatewayResult<ByteArray> {
        artworkCalls++
        return GatewayResult.Ok(byteArrayOf(1, 2, 3))
    }
    internal var maximumConcurrentConnects: Int = 0
    internal var invalidateOnReadyCommit: Boolean = false
    internal var beforeReadyCommit: () -> Unit = {}
    internal var readyCommitResult: Boolean? = null

    override val connectionState: MutableStateFlow<GatewayState> =
        MutableStateFlow(GatewayState.Disconnected)
    override val metadata: Flow<MetadataEvent> = flow {
        order += "metadata.collect"
        metadataEvents.collect { emit(it) }
    }
    override suspend fun awaitConnectionFailure(generation: GatewayGeneration): GatewayConnectionFailure {
        order += "failures.collect"
        val failure = failureResults.getOrPut(generation) { CompletableDeferred() }.await()
        retirementFailures.putIfAbsent(generation, failure)
        return checkNotNull(retirementFailures[generation])
    }

    override suspend fun connect(server: ServerConfiguration): GatewayConnectResult {
        order += "connect"
        connectCalls += 1
        concurrentConnects += 1
        maximumConcurrentConnects = maxOf(maximumConcurrentConnects, concurrentConnects)
        return try {
            val result = connectBehavior?.invoke(this)
                ?: connectResults.removeFirstOrNull()
                ?: defaultConnectResult
            if (result is GatewayConnectResult.Connected) {
                liveGenerations += result.connection.generation
            }
            result
        } finally {
            concurrentConnects -= 1
        }
    }

    override suspend fun disconnect() {
        order += "disconnect"
        liveGenerations.clear()
    }

    override suspend fun shutdown() {
        order += "shutdown"
        liveGenerations.clear()
    }

    override fun <T> commitIfLive(
        generation: GatewayGeneration,
        block: () -> T,
    ): T? {
        liveCommitCalls += 1
        val call = liveCommitCalls
        if (invalidateOnReadyCommit && liveCommitCalls == 3) {
            liveGenerations.remove(generation)
        }
        if (call == 3) beforeReadyCommit()
        return if (generation in liveGenerations) {
            block().also { result ->
                if (call == 3 && result is Boolean) readyCommitResult = result
            }
        } else {
            null
        }
    }

    override suspend fun enableInitialMetadata(
        generation: GatewayGeneration,
    ): GatewayResult<Unit> {
        order += "enable"
        return enableBehavior?.invoke() ?: enableResult
    }

    override suspend fun queryEpg(
        generation: GatewayGeneration,
        channelId: ChannelId,
        maxTime: Instant,
    ): GatewayResult<List<GatewayEpgQueryEvent>> {
        order += "epg.query"
        return queryBehavior(generation, channelId, maxTime)
    }

    override suspend fun getDvrConfigs(
        generation: GatewayGeneration,
    ): GatewayResult<List<DvrConfiguration>> {
        order += "dvr.configs"
        return dvrConfigsBehavior(generation)
    }

    override suspend fun getDiskSpace(
        generation: GatewayGeneration,
    ): GatewayResult<DvrDiskSpace> {
        order += "dvr.disk"
        return diskSpaceBehavior(generation)
    }

    override suspend fun getDvrCutpoints(
        generation: GatewayGeneration,
        id: DvrEntryId,
    ): GatewayResult<List<DvrCutpoint>> = GatewayResult.NotSupported

    override suspend fun scheduleDvrEntry(
        generation: GatewayGeneration,
        request: DvrScheduleRequest,
    ): GatewayResult<DvrEntryId> {
        order += "dvr.schedule"
        return scheduleDvrBehavior(generation, request)
    }

    override suspend fun updateDvrEntry(
        generation: GatewayGeneration,
        id: DvrEntryId,
        update: DvrEntryUpdate,
        configName: String?,
    ): GatewayResult<Unit> = updateDvrBehavior(generation, id, update, configName)

    override suspend fun stopDvrEntry(
        generation: GatewayGeneration,
        id: DvrEntryId,
    ): GatewayResult<Unit> = GatewayResult.NotSupported

    override suspend fun cancelDvrEntry(
        generation: GatewayGeneration,
        id: DvrEntryId,
    ): GatewayResult<Unit> = GatewayResult.NotSupported

    override suspend fun deleteDvrEntry(
        generation: GatewayGeneration,
        id: DvrEntryId,
    ): GatewayResult<Unit> = GatewayResult.NotSupported

    override suspend fun createAutorecRule(
        generation: GatewayGeneration,
        request: AutorecRuleCreate,
    ): GatewayResult<AutorecRuleId> = GatewayResult.NotSupported

    override suspend fun updateAutorecRule(
        generation: GatewayGeneration,
        id: AutorecRuleId,
        update: AutorecRuleUpdate,
    ): GatewayResult<Unit> = GatewayResult.NotSupported

    override suspend fun deleteAutorecRule(
        generation: GatewayGeneration,
        id: AutorecRuleId,
    ): GatewayResult<Unit> = GatewayResult.NotSupported

    override suspend fun createTimerecRule(
        generation: GatewayGeneration,
        request: TimerecRuleCreate,
    ): GatewayResult<TimerecRuleId> = GatewayResult.NotSupported

    override suspend fun updateTimerecRule(
        generation: GatewayGeneration,
        id: TimerecRuleId,
        update: TimerecRuleUpdate,
    ): GatewayResult<Unit> = GatewayResult.NotSupported

    override suspend fun deleteTimerecRule(
        generation: GatewayGeneration,
        id: TimerecRuleId,
    ): GatewayResult<Unit> = GatewayResult.NotSupported

    override suspend fun reportDvrProgress(
        generation: GatewayGeneration,
        id: DvrEntryId,
        progress: DvrPlaybackProgress,
    ): GatewayResult<Unit> {
        progressReportCount += 1
        return reportDvrProgressBehavior(generation, id, progress)
    }

    override suspend fun openRecordingFile(
        generation: GatewayGeneration,
        id: DvrEntryId,
    ): GatewayResult<GatewayRecordingFile> = GatewayResult.NotSupported

    override suspend fun seekRecordingFile(
        generation: GatewayGeneration,
        file: GatewayRecordingFile,
        position: Long,
    ): GatewayResult<Long> = GatewayResult.NotSupported

    override suspend fun readRecordingFile(
        generation: GatewayGeneration,
        file: GatewayRecordingFile,
        position: Long,
        destination: ByteArray,
        destinationOffset: Int,
        length: Int,
    ): GatewayResult<Int> = GatewayResult.NotSupported

    override suspend fun closeRecordingFile(
        generation: GatewayGeneration,
        file: GatewayRecordingFile,
    ): GatewayResult<Unit> = GatewayResult.NotSupported

    override fun subscription(
        generation: GatewayGeneration,
        id: SubscriptionId,
    ): Flow<SubscriptionEvent> = subscriptionEvents

    override suspend fun subscribe(
        generation: GatewayGeneration,
        id: SubscriptionId,
        channelId: ChannelId,
        timeshiftPeriod: Duration,
    ): SubscriptionOperationResult<SubscriptionConfirmation> =
        subscribeResult

    override suspend fun skipSubscription(
        generation: GatewayGeneration,
        id: SubscriptionId,
        target: SubscriptionSeekTarget,
    ): SubscriptionOperationResult<Unit> = SubscriptionOperationResult.Failed(TvheadendFailure.TRANSPORT_UNAVAILABLE)

    override suspend fun unsubscribe(
        generation: GatewayGeneration,
        id: SubscriptionId,
    ): SubscriptionOperationResult<Unit> = unsubscribeBehavior()

    internal suspend fun emitMetadata(event: MetadataEvent) {
        metadataEvents.emit(event)
    }

    internal suspend fun emitFailure(event: GatewayConnectionFailureEvent) {
        event.generation?.let {
            liveGenerations.remove(it)
            failureResults.getOrPut(it) { CompletableDeferred() }.complete(event.failure)
        }
    }

    internal fun retire(event: GatewayConnectionFailureEvent) {
        event.generation?.let {
            liveGenerations.remove(it)
            retirementFailures.putIfAbsent(it, event.failure)
            failureResults.getOrPut(it) { CompletableDeferred() }.complete(event.failure)
        }
    }

    override suspend fun retirementFailure(generation: GatewayGeneration): GatewayConnectionFailure? {
        retirementFailures[generation]?.let { return it }
        val result = failureResults[generation]?.takeIf { it.isCompleted } ?: return null
        val failure = result.await()
        retirementFailures.putIfAbsent(generation, failure)
        return retirementFailures[generation]
    }
}

private class RecordingSessionChildren(
    private val order: MutableList<String>,
) : SessionChildren {
    override suspend fun open(
        generation: GatewayGeneration,
        channelId: SubscriptionChannelId,
        consumer: SubscriptionEventConsumer,
        options: SubscriptionOptions,
    ): SubscriptionOpenResult = SubscriptionOpenResult.NotReady

    override fun bindGeneration(generation: GatewayGeneration) {
        order += "generation.bind"
    }

    override fun startLiveAdmission(
        generation: GatewayGeneration,
        streamingAccess: CapabilityAccess,
    ): Boolean {
        order += "admission.start"
        return true
    }

    override fun stopAdmission() {
        order += "admission.stop"
    }

    override fun prepareBackgroundEnrichment(
        generation: GatewayGeneration,
        onDvrCapabilitiesChanged: suspend (SessionCapabilitiesSnapshot) -> Unit,
    ): Boolean {
        order += "background.prepare"
        return true
    }

    override fun startBackgroundEnrichment(generation: GatewayGeneration): Boolean {
        order += "background.start"
        return true
    }

    override suspend fun cancelAndJoinBackgroundEnrichment() {
        order += "epg.join"
    }

    override suspend fun closeAndJoinSubscriptions() {
        order += "subscriptions.join"
    }
}

private class BlockingSessionChildren(
    private val order: MutableList<String>,
    private val cleanupStarted: CompletableDeferred<Unit>,
    private val releaseCleanup: CompletableDeferred<Unit>,
) : SessionChildren {
    override suspend fun open(
        generation: GatewayGeneration,
        channelId: SubscriptionChannelId,
        consumer: SubscriptionEventConsumer,
        options: SubscriptionOptions,
    ): SubscriptionOpenResult = SubscriptionOpenResult.NotReady

    override fun bindGeneration(generation: GatewayGeneration) = Unit

    override fun startLiveAdmission(
        generation: GatewayGeneration,
        streamingAccess: CapabilityAccess,
    ): Boolean = true

    override fun stopAdmission() {
        order += "admission.stop"
    }

    override suspend fun cancelAndJoinBackgroundEnrichment() {
        order += "epg.join"
        cleanupStarted.complete(Unit)
        releaseCleanup.await()
    }

    override suspend fun closeAndJoinSubscriptions() {
        order += "subscriptions.join"
    }
}

private class ThrowingSessionChildren(
    private val order: MutableList<String>,
) : SessionChildren {
    override suspend fun open(
        generation: GatewayGeneration,
        channelId: SubscriptionChannelId,
        consumer: SubscriptionEventConsumer,
        options: SubscriptionOptions,
    ): SubscriptionOpenResult = SubscriptionOpenResult.NotReady

    override fun bindGeneration(generation: GatewayGeneration) = Unit

    override fun startLiveAdmission(
        generation: GatewayGeneration,
        streamingAccess: CapabilityAccess,
    ): Boolean = true

    override fun stopAdmission() {
        order += "admission.stop"
    }

    override suspend fun cancelAndJoinBackgroundEnrichment() {
        order += "epg.join"
        error("fixed cleanup failure")
    }

    override suspend fun closeAndJoinSubscriptions() {
        order += "subscriptions.join"
    }
}
