@file:OptIn(
    SubscriptionInfrastructureApi::class,
    at.bernhardberger.tvheadend.sdk.playback.ExperimentalTvheadendApi::class,
)

package at.bernhardberger.tvheadend.sdk.core.session

import at.bernhardberger.tvheadend.sdk.core.AutorecRuleCreate
import at.bernhardberger.tvheadend.sdk.core.AutorecRuleId
import at.bernhardberger.tvheadend.sdk.core.AutorecRuleUpdate
import at.bernhardberger.tvheadend.sdk.core.ArtworkId
import at.bernhardberger.tvheadend.sdk.core.ArtworkLoadResult
import at.bernhardberger.tvheadend.sdk.core.CapabilityAccess
import at.bernhardberger.tvheadend.sdk.core.CurrentSessionObservation
import at.bernhardberger.tvheadend.sdk.core.EpgCoveragePolicy
import at.bernhardberger.tvheadend.sdk.core.EpgCoverageAcquisitionResult
import at.bernhardberger.tvheadend.sdk.core.EpgRepositoryState
import at.bernhardberger.tvheadend.sdk.core.SessionRegistry
import at.bernhardberger.tvheadend.sdk.core.DvrConfiguration
import at.bernhardberger.tvheadend.sdk.core.DvrCutpoint
import at.bernhardberger.tvheadend.sdk.core.DvrDiskSpace
import at.bernhardberger.tvheadend.sdk.core.DvrDiskSpaceState
import at.bernhardberger.tvheadend.sdk.core.DvrEntryId
import at.bernhardberger.tvheadend.sdk.core.DvrEntryState
import at.bernhardberger.tvheadend.sdk.core.DvrEntryUpdate
import at.bernhardberger.tvheadend.sdk.core.DvrPlaybackProgress
import at.bernhardberger.tvheadend.sdk.core.DvrScheduleRequest
import at.bernhardberger.tvheadend.sdk.core.RecordingProgressCapability
import at.bernhardberger.tvheadend.sdk.core.ServerCapabilities
import at.bernhardberger.tvheadend.sdk.core.SessionState
import at.bernhardberger.tvheadend.sdk.core.TimerecRuleCreate
import at.bernhardberger.tvheadend.sdk.core.TimerecRuleId
import at.bernhardberger.tvheadend.sdk.core.TimerecRuleUpdate
import at.bernhardberger.tvheadend.sdk.core.StreamProfile
import at.bernhardberger.tvheadend.sdk.core.StreamProfileId
import at.bernhardberger.tvheadend.sdk.core.StreamProfilesResult
import at.bernhardberger.tvheadend.sdk.core.gateway.ChannelId
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayChannelMetadata
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayConnectResult
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayConnectionFailure
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayEpgQueryEvent
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayEpgEvent
import at.bernhardberger.tvheadend.sdk.core.gateway.EventId
import at.bernhardberger.tvheadend.sdk.core.gateway.ServerTimeEstimate
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayDvrEntry
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayDvrFailure
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayDvrRecordingFile
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayDvrStats
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayGeneration
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayRecordingFile
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayResult
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayState
import at.bernhardberger.tvheadend.sdk.core.gateway.MetadataEvent
import at.bernhardberger.tvheadend.sdk.core.gateway.ProtocolGateway
import at.bernhardberger.tvheadend.sdk.core.gateway.ServerConfiguration
import at.bernhardberger.tvheadend.sdk.playback.LiveSubscriptionPriority
import at.bernhardberger.tvheadend.sdk.playback.RecordingFileResult
import at.bernhardberger.tvheadend.sdk.playback.SkipOutcome
import at.bernhardberger.tvheadend.sdk.playback.StreamIndex
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionChannelId
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionCondition
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionConfirmation
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionEvent
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionEventConsumer
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionId
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionInfrastructureApi
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionOpenResult
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionOperationResult
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionOptions
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionSeekResult
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionSeekTarget
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionState
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionStream
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionStreamType
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionTerminalReason
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionTermination
import at.bernhardberger.tvheadend.sdk.playback.TvheadendFailure
import java.util.IdentityHashMap
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.junit.jupiter.params.provider.CsvSource
import kotlin.time.Duration
import kotlin.time.Clock
import kotlin.time.TestTimeSource
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.time.TimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class SessionSubscriptionsTest {
    @Test
    fun `teardown settles acquisition queued before lazy enrichment starts`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        metadata.bindKnownChannels(generation, 1L)
        val clock = object : Clock {
            override fun now(): Instant = Instant.fromEpochSeconds(testScheduler.currentTime / 1_000L)
        }
        val children = PlaybackSessionChildren(gateway, metadata, StandardTestDispatcher(testScheduler), clock)
        children.bindGeneration(generation)
        children.prepareBackgroundEnrichment(generation) {}
        val currentSession = requireNotNull(metadata.observation.value.currentSession)
        val pending = backgroundScope.async {
            metadata.epgRepository.acquireCoverage(
                currentSession,
                at.bernhardberger.tvheadend.sdk.core.ChannelId(1L),
                clock.now() + 1.hours,
            )
        }
        runCurrent()

        children.cancelAndJoinBackgroundEnrichment()
        runCurrent()
        assertTrue(pending.isCompleted)
        assertSame(EpgCoverageAcquisitionResult.ObservationExpired, pending.await())
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `teardown detaches enrichment even for already covered acquisition`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        metadata.bindKnownChannels(generation, 1L)
        val through = Instant.fromEpochSeconds(3_600L)
        metadata.applySuccessfulEpgQuery(
            generation, requireNotNull(metadata.beginEpgQuery(generation, ChannelId(1L))), through, emptyList(),
        )
        val children = PlaybackSessionChildren(gateway, metadata, StandardTestDispatcher(testScheduler))
        children.bindGeneration(generation)
        children.prepareBackgroundEnrichment(generation) {}
        val currentSession = requireNotNull(metadata.observation.value.currentSession)

        children.cancelAndJoinBackgroundEnrichment()
        assertSame(EpgCoverageAcquisitionResult.ObservationExpired, metadata.epgRepository.acquireCoverage(
            currentSession, at.bernhardberger.tvheadend.sdk.core.ChannelId(1L), through,
        ))
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `cancelled enrichment teardown throws inside its caller`() = runTest {
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        metadata.bindKnownChannels(generation, 1L)
        val children = PlaybackSessionChildren(SubscriptionGateway(), metadata, StandardTestDispatcher(testScheduler))
        children.bindGeneration(generation)
        children.prepareBackgroundEnrichment(generation) {}
        val outcome = CompletableDeferred<Throwable?>()
        val caller = async {
            currentCoroutineContext().cancel()
            outcome.complete(runCatching { children.cancelAndJoinBackgroundEnrichment() }.exceptionOrNull())
        }
        caller.join()
        assertTrue(outcome.await() is CancellationException)
        children.closeAndJoinSubscriptions()
    }

    @ParameterizedTest
    @ValueSource(strings = ["subscription", "profiles", "recording", "growing", "artwork"])
    fun `pre cancelled caller throws instead of returning an API outcome`(operation: String) = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        metadata.bindCurrentRecording(generation, id = 5L, sizeBytes = 64L)
        metadata.publishSessionState(
            state = SessionState.Ready(ServerCapabilities.create(CapabilityAccess.ALLOWED, CapabilityAccess.ALLOWED)),
            progressCapability = RecordingProgressCapability.SUPPORTED,
            generation = generation,
        )
        val currentSession = requireNotNull(metadata.observation.value.currentSession)
        val children = PlaybackSessionChildren(gateway, metadata, StandardTestDispatcher(testScheduler))
        children.bindGeneration(generation)
        val lease = (children.bindGrowingRecording(generation, DvrEntryId(5L)) as RecordingFileResult.Ok).value
        val outcome = CompletableDeferred<Throwable?>()
        if (operation == "artwork") metadata.bindGeneration(GatewayGeneration())

        val caller = async {
            currentCoroutineContext().cancel()
            outcome.complete(runCatching {
                // Profiles and recording deliberately pass a retired generation: its fast rejection
                // path must still yield to the caller's cancellation.
                when (operation) {
                    "subscription" -> children.open(
                        generation, SubscriptionChannelId(1L), SubscriptionEventConsumer {}, SubscriptionOptions(),
                    )
                    "profiles" -> children.getStreamProfiles(GatewayGeneration(), currentSession)
                    "recording" -> children.openRecording(GatewayGeneration(), DvrEntryId(5L))
                    "growing" -> lease.open(0L)
                    "artwork" -> children.loadArtwork(currentSession, ArtworkId(1))
                }
            }.exceptionOrNull())
        }
        caller.join()
        assertTrue(outcome.await() is CancellationException)
        children.closeAndJoinSubscriptions()
    }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `stop admission fences a captured admission during channel lookup`(known: Boolean) = runTest {
        val gateway = SubscriptionGateway()
        val generation = GatewayGeneration()
        val metadata = PhaseOneSessionMetadata()
        metadata.bindKnownChannels(generation, 1L)
        lateinit var children: PlaybackSessionChildren
        val stoppingMetadata = object : SessionMetadata by metadata {
            override fun isKnownChannel(generation: GatewayGeneration, channelId: ChannelId): Boolean {
                children.stopAdmission()
                return known
            }
        }
        children = PlaybackSessionChildren(gateway, stoppingMetadata, StandardTestDispatcher(testScheduler))
        children.bindGeneration(generation)
        children.startLiveAdmission(generation, CapabilityAccess.ALLOWED)

        val pending = backgroundScope.async {
            children.open(generation, SubscriptionChannelId(1L), SubscriptionEventConsumer {}, SubscriptionOptions())
        }
        runCurrent()
        assertTrue(pending.isCompleted)
        assertSame(SubscriptionOpenResult.NotReady, pending.await())
        assertTrue(gateway.requestedTimeshiftPeriods.isEmpty())
        children.closeAndJoinSubscriptions()
    }

    @ParameterizedTest
    @ValueSource(longs = [0L, 64L])
    fun `growing lease opens at the known endpoint including an empty file`(size: Long) = runTest {
        val gateway = SubscriptionGateway()
        gateway.recordingOpenResult = GatewayResult.Ok(
            GatewayRecordingFile(handleId = 8L, sizeBytes = size, protocolVersion = 27),
        )
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        metadata.bindCurrentRecording(generation, id = 5L, sizeBytes = size)
        val children = PlaybackSessionChildren(gateway, metadata, StandardTestDispatcher(testScheduler))
        children.bindGeneration(generation)
        val lease = (children.bindGrowingRecording(generation, DvrEntryId(5L)) as RecordingFileResult.Ok).value

        val reader = lease.open(size)
        assertTrue(reader is RecordingFileResult.Ok)
        (reader as RecordingFileResult.Ok).value.close()
        children.closeAndJoinSubscriptions()
    }

    @ParameterizedTest
    @CsvSource("uuid,true", "entryPath,true", "fileId,true", "filePath,true", "fileStart,true",
        "uuid,false", "entryPath,false", "fileId,false", "filePath,false", "fileStart,false")
    fun `completed target retains and learns identity across omitted and restored fields`(
        field: String,
        initiallyKnown: Boolean,
    ) = runTest {
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        fun entry(value: Int): GatewayDvrEntry {
            fun <T> select(name: String, original: T, replacement: T, omitted: T? = null): T? = when {
                field != name || value == 1 -> original
                value == 2 -> replacement
                else -> omitted
            }
            val omittedText = if (value == 0) " " else null
            return GatewayDvrEntry(
                id = DvrEntryId(5L),
                uuid = select("uuid", "original", "replacement", omittedText),
                path = select("entryPath", "/original", "/replacement", omittedText),
                files = listOf(GatewayDvrRecordingFile(
                    fileId = select("fileId", 11L, 12L),
                    path = select("filePath", "/original", "/replacement", omittedText),
                    start = select("fileStart", Instant.fromEpochSeconds(1L), Instant.fromEpochSeconds(2L)),
                    stop = null,
                    sizeBytes = 64L,
                )),
                state = DvrEntryState.COMPLETED,
            )
        }
        metadata.bindGeneration(generation)
        metadata.acceptMetadata(MetadataEvent.DvrEntryAdded(generation, entry(if (initiallyKnown) 1 else 0)))
        metadata.acceptMetadata(MetadataEvent.InitialSyncCompleted(generation))
        metadata.publishSessionState(
            state = SessionState.Ready(ServerCapabilities.create(CapabilityAccess.ALLOWED, CapabilityAccess.ALLOWED)),
            progressCapability = RecordingProgressCapability.SUPPORTED,
            generation = generation,
        )
        val currentSession = requireNotNull(metadata.observation.value.currentSession)
        val target = (metadata.bindPlaybackRecording(generation, currentSession, DvrEntryId(5L)) as
            PlaybackRecordingLookup.Current).target

        listOf(1, 0, -1, 1).forEach { value ->
            metadata.acceptMetadata(MetadataEvent.DvrEntryUpdated(generation, entry(value)))
            assertTrue(metadata.currentPlaybackRecording(target) is PlaybackRecordingLookup.Current)
        }
        metadata.acceptMetadata(MetadataEvent.DvrEntryUpdated(generation, entry(2)))
        assertSame(PlaybackRecordingLookup.TargetUnavailable, metadata.currentPlaybackRecording(target))
    }

    @Test
    fun `initial retention is past only and rebind replaces previous worker bounds`() {
        val now = Instant.fromEpochSeconds(1_000_000)
        val clock = object : Clock { override fun now(): Instant = now }
        val settings = EpgWorkerSettings(retainPast = 2.hours)
        val metadata = PhaseOneSessionMetadata(clock = clock, epgWorkerSettings = settings)
        val retired = GatewayGeneration()
        metadata.bindGeneration(retired)
        // Simulate a prior worker with wider bounds; a new generation must install its own.
        metadata.retainEpgEvents(retired, EpgRetentionBounds(clock, 72.hours, 24.hours))
        metadata.resetWorkingStateRetainingPublishedSnapshot()
        val generation = GatewayGeneration()
        metadata.bindGeneration(generation)
        metadata.retainEpgEvents(retired, EpgRetentionBounds(clock, 72.hours, 24.hours))
        fun event(id: Long, stop: Instant) = MetadataEvent.EventAdded(generation,
            GatewayEpgEvent(EventId(id), ChannelId(1), stop - 1.hours, stop, title = "Initial"))
        metadata.acceptMetadataBatch(listOf(
            MetadataEvent.ChannelAdded(generation,
                GatewayChannelMetadata(ChannelId(1), null, null, null, null, null, null, null, null, null)),
            event(1, now - 2.hours - 1.seconds),
            event(2, now + 72.hours),
            event(3, now - 2.hours),
            MetadataEvent.InitialSyncCompleted(generation, now + 24.hours),
        ))
        val snapshot = (metadata.observation.value.epgState as EpgRepositoryState.Current).snapshot
        assertEquals(listOf(2L, 3L), snapshot.events.map { it.id.value }.sorted())
        assertTrue(snapshot.historicalEvents.isEmpty())
        assertEquals(mapOf(ChannelId(1) to now + 24.hours), metadata.initialEpgCoverage(generation))
        assertTrue(metadata.initialEpgCoverage(retired).isEmpty())
    }

    @ParameterizedTest
    @ValueSource(ints = [-3600, 0, 3600])
    fun `production initial sync trims expired events without losing scheduling proof`(serverSkew: Int) = runTest {
        val generation = GatewayGeneration()
        val deviceNow = Instant.fromEpochSeconds(1_000_000)
        var estimate: Instant? = null
        val clock = object : Clock { override fun now(): Instant = deviceNow }
        val gateway = SubscriptionGateway().apply {
            serverTime = { requested -> estimate.takeIf { requested === generation } }
        }
        lateinit var metadata: SessionMetadata
        lateinit var children: PlaybackSessionChildren
        val owner = SessionRegistry.createOwner(
            EpgCoveragePolicy.create(24.hours, maximumRetainedEvents = 2),
            elapsedTimeSource = TimeSource.Monotonic,
            clock = clock,
            gatewayFactory = { _, _ -> gateway },
            childrenFactory = { suppliedGateway, suppliedMetadata, settings ->
                metadata = suppliedMetadata
                PlaybackSessionChildren(suppliedGateway, metadata, StandardTestDispatcher(testScheduler),
                    clock = clock, epgSettings = settings).also { children = it }
            },
        )
        fun event(id: Long, channel: Long, stop: Instant) = MetadataEvent.EventAdded(generation,
            GatewayEpgEvent(EventId(id), ChannelId(channel), stop - 1.hours, stop, title = "Initial"))
        try {
            metadata.bindGeneration(generation)
            // enableInitialMetadata learns the estimate after binding, before async enable.
            estimate = (deviceNow + serverSkew.seconds).takeUnless { serverSkew == 0 }
            val past = minOf(deviceNow, estimate ?: deviceNow) - 6.hours
            val through = (estimate ?: deviceNow) + 24.hours
            val channels = (1L..2L).map { id -> MetadataEvent.ChannelAdded(generation,
                GatewayChannelMetadata(ChannelId(id), null, null, null, null, null, null, null, null, null)) }
            metadata.acceptMetadataBatch(channels + listOf(
                event(1, 1, past - 1.seconds), event(2, 1, past - 2.hours),
                event(3, 2, past - 30.hours), event(10, 1, past),
                event(11, 2, deviceNow + 1.hours), MetadataEvent.InitialSyncCompleted(generation, through),
            ))
            val first = metadata.observation.value.epgState as EpgRepositoryState.Current
            assertEquals(listOf(10L, 11L), first.snapshot.events.map { it.id.value }.sorted())
            assertTrue(first.snapshot.historicalEvents.isEmpty())
            assertEquals(mapOf(ChannelId(1) to through, ChannelId(2) to through), metadata.initialEpgCoverage(generation))
            val publication = metadata.publishedSnapshots.value
            val refreshTimes = metadata.observation.value.epgRefreshTimes
            // Refusal is not an update, including a burst after the marker.
            metadata.acceptMetadataBatch(listOf(event(12, 1, past - 1.seconds)))
            assertSame(first, metadata.observation.value.epgState)
            assertEquals(refreshTimes, metadata.observation.value.epgRefreshTimes)
            children.bindGeneration(generation)
            assertTrue(children.prepareBackgroundEnrichment(generation) {})
            assertTrue(children.startBackgroundEnrichment(generation))
            runCurrent()
            assertSame(first, metadata.observation.value.epgState, "First worker pass must not republish EPG")
            assertSame(publication?.epgSnapshot, metadata.publishedSnapshots.value?.epgSnapshot)
            assertEquals(refreshTimes, metadata.observation.value.epgRefreshTimes)
            assertTrue(gateway.epgTargets.isEmpty(), "Long-ended refusal must not revoke scheduling proof")
        } finally {
            children.cancelAndJoinBackgroundEnrichment()
            children.closeAndJoinSubscriptions()
            owner.shutdown()
        }
    }

    @ParameterizedTest
    @ValueSource(ints = [-3600, 3600])
    fun `production worker retains both clock windows and queries using server time`(deviceSkew: Int) = runTest {
        val generation = GatewayGeneration()
        val serverNow = Instant.fromEpochSeconds(1_000_000)
        val deviceNow = serverNow + deviceSkew.seconds
        val gateway = SubscriptionGateway().apply {
            serverTime = { requested -> serverNow.takeIf { requested === generation } }
        }
        val metadata = PhaseOneSessionMetadata(estimatedServerTime = gateway::estimatedServerTime)
        val children = PlaybackSessionChildren(
            gateway, metadata, StandardTestDispatcher(testScheduler),
            clock = object : Clock { override fun now(): Instant = deviceNow },
        )
        metadata.bindKnownChannels(generation, 1)
        val past = minOf(deviceNow, serverNow) - 6.hours
        val future = maxOf(deviceNow, serverNow) + 24.hours
        fun add(id: Long, start: Instant, stop: Instant) {
            metadata.acceptMetadata(MetadataEvent.EventAdded(generation, GatewayEpgEvent(
                EventId(id), ChannelId(1), start, stop, title = "Boundary",
            )))
        }
        fun ids(): List<Long> = metadata.observation.value.epgSnapshotForDisplay!!.events.map { it.id.value }.sorted()
        add(1, past - 1.hours, past)
        add(2, future, future + 1.hours)
        add(3, past - 1.hours, past - 1.seconds)
        add(4, future + 61.seconds, future + 1.hours)
        children.bindGeneration(generation)
        try {
            assertTrue(children.prepareBackgroundEnrichment(generation) {})
            assertTrue(children.startBackgroundEnrichment(generation))
            runCurrent()
            assertEquals(listOf(1L, 2L), ids(), "Startup pruning must keep the device and server edges")
            assertEquals(listOf(serverNow + 4.hours), gateway.epgTargets)
            add(5, past - 1.hours, past)
            add(6, future, future + 1.hours)
            assertEquals(listOf(1L, 2L, 5L, 6L), ids(), "Push admission must use the same union")
            runCurrent()
            assertEquals(listOf(1L, 2L, 5L, 6L), ids())
        } finally {
            children.cancelAndJoinBackgroundEnrichment()
            children.closeAndJoinSubscriptions()
        }
    }

    @Test
    fun `worker uses generation server time despite skewed device clock before expiry deletion`() = runTest {
        val generation = GatewayGeneration()
        val timeSource = TestTimeSource()
        val estimate = ServerTimeEstimate(timeSource)
        estimate.observe(generation, Instant.fromEpochSeconds(20))
        val gateway = SubscriptionGateway().apply { serverTime = estimate::atStatus }
        val metadata = PhaseOneSessionMetadata(estimatedServerTime = gateway::estimatedServerTime)
        val children = PlaybackSessionChildren(
            gateway, metadata, StandardTestDispatcher(testScheduler),
            clock = object : Clock {
                override fun now(): Instant = Instant.fromEpochSeconds(1_000_000)
            },
        )
        metadata.bindKnownChannels(generation, 1)
        metadata.acceptMetadata(MetadataEvent.EventAdded(generation, GatewayEpgEvent(
            EventId(10), ChannelId(1), Instant.fromEpochSeconds(10), Instant.fromEpochSeconds(20),
            title = "A",
        )))
        children.bindGeneration(generation)
        try {
            assertTrue(children.prepareBackgroundEnrichment(generation) {})
            assertTrue(children.startBackgroundEnrichment(generation))
            runCurrent()
            assertEquals("A", metadata.observation.value.event(EventId(10))?.title)
            metadata.acceptMetadata(MetadataEvent.EventDeleted(generation, EventId(10)))
            assertEquals("A", metadata.observation.value.eventAt(ChannelId(1), Instant.fromEpochSeconds(15))?.title)
            assertTrue(gateway.epgTargets.all { it < Instant.fromEpochSeconds(100_000) })
            assertTrue(gateway.epgTargets.isNotEmpty())
        } finally {
            children.cancelAndJoinBackgroundEnrichment()
            children.closeAndJoinSubscriptions()
        }
        val replacement = GatewayGeneration()
        assertEquals(null, gateway.estimatedServerTime(replacement))
        estimate.observe(replacement, Instant.fromEpochSeconds(100))
        assertEquals(null, gateway.estimatedServerTime(generation))
        metadata.bindKnownChannels(replacement, 1)
        assertTrue(metadata.observation.value.epgSnapshotForDisplay!!.historicalEvents.isEmpty())
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `stream replacement preserves its subscription without waiting for producer completion`(
        stoppedFirst: Boolean,
    ) = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val children = PlaybackSessionChildren(gateway, metadata, StandardTestDispatcher(testScheduler))
        val generation = GatewayGeneration()
        val received = mutableListOf<SubscriptionEvent>()
        metadata.bindKnownChannels(generation, 1L)
        children.bindGeneration(generation)
        assertTrue(children.startLiveAdmission(generation, CapabilityAccess.ALLOWED))
        try {
            val opening = async {
                children.open(
                    generation, SubscriptionChannelId(1L), SubscriptionEventConsumer { received += it },
                    SubscriptionOptions(),
                )
            }
            runCurrent()
            gateway.emitStarted(generation)
            runCurrent()
            val subscription = (opening.await() as SubscriptionOpenResult.Opened).subscription

            // The producer stays open and already has the replacement queued when stop is consumed.
            if (stoppedFirst) gateway.emitStopped(generation)
            gateway.emitStarted(generation)
            gateway.emitPacket(generation)
            runCurrent()

            assertTrue(subscription.state.value is SubscriptionState.Playable)
            assertEquals(2, received.filterIsInstance<SubscriptionEvent.Started>().size)
            assertEquals(if (stoppedFirst) 1 else 0, received.filterIsInstance<SubscriptionEvent.Stopped>().size)
            assertEquals(1, received.filterIsInstance<SubscriptionEvent.Packet>().size)
            assertEquals(0, gateway.unsubscribeCount)
            subscription.close()
            assertSame(generation, gateway.unsubscribedGenerations.single())
            assertEquals(1, gateway.unsubscribeCount)
            assertTrue(subscription.state.value is SubscriptionState.Terminal)

            val replacement = async {
                children.open(
                    generation, SubscriptionChannelId(1L), SubscriptionEventConsumer {}, SubscriptionOptions(),
                )
            }
            runCurrent()
            gateway.emitStarted(generation)
            runCurrent()
            assertTrue(replacement.await() is SubscriptionOpenResult.Opened)
            assertTrue(gateway.collectedIds.first() != gateway.collectedIds.last())
            assertSame(generation, gateway.collectedGenerations.last())
        } finally {
            children.closeAndJoinSubscriptions()
        }
        assertEquals(2, gateway.unsubscribeCount)
    }

    @Test
    fun `children bind admission and teardown one exact generation at a time`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        val generationA = GatewayGeneration()
        val generationB = GatewayGeneration()

        assertSame(
            SubscriptionOpenResult.NotReady,
            children.open(
                generationA,
                SubscriptionChannelId(1L),
                SubscriptionEventConsumer {},
                SubscriptionOptions(),
            ),
        )
        metadata.bindKnownChannels(generationA, 1L)
        children.bindGeneration(generationA)
        assertSame(
            SubscriptionOpenResult.NotReady,
            children.open(
                generationA,
                SubscriptionChannelId(1L),
                SubscriptionEventConsumer {},
                SubscriptionOptions(),
            ),
        )
        assertFalse(children.startLiveAdmission(generationB, CapabilityAccess.ALLOWED))
        assertTrue(children.startLiveAdmission(generationA, CapabilityAccess.ALLOWED))

        val openA = async {
            children.open(
                generationA,
                SubscriptionChannelId(1L),
                SubscriptionEventConsumer {},
                SubscriptionOptions(),
            )
        }
        runCurrent()
        gateway.emitStarted(generationA)
        runCurrent()
        assertTrue(openA.await() is SubscriptionOpenResult.Opened)
        assertSame(generationA, gateway.collectedGenerations.single())
        assertTrue(
            gateway.collectedIds.single() == SubscriptionId(0L),
            "The first generation must allocate its first subscription identifier",
        )

        children.stopAdmission()
        children.closeAndJoinSubscriptions()
        assertSame(generationA, gateway.unsubscribedGenerations.single())
        assertTrue(
            gateway.unsubscribedIds.single() == SubscriptionId(0L),
            "Teardown must unsubscribe the admitted subscription",
        )
        assertSame(
            SubscriptionOpenResult.NotReady,
            children.open(
                generationA,
                SubscriptionChannelId(1L),
                SubscriptionEventConsumer {},
                SubscriptionOptions(),
            ),
        )

        metadata.resetWorkingStateRetainingPublishedSnapshot()
        metadata.bindKnownChannels(generationB, 1L)
        children.bindGeneration(generationB)
        assertTrue(children.startLiveAdmission(generationB, CapabilityAccess.ALLOWED))
        val openB = async {
            children.open(
                generationB,
                SubscriptionChannelId(1L),
                SubscriptionEventConsumer {},
                SubscriptionOptions(),
            )
        }
        runCurrent()
        gateway.emitStarted(generationB)
        runCurrent()
        assertTrue(openB.await() is SubscriptionOpenResult.Opened)
        assertSame(generationB, gateway.collectedGenerations.last())
        assertTrue(
            gateway.collectedIds.last() == SubscriptionId(0L),
            "A fresh generation must receive a fresh identifier namespace",
        )
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `early admission rejects cold unknown and denied channels without subscribe rpc`() = runTest {
        val coldGateway = SubscriptionGateway()
        val coldMetadata = PhaseOneSessionMetadata()
        val coldGeneration = GatewayGeneration()
        coldMetadata.bindGeneration(coldGeneration)
        val coldChildren = PlaybackSessionChildren(
            coldGateway,
            coldMetadata,
            StandardTestDispatcher(testScheduler),
        )
        coldChildren.bindGeneration(coldGeneration)
        assertTrue(coldChildren.startLiveAdmission(coldGeneration, CapabilityAccess.ALLOWED))

        assertSame(
            SubscriptionOpenResult.NotReady,
            coldChildren.open(
                coldGeneration,
                SubscriptionChannelId(1L),
                SubscriptionEventConsumer {},
                SubscriptionOptions(),
            ),
        )
        assertTrue(coldGateway.requestedTimeshiftPeriods.isEmpty())
        assertTrue(coldGateway.collectedGenerations.isEmpty())
        coldChildren.closeAndJoinSubscriptions()

        val knownGateway = SubscriptionGateway()
        val knownMetadata = PhaseOneSessionMetadata()
        val knownGeneration = GatewayGeneration()
        knownMetadata.bindKnownChannels(knownGeneration, 1L)
        val knownChildren = PlaybackSessionChildren(
            knownGateway,
            knownMetadata,
            StandardTestDispatcher(testScheduler),
        )
        knownChildren.bindGeneration(knownGeneration)
        assertTrue(knownChildren.startLiveAdmission(knownGeneration, CapabilityAccess.ALLOWED))

        val unknown = knownChildren.open(
            knownGeneration,
            SubscriptionChannelId(2L),
            SubscriptionEventConsumer {},
            SubscriptionOptions(),
        ) as SubscriptionOpenResult.Failed
        assertSame(
            TvheadendFailure.SERVER_REJECTED,
            (unknown.reason as SubscriptionTerminalReason.OperationFailed).failure,
        )
        assertTrue(knownGateway.requestedTimeshiftPeriods.isEmpty())
        assertTrue(knownGateway.collectedGenerations.isEmpty())
        knownChildren.closeAndJoinSubscriptions()

        val deniedGateway = SubscriptionGateway()
        val deniedMetadata = PhaseOneSessionMetadata()
        val deniedGeneration = GatewayGeneration()
        deniedMetadata.bindKnownChannels(deniedGeneration, 1L)
        val deniedChildren = PlaybackSessionChildren(
            deniedGateway,
            deniedMetadata,
            StandardTestDispatcher(testScheduler),
        )
        deniedChildren.bindGeneration(deniedGeneration)
        assertTrue(deniedChildren.startLiveAdmission(deniedGeneration, CapabilityAccess.DENIED))

        val denied = deniedChildren.open(
            deniedGeneration,
            SubscriptionChannelId(1L),
            SubscriptionEventConsumer {},
            SubscriptionOptions(),
        ) as SubscriptionOpenResult.Failed
        assertSame(
            TvheadendFailure.ACCESS_DENIED,
            (denied.reason as SubscriptionTerminalReason.OperationFailed).failure,
        )
        assertTrue(deniedGateway.requestedTimeshiftPeriods.isEmpty())
        assertTrue(deniedGateway.collectedGenerations.isEmpty())
        deniedChildren.closeAndJoinSubscriptions()
    }

    @Test
    fun `retained same process catalog admits live channel before replacement sync completes`() =
        runTest {
            val gateway = SubscriptionGateway()
            val metadata = PhaseOneSessionMetadata()
            val previousGeneration = GatewayGeneration()
            val currentGeneration = GatewayGeneration()
            metadata.bindKnownChannels(previousGeneration, 7L)
            metadata.resetWorkingStateRetainingPublishedSnapshot()
            metadata.bindGeneration(currentGeneration)
            val children = PlaybackSessionChildren(
                gateway,
                metadata,
                StandardTestDispatcher(testScheduler),
            )
            children.bindGeneration(currentGeneration)
            assertTrue(
                children.startLiveAdmission(currentGeneration, CapabilityAccess.ALLOWED),
            )

            val opening = async {
                children.open(
                    currentGeneration,
                    SubscriptionChannelId(7L),
                    SubscriptionEventConsumer {},
                    SubscriptionOptions(),
                )
            }
            runCurrent()
            gateway.emitStarted(currentGeneration)
            runCurrent()

            assertTrue(opening.await() is SubscriptionOpenResult.Opened)
            assertSame(currentGeneration, gateway.collectedGenerations.single())
            children.closeAndJoinSubscriptions()
        }

    @Test
    fun `the session forwards the timeshift request and generation bound seek commands`() =
        runTest {
            val gateway = SubscriptionGateway()
            gateway.grantedTimeshiftSeconds = 600L
            val metadata = PhaseOneSessionMetadata()
            val children = PlaybackSessionChildren(
                gateway,
                metadata,
                StandardTestDispatcher(testScheduler),
            )
            val generation = GatewayGeneration()
            metadata.bindKnownChannels(generation, 4L)
            children.bindGeneration(generation)
            assertTrue(children.startLiveAdmission(generation, CapabilityAccess.ALLOWED))
            val opening = async {
                children.open(
                    generation,
                    SubscriptionChannelId(4L),
                    SubscriptionEventConsumer {},
                    SubscriptionOptions(
                        timeshiftPeriod = 600.seconds,
                        priority = LiveSubscriptionPriority.YIELD,
                    ),
                )
            }
            runCurrent()
            gateway.emitStarted(generation)
            runCurrent()
            val subscription =
                (opening.await() as SubscriptionOpenResult.Opened).subscription

            assertEquals(listOf(600.seconds), gateway.requestedTimeshiftPeriods)
            assertEquals(listOf(LiveSubscriptionPriority.YIELD), gateway.requestedPriorities)
            assertTrue(
                subscription.setPriority(LiveSubscriptionPriority.NORMAL) is SubscriptionOperationResult.Ok,
            )
            assertEquals(listOf(LiveSubscriptionPriority.NORMAL), gateway.priorityChanges)
            assertEquals(listOf(generation), gateway.priorityChangeGenerations)
            assertEquals(600.seconds, subscription.grantedTimeshiftPeriod)

            val seeking = async {
                subscription.seek(SubscriptionSeekTarget.Absolute(120.seconds))
            }
            runCurrent()
            gateway.emitSkipped(generation, SkipOutcome.ACCEPTED)
            runCurrent()

            assertSame(SubscriptionSeekResult.Accepted, seeking.await())
            val target = gateway.skippedTargets.single() as SubscriptionSeekTarget.Absolute
            assertEquals(
                120.seconds,
                target.position,
                "The absolute media position must reach the gateway unchanged",
            )
            assertTrue(subscription.setSpeed(0) is SubscriptionOperationResult.Ok)
            assertTrue(subscription.setSpeed(100) is SubscriptionOperationResult.Ok)
            assertEquals(listOf(0, 100), gateway.subscriptionSpeeds)
            children.closeAndJoinSubscriptions()
        }

    @Test
    fun `profile selection needs no discovery cache and stays generation bound`() = runTest {
        val profileId = StreamProfileId("0123456789abcdef0123456789abcdef")
        val undiscoveredId = StreamProfileId("abcdef0123456789abcdef0123456789")
        val gateway = SubscriptionGateway().apply {
            streamProfilesAction = {
                GatewayResult.Ok(listOf(StreamProfile(profileId, "Pass", "Original streams")))
            }
        }
        val metadata = PhaseOneSessionMetadata()
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        val generation = GatewayGeneration()
        val expired = CurrentSessionObservation.create(
            Any(),
            Any(),
            at.bernhardberger.tvheadend.sdk.core.SessionGenerationIdentity.create(),
        )

        assertEquals(
            StreamProfilesResult.Failed(TvheadendFailure.OBSERVATION_EXPIRED),
            children.getStreamProfiles(generation, expired),
        )
        metadata.bindKnownChannels(generation, 4L)
        children.bindGeneration(generation)
        assertTrue(children.startLiveAdmission(generation, CapabilityAccess.ALLOWED))
        val currentSession = requireNotNull(metadata.observation.value.currentSession)

        val opening = async {
            children.open(
                generation,
                SubscriptionChannelId(4L),
                SubscriptionEventConsumer {},
                SubscriptionOptions(undiscoveredId.value, 600.seconds),
            )
        }
        runCurrent()
        gateway.emitStarted(generation)
        runCurrent()
        assertTrue(opening.await() is SubscriptionOpenResult.Opened)
        assertEquals(listOf(undiscoveredId.value), gateway.requestedStreamProfileUuids)
        assertEquals(listOf(600.seconds), gateway.requestedTimeshiftPeriods)

        val available = children.getStreamProfiles(
            generation,
            currentSession,
        ) as StreamProfilesResult.Available
        assertEquals(listOf(StreamProfile(profileId, "Pass", "Original streams")), available.profiles)
        assertSame(currentSession, available.originatingSession)
        assertEquals(listOf(generation), gateway.profileDiscoveryGenerations)
        gateway.streamProfilesAction = { GatewayResult.MalformedReply }
        assertEquals(
            StreamProfilesResult.Failed(TvheadendFailure.MALFORMED_RESPONSE),
            children.getStreamProfiles(generation, currentSession),
        )
        children.closeAndJoinSubscriptions()

        val replacementGeneration = GatewayGeneration()
        metadata.bindKnownChannels(replacementGeneration, 4L)
        children.bindGeneration(replacementGeneration)
        assertTrue(children.startLiveAdmission(replacementGeneration, CapabilityAccess.ALLOWED))
        assertSame(
            SubscriptionOpenResult.NotReady,
            children.open(
                generation,
                SubscriptionChannelId(4L),
                SubscriptionEventConsumer {},
                SubscriptionOptions(profileId.value, 600.seconds),
            ),
        )
        assertEquals(listOf(undiscoveredId.value), gateway.requestedStreamProfileUuids)
        val replacementOpening = async {
            children.open(
                replacementGeneration,
                SubscriptionChannelId(4L),
                SubscriptionEventConsumer {},
                SubscriptionOptions(profileId.value, 600.seconds),
            )
        }
        runCurrent()
        gateway.emitStarted(replacementGeneration)
        runCurrent()
        assertTrue(replacementOpening.await() is SubscriptionOpenResult.Opened)
        assertEquals(
            listOf(undiscoveredId.value, profileId.value),
            gateway.requestedStreamProfileUuids,
        )
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `profile discovery rejects stale completion and propagates cancellation`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        val generationA = GatewayGeneration()
        val generationB = GatewayGeneration()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val currentSession = CurrentSessionObservation.create(
            Any(),
            Any(),
            at.bernhardberger.tvheadend.sdk.core.SessionGenerationIdentity.create(),
        )
        gateway.streamProfilesAction = {
            entered.complete(Unit)
            release.await()
            GatewayResult.Ok(
                listOf(
                    StreamProfile(
                        StreamProfileId("0123456789abcdef0123456789abcdef"),
                        "Pass",
                        "",
                    ),
                ),
            )
        }
        children.bindGeneration(generationA)

        val stale = async { children.getStreamProfiles(generationA, currentSession) }
        entered.await()
        children.closeAndJoinSubscriptions()
        children.bindGeneration(generationB)
        release.complete(Unit)
        assertEquals(StreamProfilesResult.Failed(TvheadendFailure.CONNECTION_CHANGED), stale.await())

        val cancellation = CancellationException("private cancellation")
        gateway.streamProfilesAction = { throw cancellation }
        val caught = try {
            children.getStreamProfiles(generationB, currentSession)
            null
        } catch (failure: CancellationException) {
            failure
        }
        assertSame(cancellation, caught)

        val suppressedEntered = CompletableDeferred<Unit>()
        val suppressedRelease = CompletableDeferred<Unit>()
        gateway.streamProfilesAction = {
            suppressedEntered.complete(Unit)
            try {
                suppressedRelease.await()
            } catch (_: CancellationException) {
                // Exercise the post-command cancellation check.
            }
            GatewayResult.Ok(emptyList())
        }
        val suppressedCancellation = CancellationException("private suppressed cancellation")
        val suppressedOutcome = CompletableDeferred<Throwable?>()
        val suppressed = async {
            suppressedOutcome.complete(runCatching {
                children.getStreamProfiles(generationB, currentSession)
            }.exceptionOrNull())
        }
        suppressedEntered.await()
        suppressed.cancel(suppressedCancellation)
        suppressedRelease.complete(Unit)
        suppressed.join()
        val propagated = suppressedOutcome.await()
        assertTrue(propagated is CancellationException)
        assertTrue(propagated === suppressedCancellation || propagated?.cause === suppressedCancellation)
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `return live uses ordered status before rpc and preserves attributed termination`() =
        runTest {
            val gateway = SubscriptionGateway().apply { grantedTimeshiftSeconds = 600L }
            val nearLiveRequestEntered = CompletableDeferred<Unit>()
            val releaseNearLiveRequest = CompletableDeferred<Unit>()
            gateway.nearLiveAction = {
                nearLiveRequestEntered.complete(Unit)
                releaseNearLiveRequest.await()
                SubscriptionOperationResult.Ok(Unit)
            }
            val metadata = PhaseOneSessionMetadata()
            val children = PlaybackSessionChildren(
                gateway,
                metadata,
                StandardTestDispatcher(testScheduler),
            )
            val generation = GatewayGeneration()
            metadata.bindKnownChannels(generation, 4L)
            children.bindGeneration(generation)
            assertTrue(children.startLiveAdmission(generation, CapabilityAccess.ALLOWED))
            val opening = async {
                children.open(
                    generation,
                    SubscriptionChannelId(4L),
                    SubscriptionEventConsumer {},
                    SubscriptionOptions(timeshiftPeriod = 600.seconds),
                )
            }
            runCurrent()
            gateway.emitStarted(generation)
            runCurrent()
            val subscription =
                (opening.await() as SubscriptionOpenResult.Opened).subscription

            val unavailable = async { subscription.seek(SubscriptionSeekTarget.Live) }
            runCurrent()
            val unavailableResult = unavailable.await() as SubscriptionSeekResult.Refused
            assertSame(TvheadendFailure.NOT_SUPPORTED, unavailableResult.failure)
            assertTrue(gateway.nearLiveStatuses.isEmpty())
            assertTrue(gateway.skippedTargets.isEmpty())

            gateway.emitTimeshift(generation, start = 10_000_000, end = 90_000_000)
            runCurrent()
            val seeking = async { subscription.seek(SubscriptionSeekTarget.Live) }
            nearLiveRequestEntered.await()

            assertSame(generation, gateway.nearLiveGenerations.single())
            assertEquals(SubscriptionId(0L), gateway.nearLiveIds.single())
            assertEquals(10_000_000L, gateway.nearLiveStatuses.single().start)
            assertEquals(90_000_000L, gateway.nearLiveStatuses.single().end)
            assertEquals(3L, gateway.nearLiveMargins.single())
            assertFalse(seeking.isCompleted)
            assertFalse(releaseNearLiveRequest.isCompleted)

            gateway.emitSkipped(generation, SkipOutcome.ACCEPTED)
            runCurrent()
            assertSame(
                SubscriptionSeekResult.Accepted,
                seeking.await(),
                "The ordered event is authoritative before the RPC reply",
            )

            gateway.emitTerminated(generation, SubscriptionTermination.REMOTE_EOF)
            runCurrent()
            val terminal = subscription.state.value as SubscriptionState.Terminal
            assertSame(SubscriptionTerminalReason.RemoteEof, terminal.reason)
            assertFalse(releaseNearLiveRequest.isCompleted)
            assertTrue(gateway.skippedTargets.isEmpty(), "Direct live must have no fallback")

            children.closeAndJoinSubscriptions()
        }

    @Test
    fun `gateway adapter uses latest ordered status and clears it after collection`() = runTest {
        val gateway = SubscriptionGateway()
        val generation = GatewayGeneration()
        val id = SubscriptionId(7L)
        val connection = GatewaySubscriptionConnection(gateway, generation)
        val collected = async { connection.events(id).toList() }
        runCurrent()

        gateway.emitTimeshift(generation, start = 10_000_000, end = 80_000_000)
        gateway.emitTimeshift(generation, start = 20_000_000, end = 90_000_000)
        runCurrent()
        assertTrue(connection.skip(id, SubscriptionSeekTarget.Live) is SubscriptionOperationResult.Ok)
        assertSame(generation, gateway.nearLiveGenerations.single())
        assertEquals(id, gateway.nearLiveIds.single())
        assertEquals(20_000_000L, gateway.nearLiveStatuses.single().start)
        assertEquals(90_000_000L, gateway.nearLiveStatuses.single().end)
        assertEquals(3L, gateway.nearLiveMargins.single())

        gateway.complete(generation)
        assertEquals(2, collected.await().size)
        assertEquals(
            SubscriptionOperationResult.Failed(TvheadendFailure.NOT_SUPPORTED),
            connection.skip(id, SubscriptionSeekTarget.Live),
        )
        assertEquals(1, gateway.nearLiveStatuses.size, "Completed collection must clear its status")
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `restart boundary clears cached near live status before downstream delivery`(stopFirst: Boolean) = runTest {
        val gateway = SubscriptionGateway()
        val generation = GatewayGeneration()
        val id = SubscriptionId(1)
        val connection = GatewaySubscriptionConnection(gateway, generation)
        val collected = async { connection.events(id).toList() }
        runCurrent()
        gateway.emitTimeshift(generation, start = 0, end = 90_000_000)
        runCurrent()
        if (stopFirst) gateway.emitStopped(generation) else gateway.emitStarted(generation)
        runCurrent()
        assertEquals(
            SubscriptionOperationResult.Failed(TvheadendFailure.NOT_SUPPORTED),
            connection.skip(id, SubscriptionSeekTarget.Live),
        )
        assertTrue(gateway.nearLiveStatuses.isEmpty())
        gateway.emitTimeshift(generation, start = 0, end = 100_000_000)
        runCurrent()
        assertTrue(connection.skip(id, SubscriptionSeekTarget.Live) is SubscriptionOperationResult.Ok)
        assertEquals(100_000_000L, gateway.nearLiveStatuses.single().end)
        gateway.complete(generation)
        collected.await()
    }

    @Test
    fun `cancelled teardown retains the manager until every subscription joins`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        val generation = GatewayGeneration()
        val consumerEntered = CompletableDeferred<Unit>()
        val releaseConsumer = CompletableDeferred<Unit>()
        metadata.bindKnownChannels(generation, 2L)
        children.bindGeneration(generation)
        assertTrue(children.startLiveAdmission(generation, CapabilityAccess.ALLOWED))
        val opening = async {
            children.open(
                generation,
                SubscriptionChannelId(2L),
                SubscriptionEventConsumer { event ->
                    if (event is SubscriptionEvent.Packet) {
                        consumerEntered.complete(Unit)
                        releaseConsumer.await()
                    }
                },
                SubscriptionOptions(),
            )
        }
        runCurrent()
        gateway.emitStarted(generation)
        runCurrent()
        opening.await()
        gateway.emitPacket(generation)
        consumerEntered.await()

        children.stopAdmission()
        val cancellationSeen = CompletableDeferred<Boolean>()
        val firstClose = launch {
            try {
                children.closeAndJoinSubscriptions()
                cancellationSeen.complete(false)
            } catch (_: CancellationException) {
                cancellationSeen.complete(true)
            }
        }
        runCurrent()
        firstClose.cancel(CancellationException("fixed teardown cancellation"))
        val secondClose = async { children.closeAndJoinSubscriptions() }
        runCurrent()
        assertFalse(firstClose.isCompleted)
        assertFalse(secondClose.isCompleted)

        releaseConsumer.complete(Unit)
        runCurrent()
        firstClose.join()
        secondClose.await()

        assertTrue(cancellationSeen.await())
        assertEquals(1, gateway.unsubscribeCount)
        assertSame(
            SubscriptionOpenResult.NotReady,
            children.open(
                generation,
                SubscriptionChannelId(2L),
                SubscriptionEventConsumer {},
                SubscriptionOptions(),
            ),
        )
    }

    @Test
    fun `child cancellation clears the old manager before a fresh generation binds`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        val generationA = GatewayGeneration()
        val generationB = GatewayGeneration()
        val consumerEntered = CompletableDeferred<Unit>()
        val releaseConsumer = CompletableDeferred<Unit>()
        val childCancellation = CancellationException("fixed child cancellation")
        metadata.bindKnownChannels(generationA, 3L)
        children.bindGeneration(generationA)
        assertTrue(children.startLiveAdmission(generationA, CapabilityAccess.ALLOWED))
        val opening = async {
            children.open(
                generationA,
                SubscriptionChannelId(3L),
                SubscriptionEventConsumer { event ->
                    if (event is SubscriptionEvent.Packet) {
                        consumerEntered.complete(Unit)
                        releaseConsumer.await()
                        throw childCancellation
                    }
                },
                SubscriptionOptions(),
            )
        }
        runCurrent()
        gateway.emitStarted(generationA)
        runCurrent()
        opening.await()
        gateway.emitPacket(generationA)
        consumerEntered.await()
        children.stopAdmission()
        var observedCancellation: CancellationException? = null
        val closing = launch {
            try {
                children.closeAndJoinSubscriptions()
            } catch (cancellation: CancellationException) {
                observedCancellation = cancellation
            }
        }
        runCurrent()
        releaseConsumer.complete(Unit)
        runCurrent()
        closing.join()

        assertSame(childCancellation, observedCancellation)
        metadata.resetWorkingStateRetainingPublishedSnapshot()
        metadata.bindKnownChannels(generationB, 3L)
        children.bindGeneration(generationB)
        assertTrue(children.startLiveAdmission(generationB, CapabilityAccess.ALLOWED))
        val reopened = async {
            children.open(
                generationB,
                SubscriptionChannelId(3L),
                SubscriptionEventConsumer {},
                SubscriptionOptions(),
            )
        }
        runCurrent()
        gateway.emitStarted(generationB)
        runCurrent()
        assertTrue(reopened.await() is SubscriptionOpenResult.Opened)
        assertTrue(
            gateway.collectedIds.last() == SubscriptionId(0L),
            "A replacement generation must restart its identifier namespace",
        )
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `recording handles bind one generation and refuse a changed connection`() = runTest {
        val gateway = SubscriptionGateway()
        val children = PlaybackSessionChildren(
            gateway,
            PhaseOneSessionMetadata(),
            StandardTestDispatcher(testScheduler),
        )
        val generation = GatewayGeneration()

        assertSame(
            TvheadendFailure.CONNECTION_CHANGED,
            (
                children.openRecording(generation, DvrEntryId(5L)) as
                    RecordingFileResult.Failed
            ).failure,
            "An unbound session must not present a recording as unreadable",
        )
        assertTrue(gateway.openedRecordingGenerations.isEmpty())

        children.bindGeneration(generation)
        val file = (
            children.openRecording(generation, DvrEntryId(5L)) as RecordingFileResult.Ok
        ).value
        assertSame(generation, gateway.openedRecordingGenerations.single())
        assertEquals(DvrEntryId(5L), gateway.openedRecordingIds.single())
        assertEquals(64L, file.sizeBytes)
        assertEquals("GatewayRecordingFileHandle(<redacted>)", file.toString())

        assertEquals(32L, (file.seek(32L) as RecordingFileResult.Ok).value)
        assertSame(generation, gateway.seekedRecordingGenerations.single())
        val destination = ByteArray(4)
        assertEquals(2, (file.read(32L, destination, 1, 2) as RecordingFileResult.Ok).value)
        assertSame(generation, gateway.readRecordingGenerations.single())

        assertTrue(file.close() is RecordingFileResult.Ok)
        assertTrue(file.close() is RecordingFileResult.Ok)
        assertSame(
            generation,
            gateway.closedRecordingGenerations.single(),
            "Closing a recording handle twice must release the server handle once",
        )
        assertSame(
            TvheadendFailure.FILE_UNAVAILABLE,
            (file.seek(0L) as RecordingFileResult.Failed).failure,
        )
        assertSame(
            TvheadendFailure.FILE_UNAVAILABLE,
            (file.read(0L, destination, 0, 1) as RecordingFileResult.Failed).failure,
        )
        assertEquals(1, gateway.seekedRecordingGenerations.size)
        assertEquals(1, gateway.readRecordingGenerations.size)

        children.closeAndJoinSubscriptions()
        assertSame(
            TvheadendFailure.CONNECTION_CHANGED,
            (
                children.openRecording(generation, DvrEntryId(5L)) as
                    RecordingFileResult.Failed
            ).failure,
            "A torn-down generation must report a changed connection, not a bad file",
        )
        val replacementGeneration = GatewayGeneration()
        children.bindGeneration(replacementGeneration)
        assertSame(
            TvheadendFailure.CONNECTION_CHANGED,
            (
                children.openRecording(generation, DvrEntryId(5L)) as
                    RecordingFileResult.Failed
                ).failure,
            "Generation A recording admission must not fall through to generation B",
        )
        assertEquals(listOf(generation), gateway.openedRecordingGenerations)
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `target bound recording opens reject a same generation reincarnation`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        metadata.bindCurrentRecording(generation, id = 5L, sizeBytes = 64L)
        metadata.publishSessionState(
            state = SessionState.Ready(
                ServerCapabilities.create(CapabilityAccess.ALLOWED, CapabilityAccess.ALLOWED),
            ),
            progressCapability = RecordingProgressCapability.SUPPORTED,
            generation = generation,
        )
        val currentSession = requireNotNull(metadata.observation.value.currentSession)
        val target = (
            metadata.bindPlaybackRecording(generation, currentSession, DvrEntryId(5L)) as
                PlaybackRecordingLookup.Current
        ).target
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        children.bindGeneration(generation)

        metadata.acceptMetadata(MetadataEvent.DvrEntryDeleted(generation, DvrEntryId(5L)))
        metadata.acceptMetadata(
            MetadataEvent.DvrEntryAdded(
                generation,
                GatewayDvrEntry(
                    id = DvrEntryId(5L),
                    uuid = "replacement-recording",
                    files = listOf(
                        GatewayDvrRecordingFile(
                            fileId = 12L,
                            path = "/replacement.ts",
                            start = Instant.fromEpochSeconds(2L),
                            stop = null,
                            sizeBytes = 64L,
                        ),
                    ),
                    path = "/replacement.ts",
                    state = DvrEntryState.RECORDING,
                    dataSizeBytes = 64L,
                ),
            ),
        )

        assertSame(
            TvheadendFailure.FILE_UNAVAILABLE,
            (children.openRecording(target) as RecordingFileResult.Failed).failure,
        )
        assertSame(
            TvheadendFailure.FILE_UNAVAILABLE,
            (children.bindGrowingRecording(target) as RecordingFileResult.Failed).failure,
        )
        assertTrue(gateway.openedRecordingGenerations.isEmpty())
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `recording open failures separate a changed connection from an unreadable file`() = runTest {
        val gateway = SubscriptionGateway()
        val children = PlaybackSessionChildren(
            gateway,
            PhaseOneSessionMetadata(),
            StandardTestDispatcher(testScheduler),
        )
        val generation = GatewayGeneration()
        children.bindGeneration(generation)

        listOf(
            GatewayResult.TransportUnavailable to TvheadendFailure.CONNECTION_CHANGED,
            GatewayResult.ServerRejected() to TvheadendFailure.FILE_UNAVAILABLE,
            GatewayResult.MalformedReply to TvheadendFailure.MALFORMED_RESPONSE,
            GatewayResult.AccessDenied to TvheadendFailure.ACCESS_DENIED,
            GatewayResult.ConnectionLimit to TvheadendFailure.CONNECTION_LIMIT,
            GatewayResult.Timeout to TvheadendFailure.TIMEOUT,
            GatewayResult.NotSupported to TvheadendFailure.NOT_SUPPORTED,
        ).forEach { (source, expected) ->
            gateway.recordingOpenResult = source
            assertSame(
                expected,
                (
                    children.openRecording(generation, DvrEntryId(9L)) as
                        RecordingFileResult.Failed
                ).failure,
            )
        }

        children.closeAndJoinSubscriptions()
    }

    @ParameterizedTest
    @ValueSource(strings = ["RECORDING", "RECORDING_ERROR"])
    fun `growing recording reader binds file metadata and operations to one generation`(
        stateName: String,
    ) = runTest {
        val state = dvrState(stateName)
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        metadata.bindCurrentRecording(generation, id = 5L, sizeBytes = 64L, state = state)
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        children.bindGeneration(generation)

        val lease = (
            children.bindGrowingRecording(generation, DvrEntryId(5L)) as RecordingFileResult.Ok
        ).value
        val reader = (lease.open(position = 4L) as RecordingFileResult.Ok).value
        assertEquals(2, (reader.read(ByteArray(2), 0, 2) as RecordingFileResult.Ok).value)
        assertTrue(reader.close() is RecordingFileResult.Ok)
        assertTrue(reader.close() is RecordingFileResult.Ok)

        assertEquals(listOf(generation), gateway.openedRecordingGenerations)
        assertEquals(listOf(generation), gateway.seekedRecordingGenerations)
        assertEquals(listOf(4L), gateway.seekedRecordingPositions)
        assertEquals(listOf(generation), gateway.readRecordingGenerations)
        assertEquals(listOf(generation), gateway.closedRecordingGenerations)

        // A growing file that finishes with an error stays the same incarnation and plays on as completed.
        metadata.updateCurrentRecording(
            generation,
            id = 5L,
            path = "/recording.ts",
            state = DvrEntryState.COMPLETED,
            failure = GatewayDvrFailure.PRESENT,
        )
        assertTrue(lease.isCurrent)
        val finished = (lease.open(position = 0L) as RecordingFileResult.Ok).value
        assertTrue(finished.close() is RecordingFileResult.Ok)
        assertEquals(2, gateway.openedRecordingGenerations.size)
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `a live growing lease keeps reading through a recording error and its recovery`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        metadata.bindCurrentRecording(generation, id = 5L, sizeBytes = 64L)
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        children.bindGeneration(generation)
        val lease = (
            children.bindGrowingRecording(generation, DvrEntryId(5L)) as RecordingFileResult.Ok
        ).value
        val reader = (lease.open(position = 4L) as RecordingFileResult.Ok).value
        assertEquals(2, (reader.read(ByteArray(2), 0, 2) as RecordingFileResult.Ok).value)

        listOf(GatewayDvrFailure.PRESENT, null).forEach { failure ->
            metadata.updateCurrentRecording(
                generation,
                id = 5L,
                path = "/recording.ts",
                failure = failure,
            )
            assertTrue(lease.isCurrent, "$failure")
            assertEquals(2, (reader.read(ByteArray(2), 0, 2) as RecordingFileResult.Ok).value, "$failure")
            assertFalse(reader.isFinal, "$failure")
        }
        assertEquals(3, gateway.readRecordingGenerations.size)
        assertTrue(reader.close() is RecordingFileResult.Ok)
        children.closeAndJoinSubscriptions()
    }

    @ParameterizedTest
    @ValueSource(strings = ["RECORDING", "RECORDING_ERROR"])
    fun `growing lease refuses every reopen after its generation is replaced`(stateName: String) = runTest {
        val state = dvrState(stateName)
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val firstGeneration = GatewayGeneration()
        metadata.bindCurrentRecording(firstGeneration, id = 5L, sizeBytes = 64L, state = state)
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        children.bindGeneration(firstGeneration)
        val lease = (
            children.bindGrowingRecording(firstGeneration, DvrEntryId(5L)) as
                RecordingFileResult.Ok
        ).value
        assertEquals("GrowingRecordingFileLease(<redacted>)", lease.toString())
        val firstReader = (lease.open(0L) as RecordingFileResult.Ok).value
        assertTrue(firstReader.close() is RecordingFileResult.Ok)

        children.closeAndJoinSubscriptions()
        val secondGeneration = GatewayGeneration()
        metadata.bindCurrentRecording(secondGeneration, id = 5L, sizeBytes = 64L, state = state)
        children.bindGeneration(secondGeneration)

        assertFalse(lease.isCurrent)
        assertSame(
            TvheadendFailure.CONNECTION_CHANGED,
            (lease.open(0L) as RecordingFileResult.Failed).failure,
        )
        assertEquals(listOf(firstGeneration), gateway.openedRecordingGenerations)
        children.closeAndJoinSubscriptions()
    }

    @ParameterizedTest
    @ValueSource(strings = ["RECORDING", "RECORDING_ERROR"])
    fun `growing lease refuses a restored physical identity after incarnation drift`(stateName: String) = runTest {
        val state = dvrState(stateName)
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        metadata.bindCurrentRecording(generation, id = 5L, sizeBytes = 64L, state = state)
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        children.bindGeneration(generation)
        val lease = (
            children.bindGrowingRecording(generation, DvrEntryId(5L)) as RecordingFileResult.Ok
        ).value
        val firstReader = (lease.open(0L) as RecordingFileResult.Ok).value
        assertTrue(firstReader.close() is RecordingFileResult.Ok)

        metadata.updateCurrentRecording(generation, id = 5L, path = "/replacement.ts", state = state)
        metadata.updateCurrentRecording(generation, id = 5L, path = "/recording.ts", state = state)

        assertFalse(lease.isCurrent)
        assertSame(
            TvheadendFailure.FILE_UNAVAILABLE,
            (lease.open(0L) as RecordingFileResult.Failed).failure,
        )
        assertEquals(1, gateway.openedRecordingGenerations.size)
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `growing lease refuses a smaller handle across reader reopens`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        metadata.bindCurrentRecording(generation, id = 5L, sizeBytes = 64L)
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        children.bindGeneration(generation)
        val lease = (
            children.bindGrowingRecording(generation, DvrEntryId(5L)) as RecordingFileResult.Ok
        ).value
        val firstReader = (lease.open(0L) as RecordingFileResult.Ok).value
        assertTrue(firstReader.close() is RecordingFileResult.Ok)
        gateway.recordingOpenResult = GatewayResult.Ok(
            GatewayRecordingFile(handleId = 8L, sizeBytes = 32L, protocolVersion = 27),
        )

        assertSame(
            TvheadendFailure.FILE_UNAVAILABLE,
            (lease.open(0L) as RecordingFileResult.Failed).failure,
        )
        assertFalse(lease.isCurrent)
        assertEquals(2, gateway.openedRecordingGenerations.size)
        assertEquals(2, gateway.closedRecordingGenerations.size)
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `in flight probe open can return its older extent after playback reads appended bytes`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        metadata.bindCurrentRecording(generation, id = 5L, sizeBytes = 64L)
        val children = PlaybackSessionChildren(gateway, metadata, StandardTestDispatcher(testScheduler))
        children.bindGeneration(generation)
        val lease = (children.bindGrowingRecording(generation, DvrEntryId(5L)) as RecordingFileResult.Ok).value
        val playback = (lease.open(64L) as RecordingFileResult.Ok).value
        gateway.beforeRecordingOpenResult = {
            assertEquals(2, (playback.read(ByteArray(2), 0, 2) as RecordingFileResult.Ok).value)
        }

        val probe = (lease.open(0L) as RecordingFileResult.Ok).value
        assertEquals(64L, probe.sizeBytes)
        assertTrue(lease.isCurrent)
        probe.close()
        playback.close()

        gateway.beforeRecordingOpenResult = null
        // A subsequent request must still reject a size below the now-proven extent of 66.
        assertSame(TvheadendFailure.FILE_UNAVAILABLE, (lease.open(0L) as RecordingFileResult.Failed).failure)
        assertFalse(lease.isCurrent)
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `growing recording open requires fresh current DVR metadata`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        metadata.bindGeneration(generation)
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        children.bindGeneration(generation)

        assertSame(
            TvheadendFailure.FILE_UNAVAILABLE,
            (
                children.bindGrowingRecording(generation, DvrEntryId(5L)) as
                    RecordingFileResult.Failed
            ).failure,
        )
        assertTrue(gateway.openedRecordingGenerations.isEmpty())
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `failed growing setup closes its generation-bound handle`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        metadata.bindCurrentRecording(generation, id = 5L, sizeBytes = 64L)
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        children.bindGeneration(generation)

        val lease = (
            children.bindGrowingRecording(generation, DvrEntryId(5L)) as RecordingFileResult.Ok
        ).value
        assertSame(
            TvheadendFailure.FILE_UNAVAILABLE,
            (lease.open(position = 65L) as RecordingFileResult.Failed).failure,
        )
        assertEquals(listOf(generation), gateway.openedRecordingGenerations)
        assertTrue(gateway.seekedRecordingGenerations.isEmpty())
        assertEquals(listOf(generation), gateway.closedRecordingGenerations)
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `transient identity drift during growing open closes the handle`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        metadata.bindCurrentRecording(generation, id = 5L, sizeBytes = 64L)
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        children.bindGeneration(generation)
        gateway.beforeRecordingOpenResult = {
            metadata.updateCurrentRecording(generation, id = 5L, path = "/replacement.ts")
            metadata.updateCurrentRecording(generation, id = 5L, path = "/recording.ts")
        }

        val lease = (
            children.bindGrowingRecording(generation, DvrEntryId(5L)) as RecordingFileResult.Ok
        ).value
        assertSame(
            TvheadendFailure.FILE_UNAVAILABLE,
            (lease.open(position = 0L) as RecordingFileResult.Failed).failure,
        )
        assertEquals(listOf(generation), gateway.openedRecordingGenerations)
        assertEquals(listOf(generation), gateway.closedRecordingGenerations)
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `artwork loads bind one generation and publish only safe typed results`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        val artworkId = ArtworkId(17)
        val expired = CurrentSessionObservation.create(
            Any(),
            Any(),
            at.bernhardberger.tvheadend.sdk.core.SessionGenerationIdentity.create(),
        )

        assertSame(
            TvheadendFailure.OBSERVATION_EXPIRED,
            (children.loadArtwork(expired, artworkId) as ArtworkLoadResult.Unavailable).failure,
        )

        val generation = GatewayGeneration()
        metadata.bindKnownChannels(generation)
        children.bindGeneration(generation)
        val currentSession = requireNotNull(metadata.observation.value.currentSession)
        val source = byteArrayOf(1, 2, 3)
        gateway.artworkLoadResult = GatewayResult.Ok(source)
        val available = children.loadArtwork(
            currentSession,
            artworkId,
        ) as ArtworkLoadResult.Available

        assertSame(generation, gateway.loadedArtworkGenerations.single())
        assertEquals(artworkId, gateway.loadedArtworkIds.single())
        assertEquals("ArtworkId(<redacted>)", artworkId.toString())
        assertEquals(3, available.content.sizeBytes)
        assertEquals(listOf<Byte>(1, 2, 3), available.content.openStream().readBytes().toList())
        assertEquals("ArtworkContent(<redacted>)", available.content.toString())
        assertEquals("ArtworkLoadResult.Available(<redacted>)", available.toString())

        listOf(
            GatewayResult.ServerRejected() to TvheadendFailure.FILE_UNAVAILABLE,
            GatewayResult.MalformedReply to TvheadendFailure.MALFORMED_RESPONSE,
            GatewayResult.AccessDenied to TvheadendFailure.ACCESS_DENIED,
            GatewayResult.ConnectionLimit to TvheadendFailure.CONNECTION_LIMIT,
            GatewayResult.Timeout to TvheadendFailure.TIMEOUT,
            GatewayResult.TransportUnavailable to TvheadendFailure.CONNECTION_CHANGED,
            GatewayResult.NotSupported to TvheadendFailure.NOT_SUPPORTED,
        ).forEach { (sourceResult, expected) ->
            gateway.artworkLoadResult = sourceResult
            val unavailable = children.loadArtwork(
                currentSession,
                artworkId,
            ) as ArtworkLoadResult.Unavailable
            assertSame(expected, unavailable.failure)
            assertEquals(
                "ArtworkLoadResult.Unavailable(failure=$expected)",
                unavailable.toString(),
            )
        }

        children.closeAndJoinSubscriptions()
        assertSame(
            TvheadendFailure.OBSERVATION_EXPIRED,
            (
                children.loadArtwork(currentSession, artworkId) as ArtworkLoadResult.Unavailable
            ).failure,
        )
    }

    @Test
    fun `artwork completion fences proof retirement and suppressed cancellation`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val children = PlaybackSessionChildren(
            gateway,
            metadata,
            StandardTestDispatcher(testScheduler),
        )
        val generationA = GatewayGeneration()
        metadata.bindKnownChannels(generationA)
        children.bindGeneration(generationA)
        val currentA = requireNotNull(metadata.observation.value.currentSession)
        val replacementEntered = CompletableDeferred<Unit>()
        val replacementRelease = CompletableDeferred<Unit>()
        gateway.artworkLoadAction = { _, _ ->
            replacementEntered.complete(Unit)
            replacementRelease.await()
            GatewayResult.Ok(byteArrayOf(1))
        }

        val replaced = async { children.loadArtwork(currentA, ArtworkId(1)) }
        replacementEntered.await()
        metadata.clearAllState()
        replacementRelease.complete(Unit)
        val replacementFailure = replaced.await() as ArtworkLoadResult.Unavailable
        assertSame(TvheadendFailure.CONNECTION_CHANGED, replacementFailure.failure)

        children.closeAndJoinSubscriptions()
        val generationB = GatewayGeneration()
        metadata.bindKnownChannels(generationB)
        children.bindGeneration(generationB)
        val currentB = requireNotNull(metadata.observation.value.currentSession)
        val cancellationEntered = CompletableDeferred<Unit>()
        val cancellationRelease = CompletableDeferred<Unit>()
        gateway.artworkLoadAction = { _, _ ->
            cancellationEntered.complete(Unit)
            try {
                cancellationRelease.await()
            } catch (_: CancellationException) {
                // Exercise the post-command cancellation check.
            }
            GatewayResult.Ok(byteArrayOf(2))
        }
        val cancellation = CancellationException("private artwork cancellation")
        val outcome = CompletableDeferred<Throwable?>()
        val cancelled = async {
            outcome.complete(runCatching { children.loadArtwork(currentB, ArtworkId(2)) }.exceptionOrNull())
        }
        cancellationEntered.await()
        cancelled.cancel(cancellation)
        cancellationRelease.complete(Unit)
        cancelled.join()
        val propagated = outcome.await()
        assertTrue(propagated is CancellationException)
        assertTrue(propagated === cancellation || propagated?.cause === cancellation)
        children.closeAndJoinSubscriptions()
    }

    @Test
    fun `deleted recording refreshes disk space once after the server cache settles`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        val children = startDiskSpaceRefresh(gateway, metadata, generation)
        try {
            assertEquals(DvrDiskSpaceState.Current(INITIAL_DISK_SPACE), metadata.diskSpaceState())
            gateway.diskSpace = GatewayResult.Ok(FREED_DISK_SPACE)
            metadata.acceptMetadata(MetadataEvent.DvrEntryDeleted(generation, DvrEntryId(1)))
            advanceTimeBy(20.seconds)
            assertEquals(1, gateway.diskSpaceGenerations.size, "The refresh waits for the server's 15 s cache")
            runCurrent()
            assertEquals(listOf(generation, generation), gateway.diskSpaceGenerations)
            assertEquals(DvrDiskSpaceState.Current(FREED_DISK_SPACE), metadata.diskSpaceState())
            advanceTimeBy(5.minutes)
            assertEquals(2, gateway.diskSpaceGenerations.size, "The change restarts the periodic interval")
            runCurrent()
            assertEquals(3, gateway.diskSpaceGenerations.size)
        } finally {
            children.cancelAndJoinBackgroundEnrichment()
            children.closeAndJoinSubscriptions()
        }
    }

    @Test
    fun `a burst of recording changes refreshes disk space once after the last change`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        val children = startDiskSpaceRefresh(gateway, metadata, generation)
        try {
            metadata.acceptMetadata(MetadataEvent.DvrEntryAdded(generation, scheduledRecording(2)))
            advanceTimeBy(15.seconds)
            metadata.updateCurrentRecording(generation, id = 1, path = "/moved.ts")
            advanceTimeBy(15.seconds)
            metadata.acceptMetadata(MetadataEvent.DvrEntryDeleted(generation, DvrEntryId(2)))
            advanceTimeBy(20.seconds)
            assertEquals(1, gateway.diskSpaceGenerations.size, "Each change restarts the settle delay")
            runCurrent()
            assertEquals(2, gateway.diskSpaceGenerations.size)
            advanceTimeBy(4.minutes)
            assertEquals(2, gateway.diskSpaceGenerations.size)
        } finally {
            children.cancelAndJoinBackgroundEnrichment()
            children.closeAndJoinSubscriptions()
        }
    }

    @Test
    fun `recording statistics patches never refresh disk space`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        val children = startDiskSpaceRefresh(gateway, metadata, generation)
        try {
            repeat(10) { index ->
                metadata.acceptMetadata(MetadataEvent.DvrEntryStatsUpdated(
                    generation,
                    GatewayDvrStats(DvrEntryId(1), "recording-uuid", DvrEntryState.RECORDING, dataSizeBytes = 128L + index),
                ))
                advanceTimeBy(10.seconds)
            }
            advanceTimeBy(3.minutes)
            assertEquals(1, gateway.diskSpaceGenerations.size)
        } finally {
            children.cancelAndJoinBackgroundEnrichment()
            children.closeAndJoinSubscriptions()
        }
    }

    @Test
    fun `disk space refreshes every five minutes without recording changes`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        val children = startDiskSpaceRefresh(gateway, metadata, generation)
        try {
            gateway.diskSpace = GatewayResult.Ok(FREED_DISK_SPACE)
            advanceTimeBy(5.minutes)
            assertEquals(1, gateway.diskSpaceGenerations.size)
            runCurrent()
            assertEquals(2, gateway.diskSpaceGenerations.size)
            assertEquals(DvrDiskSpaceState.Current(FREED_DISK_SPACE), metadata.diskSpaceState())
            advanceTimeBy(5.minutes)
            runCurrent()
            assertEquals(3, gateway.diskSpaceGenerations.size)
        } finally {
            children.cancelAndJoinBackgroundEnrichment()
            children.closeAndJoinSubscriptions()
        }
    }

    @Test
    fun `teardown cancels a pending disk space refresh`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        val children = startDiskSpaceRefresh(gateway, metadata, generation)
        try {
            metadata.acceptMetadata(MetadataEvent.DvrEntryDeleted(generation, DvrEntryId(1)))
            advanceTimeBy(20.seconds)
            runCurrent()
            assertEquals(2, gateway.diskSpaceGenerations.size)
            metadata.acceptMetadata(MetadataEvent.DvrEntryAdded(generation, scheduledRecording(2)))
            advanceTimeBy(10.seconds)
        } finally {
            children.cancelAndJoinBackgroundEnrichment()
            children.closeAndJoinSubscriptions()
        }
        advanceTimeBy(10.minutes)
        runCurrent()
        assertEquals(2, gateway.diskSpaceGenerations.size)
    }

    @Test
    fun `a late disk space refresh never publishes into a replacement generation`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        val children = startDiskSpaceRefresh(gateway, metadata, generation)
        val release = CompletableDeferred<Unit>()
        try {
            gateway.diskSpaceAction = { _ ->
                release.await()
                GatewayResult.Ok(FREED_DISK_SPACE)
            }
            metadata.acceptMetadata(MetadataEvent.DvrEntryDeleted(generation, DvrEntryId(1)))
            advanceTimeBy(20.seconds)
            runCurrent()
            assertEquals(2, gateway.diskSpaceGenerations.size)
            val replacement = GatewayGeneration()
            metadata.bindGeneration(replacement)
            metadata.acceptMetadata(MetadataEvent.InitialSyncCompleted(replacement))
            metadata.acceptMetadata(MetadataEvent.DvrEntryAdded(replacement, scheduledRecording(3)))
            metadata.acceptMetadata(MetadataEvent.DvrEntryAdded(replacement, scheduledRecording(4)))
            release.complete(Unit)
            runCurrent()
            assertEquals(DvrDiskSpaceState.Synchronizing(INITIAL_DISK_SPACE), metadata.diskSpaceState())
            advanceTimeBy(1.minutes)
            assertEquals(2, gateway.diskSpaceGenerations.size, "A replacement's changes never trigger the old job")
        } finally {
            children.cancelAndJoinBackgroundEnrichment()
            children.closeAndJoinSubscriptions()
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `a failed disk space refresh keeps the last value as stale until the next success`(throws: Boolean) = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        val children = startDiskSpaceRefresh(gateway, metadata, generation)
        try {
            gateway.diskSpace = GatewayResult.Timeout
            if (throws) gateway.diskSpaceAction = { _ -> throw IllegalStateException("private failure") }
            metadata.acceptMetadata(MetadataEvent.DvrEntryDeleted(generation, DvrEntryId(1)))
            advanceTimeBy(20.seconds)
            runCurrent()
            assertEquals(2, gateway.diskSpaceGenerations.size)
            assertEquals(DvrDiskSpaceState.Stale(INITIAL_DISK_SPACE), metadata.diskSpaceState())
            gateway.diskSpace = GatewayResult.Ok(FREED_DISK_SPACE)
            gateway.diskSpaceAction = { _ -> gateway.diskSpace }
            advanceTimeBy(5.minutes)
            runCurrent()
            assertEquals(3, gateway.diskSpaceGenerations.size)
            assertEquals(DvrDiskSpaceState.Current(FREED_DISK_SPACE), metadata.diskSpaceState())
        } finally {
            children.cancelAndJoinBackgroundEnrichment()
            children.closeAndJoinSubscriptions()
        }
    }

    @Test
    fun `continuous recording updates still refresh disk space at the periodic deadline`() = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        val children = startDiskSpaceRefresh(gateway, metadata, generation)
        var updates = 0
        fun update() = metadata.updateCurrentRecording(generation, id = 1, path = "/moved-${updates++}.ts")
        try {
            advanceTimeBy(10.seconds)
            update()
            repeat(19) {
                advanceTimeBy(15.seconds)
                update()
            }
            advanceTimeBy(5.seconds)
            assertEquals(1, gateway.diskSpaceGenerations.size, "Updates arrive faster than the settle delay")
            runCurrent()
            assertEquals(2, gateway.diskSpaceGenerations.size, "The deadline caps an unsettled burst")
            repeat(20) {
                advanceTimeBy(15.seconds)
                update()
            }
            assertEquals(2, gateway.diskSpaceGenerations.size)
            runCurrent()
            assertEquals(3, gateway.diskSpaceGenerations.size, "The periodic cadence continues")
            repeat(19) {
                advanceTimeBy(15.seconds)
                update()
            }
            advanceTimeBy(15.seconds)
            runCurrent()
            assertEquals(4, gateway.diskSpaceGenerations.size, "The deadline cuts off the burst 15 s after its last change")
            advanceTimeBy(20.seconds)
            runCurrent()
            assertEquals(5, gateway.diskSpaceGenerations.size, "The cut-off burst still gets a settled query")
        } finally {
            children.cancelAndJoinBackgroundEnrichment()
            children.closeAndJoinSubscriptions()
        }
    }

    @Test
    fun `recording changes during initial sync never cause an extra disk space query`() = runTest {
        val gateway = SubscriptionGateway().apply { diskSpace = GatewayResult.Ok(INITIAL_DISK_SPACE) }
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        val children = PlaybackSessionChildren(gateway, metadata, StandardTestDispatcher(testScheduler))
        metadata.bindGeneration(generation)
        metadata.acceptMetadata(MetadataEvent.DvrEntryAdded(generation, scheduledRecording(2)))
        metadata.acceptMetadata(MetadataEvent.DvrEntryAdded(generation, scheduledRecording(3)))
        metadata.acceptMetadata(
            MetadataEvent.DvrEntryUpdated(
                generation,
                GatewayDvrEntry(id = DvrEntryId(2), uuid = "scheduled-2", state = DvrEntryState.RECORDING),
            ),
        )
        metadata.acceptMetadata(MetadataEvent.DvrEntryDeleted(generation, DvrEntryId(3)))
        metadata.acceptMetadata(MetadataEvent.InitialSyncCompleted(generation))
        children.bindGeneration(generation)
        try {
            assertTrue(children.prepareBackgroundEnrichment(generation) {})
            assertTrue(children.startBackgroundEnrichment(generation))
            runCurrent()
            assertEquals(1, gateway.diskSpaceGenerations.size)
            advanceTimeBy(4.minutes)
            assertEquals(1, gateway.diskSpaceGenerations.size, "The initial query covers the synchronized entries")
        } finally {
            children.cancelAndJoinBackgroundEnrichment()
            children.closeAndJoinSubscriptions()
        }
    }

    @Test
    fun `a recording change before the enrichment starts refreshes disk space once settled`() = runTest {
        val gateway = SubscriptionGateway().apply { diskSpace = GatewayResult.Ok(INITIAL_DISK_SPACE) }
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        val children = PlaybackSessionChildren(gateway, metadata, StandardTestDispatcher(testScheduler))
        metadata.bindCurrentRecording(generation, id = 1, sizeBytes = 64)
        children.bindGeneration(generation)
        try {
            assertTrue(children.prepareBackgroundEnrichment(generation) {})
            metadata.acceptMetadata(MetadataEvent.DvrEntryDeleted(generation, DvrEntryId(1)))
            assertTrue(children.startBackgroundEnrichment(generation))
            runCurrent()
            assertEquals(1, gateway.diskSpaceGenerations.size)
            gateway.diskSpace = GatewayResult.Ok(FREED_DISK_SPACE)
            advanceTimeBy(20.seconds)
            assertEquals(1, gateway.diskSpaceGenerations.size)
            runCurrent()
            assertEquals(2, gateway.diskSpaceGenerations.size, "The early change is not absorbed")
            assertEquals(DvrDiskSpaceState.Current(FREED_DISK_SPACE), metadata.diskSpaceState())
            advanceTimeBy(4.minutes)
            assertEquals(2, gateway.diskSpaceGenerations.size)
        } finally {
            children.cancelAndJoinBackgroundEnrichment()
            children.closeAndJoinSubscriptions()
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `recording changes refresh disk space once after the server cache settles`(batched: Boolean) = runTest {
        val gateway = SubscriptionGateway()
        val metadata = PhaseOneSessionMetadata()
        val generation = GatewayGeneration()
        val children = startDiskSpaceRefresh(gateway, metadata, generation)
        try {
            val added = MetadataEvent.DvrEntryAdded(generation, scheduledRecording(2))
            if (batched) {
                metadata.acceptMetadataBatch(listOf(added, MetadataEvent.DvrEntryDeleted(generation, DvrEntryId(2))))
            } else {
                metadata.acceptMetadata(added)
            }
            advanceTimeBy(20.seconds)
            assertEquals(1, gateway.diskSpaceGenerations.size)
            runCurrent()
            assertEquals(2, gateway.diskSpaceGenerations.size)
            advanceTimeBy(4.minutes)
            assertEquals(2, gateway.diskSpaceGenerations.size)
        } finally {
            children.cancelAndJoinBackgroundEnrichment()
            children.closeAndJoinSubscriptions()
        }
    }

    private fun TestScope.startDiskSpaceRefresh(
        gateway: SubscriptionGateway,
        metadata: PhaseOneSessionMetadata,
        generation: GatewayGeneration,
    ): PlaybackSessionChildren {
        gateway.diskSpace = GatewayResult.Ok(INITIAL_DISK_SPACE)
        val children = PlaybackSessionChildren(gateway, metadata, StandardTestDispatcher(testScheduler))
        metadata.bindCurrentRecording(generation, id = 1, sizeBytes = 64)
        children.bindGeneration(generation)
        assertTrue(children.prepareBackgroundEnrichment(generation) {})
        assertTrue(children.startBackgroundEnrichment(generation))
        runCurrent()
        assertEquals(listOf(generation), gateway.diskSpaceGenerations, "The initial query runs once after sync")
        return children
    }
}

private val INITIAL_DISK_SPACE = DvrDiskSpace(freeBytes = 100L, usedBytes = 900L, totalBytes = 1_000L)
private val FREED_DISK_SPACE = DvrDiskSpace(freeBytes = 600L, usedBytes = 400L, totalBytes = 1_000L)

private fun SessionMetadata.diskSpaceState(): DvrDiskSpaceState = observation.value.dvrDiskSpaceState

private fun scheduledRecording(id: Long): GatewayDvrEntry = GatewayDvrEntry(
    id = DvrEntryId(id),
    uuid = "scheduled-$id",
    state = DvrEntryState.SCHEDULED,
)

private class SubscriptionGateway : ProtocolGateway {
    internal var serverTime: (GatewayGeneration) -> Instant? = { null }
    internal val epgTargets = mutableListOf<Instant>()
    override fun estimatedServerTime(generation: GatewayGeneration): Instant? = serverTime(generation)
    private val lock = Any()
    private val live = java.util.Collections.newSetFromMap(
        IdentityHashMap<GatewayGeneration, Boolean>(),
    )
    private val streams = IdentityHashMap<GatewayGeneration, Channel<SubscriptionEvent>>()

    internal val collectedGenerations = ArrayList<GatewayGeneration>()
    internal val collectedIds = ArrayList<SubscriptionId>()
    internal val unsubscribedGenerations = ArrayList<GatewayGeneration>()
    internal val unsubscribedIds = ArrayList<SubscriptionId>()
    internal val requestedTimeshiftPeriods = ArrayList<Duration>()
    internal val requestedStreamProfileUuids = ArrayList<String?>()
    internal val profileDiscoveryGenerations = ArrayList<GatewayGeneration>()
    internal val skippedTargets = ArrayList<SubscriptionSeekTarget>()
    internal val nearLiveGenerations = ArrayList<GatewayGeneration>()
    internal val nearLiveIds = ArrayList<SubscriptionId>()
    internal val nearLiveStatuses = ArrayList<SubscriptionEvent.Timeshift>()
    internal val nearLiveMargins = ArrayList<Long>()
    internal val subscriptionSpeeds = ArrayList<Int>()
    internal val requestedPriorities = ArrayList<LiveSubscriptionPriority>()
    internal val priorityChanges = ArrayList<LiveSubscriptionPriority>()
    internal val priorityChangeGenerations = ArrayList<GatewayGeneration>()
    internal val openedRecordingGenerations = ArrayList<GatewayGeneration>()
    internal val openedRecordingIds = ArrayList<DvrEntryId>()
    internal val seekedRecordingGenerations = ArrayList<GatewayGeneration>()
    internal val seekedRecordingPositions = ArrayList<Long>()
    internal val readRecordingGenerations = ArrayList<GatewayGeneration>()
    internal val closedRecordingGenerations = ArrayList<GatewayGeneration>()
    internal val loadedArtworkGenerations = ArrayList<GatewayGeneration>()
    internal val loadedArtworkIds = ArrayList<ArtworkId>()
    internal var recordingOpenResult: GatewayResult<GatewayRecordingFile> =
        GatewayResult.Ok(GatewayRecordingFile(handleId = 7L, sizeBytes = 64L, protocolVersion = 27))
    internal var beforeRecordingOpenResult: (suspend () -> Unit)? = null
    internal var artworkLoadResult: GatewayResult<ByteArray> = GatewayResult.NotSupported
    internal var artworkLoadAction:
        suspend (GatewayGeneration, ArtworkId) -> GatewayResult<ByteArray> = { _, _ ->
            artworkLoadResult
        }
    internal var streamProfilesAction: suspend (GatewayGeneration) -> GatewayResult<List<StreamProfile>> = {
        GatewayResult.NotSupported
    }
    internal val diskSpaceGenerations = ArrayList<GatewayGeneration>()
    internal var diskSpace: GatewayResult<DvrDiskSpace> = GatewayResult.Ok(DvrDiskSpace(0, 0, 0))
    internal var diskSpaceAction: suspend (GatewayGeneration) -> GatewayResult<DvrDiskSpace> = { diskSpace }
    internal var grantedTimeshiftSeconds: Long? = null
    internal var nearLiveAction: suspend () -> SubscriptionOperationResult<Unit> = {
        SubscriptionOperationResult.Ok(Unit)
    }
    internal var unsubscribeCount: Int = 0
        private set

    override val connectionState = MutableStateFlow<GatewayState>(GatewayState.Disconnected)
    override val metadata: Flow<MetadataEvent> = emptyFlow()
    override suspend fun awaitConnectionFailure(generation: GatewayGeneration): GatewayConnectionFailure =
        kotlinx.coroutines.awaitCancellation()

    override suspend fun connect(server: ServerConfiguration): GatewayConnectResult =
        error("Connection is not used by this test")

    override suspend fun disconnect() = Unit

    override suspend fun shutdown() = Unit

    override fun <T> commitIfLive(
        generation: GatewayGeneration,
        block: () -> T,
    ): T? = synchronized(lock) {
        if (live.add(generation) || generation in live) block() else null
    }

    override suspend fun enableInitialMetadata(generation: GatewayGeneration): GatewayResult<Unit> =
        GatewayResult.Ok(Unit)

    override suspend fun queryEpg(
        generation: GatewayGeneration,
        channelId: ChannelId,
        maxTime: Instant,
    ): GatewayResult<List<GatewayEpgQueryEvent>> {
        epgTargets += maxTime
        return GatewayResult.Ok(emptyList())
    }

    override suspend fun getDvrConfigs(
        generation: GatewayGeneration,
    ): GatewayResult<List<DvrConfiguration>> = GatewayResult.Ok(emptyList())

    override suspend fun getDiskSpace(
        generation: GatewayGeneration,
    ): GatewayResult<DvrDiskSpace> {
        diskSpaceGenerations += generation
        return diskSpaceAction(generation)
    }

    override suspend fun getStreamProfiles(
        generation: GatewayGeneration,
    ): GatewayResult<List<StreamProfile>> {
        profileDiscoveryGenerations += generation
        return streamProfilesAction(generation)
    }

    override suspend fun getDvrCutpoints(
        generation: GatewayGeneration,
        id: DvrEntryId,
    ): GatewayResult<List<DvrCutpoint>> = GatewayResult.NotSupported

    override suspend fun scheduleDvrEntry(
        generation: GatewayGeneration,
        request: DvrScheduleRequest,
    ): GatewayResult<DvrEntryId> = GatewayResult.NotSupported

    override suspend fun updateDvrEntry(
        generation: GatewayGeneration,
        id: DvrEntryId,
        update: DvrEntryUpdate,
        configName: String?,
    ): GatewayResult<Unit> = GatewayResult.NotSupported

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
    ): GatewayResult<Unit> = GatewayResult.NotSupported

    override suspend fun loadArtwork(
        generation: GatewayGeneration,
        id: ArtworkId,
    ): GatewayResult<ByteArray> {
        loadedArtworkGenerations += generation
        loadedArtworkIds += id
        return artworkLoadAction(generation, id)
    }

    override suspend fun openRecordingFile(
        generation: GatewayGeneration,
        id: DvrEntryId,
    ): GatewayResult<GatewayRecordingFile> {
        openedRecordingGenerations += generation
        openedRecordingIds += id
        beforeRecordingOpenResult?.invoke()
        return recordingOpenResult
    }

    override suspend fun seekRecordingFile(
        generation: GatewayGeneration,
        file: GatewayRecordingFile,
        position: Long,
    ): GatewayResult<Long> {
        seekedRecordingGenerations += generation
        seekedRecordingPositions += position
        return GatewayResult.Ok(position)
    }

    override suspend fun readRecordingFile(
        generation: GatewayGeneration,
        file: GatewayRecordingFile,
        position: Long,
        destination: ByteArray,
        destinationOffset: Int,
        length: Int,
    ): GatewayResult<Int> {
        readRecordingGenerations += generation
        destination.fill(1, destinationOffset, destinationOffset + length)
        return GatewayResult.Ok(length)
    }

    override suspend fun closeRecordingFile(
        generation: GatewayGeneration,
        file: GatewayRecordingFile,
    ): GatewayResult<Unit> {
        closedRecordingGenerations += generation
        return GatewayResult.Ok(Unit)
    }

    override fun subscription(
        generation: GatewayGeneration,
        id: SubscriptionId,
    ): Flow<SubscriptionEvent> = flow {
        val stream = synchronized(lock) {
            live += generation
            collectedGenerations += generation
            collectedIds += id
            Channel<SubscriptionEvent>(Channel.UNLIMITED).also { streams[generation] = it }
        }
        for (event in stream) emit(event)
    }

    override suspend fun subscribe(
        generation: GatewayGeneration,
        id: SubscriptionId,
        channelId: ChannelId,
        timeshiftPeriod: Duration,
    ): SubscriptionOperationResult<SubscriptionConfirmation> {
        synchronized(lock) { requestedTimeshiftPeriods += timeshiftPeriod }
        return SubscriptionOperationResult.Ok(
            SubscriptionConfirmation(null, null, null, grantedTimeshiftSeconds),
        )
    }

    override suspend fun subscribe(
        generation: GatewayGeneration,
        id: SubscriptionId,
        channelId: ChannelId,
        streamProfileUuid: String?,
        timeshiftPeriod: Duration,
    ): SubscriptionOperationResult<SubscriptionConfirmation> {
        requestedStreamProfileUuids += streamProfileUuid
        return subscribe(generation, id, channelId, timeshiftPeriod)
    }

    override suspend fun subscribe(
        generation: GatewayGeneration,
        id: SubscriptionId,
        channelId: ChannelId,
        streamProfileUuid: String?,
        timeshiftPeriod: Duration,
        priority: LiveSubscriptionPriority,
    ): SubscriptionOperationResult<SubscriptionConfirmation> {
        synchronized(lock) { requestedPriorities += priority }
        return subscribe(generation, id, channelId, streamProfileUuid, timeshiftPeriod)
    }

    override suspend fun changeSubscriptionPriority(
        generation: GatewayGeneration,
        id: SubscriptionId,
        priority: LiveSubscriptionPriority,
    ): SubscriptionOperationResult<Unit> {
        synchronized(lock) {
            priorityChangeGenerations += generation
            priorityChanges += priority
        }
        return SubscriptionOperationResult.Ok(Unit)
    }

    override suspend fun skipSubscription(
        generation: GatewayGeneration,
        id: SubscriptionId,
        target: SubscriptionSeekTarget,
    ): SubscriptionOperationResult<Unit> {
        synchronized(lock) { skippedTargets += target }
        return SubscriptionOperationResult.Ok(Unit)
    }

    override suspend fun skipSubscriptionNearLive(
        generation: GatewayGeneration,
        id: SubscriptionId,
        status: SubscriptionEvent.Timeshift,
        marginSeconds: Long,
    ): SubscriptionOperationResult<Unit> {
        synchronized(lock) {
            nearLiveGenerations += generation
            nearLiveIds += id
            nearLiveStatuses += status
            nearLiveMargins += marginSeconds
        }
        return nearLiveAction()
    }

    override suspend fun speedSubscription(
        generation: GatewayGeneration,
        id: SubscriptionId,
        speed: Int,
    ): SubscriptionOperationResult<Unit> {
        subscriptionSpeeds += speed
        return SubscriptionOperationResult.Ok(Unit)
    }

    override suspend fun unsubscribe(
        generation: GatewayGeneration,
        id: SubscriptionId,
    ): SubscriptionOperationResult<Unit> {
        synchronized(lock) {
            unsubscribeCount += 1
            unsubscribedGenerations += generation
            unsubscribedIds += id
            streams[generation]
        }?.close()
        return SubscriptionOperationResult.Ok(Unit)
    }

    internal suspend fun emitStarted(generation: GatewayGeneration) {
        val stream = synchronized(lock) { streams.getValue(generation) }
        stream.send(
            SubscriptionEvent.Started(
                streams = listOf(stream()),
                codecMetadata = null,
            ),
        )
    }

    internal suspend fun emitStopped(generation: GatewayGeneration) {
        val stream = synchronized(lock) { streams.getValue(generation) }
        stream.send(SubscriptionEvent.Stopped(SubscriptionCondition.NO_DETAIL))
    }


    internal suspend fun emitSkipped(generation: GatewayGeneration, outcome: SkipOutcome) {
        val stream = synchronized(lock) { streams.getValue(generation) }
        stream.send(
            SubscriptionEvent.Skipped(
                absolute = null,
                outcome = outcome,
                time = null,
                sizeBytes = null,
            ),
        )
    }

    internal suspend fun emitTimeshift(
        generation: GatewayGeneration,
        start: Long,
        end: Long,
    ) {
        val stream = synchronized(lock) { streams.getValue(generation) }
        stream.send(
            SubscriptionEvent.Timeshift(
                full = 1,
                shift = start - end,
                start = start,
                end = end,
                speed = 100,
            ),
        )
    }

    internal suspend fun emitTerminated(
        generation: GatewayGeneration,
        reason: SubscriptionTermination,
    ) {
        val stream = synchronized(lock) { streams.getValue(generation) }
        stream.send(SubscriptionEvent.Terminated(reason))
    }

    internal fun complete(generation: GatewayGeneration) {
        synchronized(lock) { streams[generation] }?.close()
    }

    internal suspend fun emitPacket(generation: GatewayGeneration) {
        val stream = synchronized(lock) { streams.getValue(generation) }
        stream.send(
            SubscriptionEvent.Packet(
                frameType = at.bernhardberger.tvheadend.sdk.playback.MuxFrameType.I,
                streamIndex = StreamIndex(0L),
                decodingTimeUs = 1L,
                presentationTimeUs = 2L,
                durationUs = 3L,
                payload = object : at.bernhardberger.tvheadend.sdk.playback.SubscriptionBinary {
                    override val size: Int = 0

                    override fun copyInto(destination: ByteArray, destinationOffset: Int): Int = 0
                },
            ),
        )
    }
}

private fun PhaseOneSessionMetadata.bindKnownChannels(
    generation: GatewayGeneration,
    vararg channelIds: Long,
) {
    bindGeneration(generation)
    channelIds.forEach { channelId ->
        acceptMetadata(
            MetadataEvent.ChannelAdded(
                generation,
                GatewayChannelMetadata(
                    id = ChannelId(channelId),
                    name = null,
                    uuid = null,
                    number = null,
                    numberMinor = null,
                    icon = null,
                    currentEventId = null,
                    nextEventId = null,
                    services = null,
                    tagIds = null,
                ),
            ),
        )
    }
    acceptMetadata(MetadataEvent.InitialSyncCompleted(generation))
    publishSessionState(
        state = SessionState.Ready(
            ServerCapabilities.create(CapabilityAccess.UNKNOWN, CapabilityAccess.UNKNOWN),
        ),
        progressCapability = RecordingProgressCapability.UNKNOWN,
        generation = generation,
    )
}

private fun PhaseOneSessionMetadata.bindCurrentRecording(
    generation: GatewayGeneration,
    id: Long,
    sizeBytes: Long,
    state: DvrEntryState = DvrEntryState.RECORDING,
) {
    bindGeneration(generation)
    acceptMetadata(
        MetadataEvent.DvrEntryAdded(
            generation,
            GatewayDvrEntry(
                id = DvrEntryId(id),
                uuid = "recording-uuid",
                files = listOf(
                    GatewayDvrRecordingFile(
                        fileId = 11L,
                        path = "/recording.ts",
                        start = Instant.fromEpochSeconds(1L),
                        stop = null,
                        sizeBytes = sizeBytes,
                    ),
                ),
                path = "/recording.ts",
                state = state,
                dataSizeBytes = sizeBytes,
            ),
        ),
    )
    acceptMetadata(MetadataEvent.InitialSyncCompleted(generation))
}

private fun PhaseOneSessionMetadata.updateCurrentRecording(
    generation: GatewayGeneration,
    id: Long,
    path: String,
    state: DvrEntryState = DvrEntryState.RECORDING,
    failure: GatewayDvrFailure? = null,
) {
    acceptMetadata(
        MetadataEvent.DvrEntryUpdated(
            generation,
            GatewayDvrEntry(
                id = DvrEntryId(id),
                uuid = "recording-uuid",
                files = listOf(
                    GatewayDvrRecordingFile(
                        fileId = 11L,
                        path = path,
                        start = Instant.fromEpochSeconds(1L),
                        stop = null,
                        sizeBytes = 64L,
                    ),
                ),
                path = path,
                state = state,
                failure = failure,
                dataSizeBytes = 64L,
            ),
        ),
    )
}

private fun stream(): SubscriptionStream = SubscriptionStream(
    index = StreamIndex(0L),
    type = SubscriptionStreamType.H264,
    language = null,
    compositionId = null,
    ancillaryId = null,
    width = null,
    height = null,
    frameDuration = null,
    aspectNumerator = null,
    aspectDenominator = null,
    audioType = null,
    audioVersion = null,
    channelCount = null,
    rate = null,
    rdsUecp = null,
)

private fun dvrState(name: String): DvrEntryState =
    listOf(
        DvrEntryState.RECORDING,
        DvrEntryState.RECORDING_ERROR,
        DvrEntryState.COMPLETED,
        DvrEntryState.COMPLETED_ERROR,
        DvrEntryState.MISSED,
    ).single { state -> state.toString() == name }
