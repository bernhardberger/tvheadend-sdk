package at.bernhardberger.tvheadend.sdk.core

import at.bernhardberger.tvheadend.sdk.core.gateway.htsp.HtspProtocolGateway
import at.bernhardberger.tvheadend.sdk.core.session.PlaybackSessionChildren
import at.bernhardberger.tvheadend.sdk.core.session.SessionChildren
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.TestTimeSource
import kotlin.time.TimeSource
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir

internal class TvheadendSessionFactoryTest {
    @TempDir
    lateinit var cacheRoot: File

    private val elapsedTimeSource = TestTimeSource()

    @Test
    fun `fresh equal policies and policy-free lookup reuse configured owner`() = runTest {
        val first = createTvheadendSession(
            EpgCoveragePolicy.create(7.days, 123),
            MetadataCachePolicy.create(cacheRoot),
            elapsedTimeSource,
        )
        try {
            assertSame(first, createTvheadendSession())
            assertSame(
                first,
                createTvheadendSession(
                    EpgCoveragePolicy.create(7.days, 123),
                    MetadataCachePolicy.create(File(cacheRoot, "unused/..")),
                    elapsedTimeSource,
                ),
            )
        } finally {
            first.shutdown()
        }
    }

    @Test
    fun `each conflicting policy field throws without exposing configuration`() = runTest {
        val policy = EpgCoveragePolicy.create(7.days, 123)
        val cache = MetadataCachePolicy.create(cacheRoot)
        val first = createTvheadendSession(policy, cache, elapsedTimeSource)
        try {
            val conflictingCalls = listOf<() -> TvheadendSession>(
                { createTvheadendSession(EpgCoveragePolicy.create(6.days, 123), cache, elapsedTimeSource) },
                { createTvheadendSession(EpgCoveragePolicy.create(7.days, 124), cache, elapsedTimeSource) },
                { createTvheadendSession(policy, elapsedTimeSource) },
                { createTvheadendSession(policy, cache, TestTimeSource()) },
                {
                    createTvheadendSession(
                        policy,
                        MetadataCachePolicy.create(File(cacheRoot, "different")),
                        elapsedTimeSource,
                    )
                },
                {
                    createTvheadendSession(
                        policy,
                        MetadataCachePolicy.create(cacheRoot, metadataRetention = 8.days),
                        elapsedTimeSource,
                    )
                },
                {
                    createTvheadendSession(
                        policy,
                        MetadataCachePolicy.create(cacheRoot, artworkRetention = 31.days),
                        elapsedTimeSource,
                    )
                },
                {
                    createTvheadendSession(
                        policy,
                        MetadataCachePolicy.create(cacheRoot, artworkMaxBytes = 1),
                        elapsedTimeSource,
                    )
                },
            )
            conflictingCalls.forEach { acquire ->
                val error = assertThrows(IllegalStateException::class.java) { acquire() }
                assertTrue(
                    error.message == "The active Tvheadend session has a different configuration",
                    "Conflict message changed",
                )
                assertSame(first, createTvheadendSession())
            }
        } finally {
            first.shutdown()
        }
    }

    @Test
    fun `shutdown releases configuration and permits different policies`() = runTest {
        val first = createTvheadendSession(EpgCoveragePolicy.create(7.days), elapsedTimeSource)
        try {
            assertThrows(IllegalStateException::class.java) {
                createTvheadendSession(
                    EpgCoveragePolicy.create(7.days),
                    MetadataCachePolicy.create(cacheRoot),
                    elapsedTimeSource,
                )
            }
        } finally {
            first.shutdown()
        }
        val replacement = createTvheadendSession(
            EpgCoveragePolicy.create(2.days),
            MetadataCachePolicy.create(cacheRoot),
            elapsedTimeSource,
        )
        try {
            assertNotSame(first, replacement)
            assertSame(replacement, createTvheadendSession())
        } finally {
            replacement.shutdown()
        }
    }

    @Test
    fun `shutdown in progress retains the owner and rejects conflicting policies`() = runTest {
        val shuttingDown = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val children = object : SessionChildren by SessionChildren.None {
            override suspend fun closeAndJoinSubscriptions() {
                shuttingDown.complete(Unit)
                release.await()
            }
        }
        val first = SessionRegistry.acquire(
            EpgCoveragePolicy.create(7.days),
            elapsedTimeSource = elapsedTimeSource,
        ) { policy, _, timeSource ->
            SessionRegistry.createOwner(policy, timeSource, childrenFactory = { _, _, _ -> children })
        }
        val shutdown = launch { first.shutdown() }
        try {
            shuttingDown.await()
            assertFalse(shutdown.isCompleted)
            assertSame(first, createTvheadendSession())
            assertSame(first, createTvheadendSession(EpgCoveragePolicy.create(7.days), elapsedTimeSource))
            assertThrows(IllegalStateException::class.java) {
                createTvheadendSession(EpgCoveragePolicy.create(2.days), elapsedTimeSource)
            }
            assertThrows(IllegalStateException::class.java) {
                createTvheadendSession(EpgCoveragePolicy.create(7.days), TestTimeSource())
            }
            assertThrows(IllegalStateException::class.java) {
                createTvheadendSession(
                    EpgCoveragePolicy.create(7.days),
                    MetadataCachePolicy.create(cacheRoot),
                    elapsedTimeSource,
                )
            }
        } finally {
            release.complete(Unit)
            shutdown.join()
        }
        val replacement = createTvheadendSession(EpgCoveragePolicy.create(2.days), elapsedTimeSource)
        try {
            assertNotSame(first, replacement)
        } finally {
            replacement.shutdown()
        }
    }

    @Test
    fun `concurrent policy requests share one owner and reject conflicts`() = runTest {
        for (conflicting in listOf(false, true)) {
            val policies = List(8) { EpgCoveragePolicy.create(7.days, if (conflicting) it + 1 else 123) }
            val results = acquireConcurrently(policies)
            try {
                assertEquals(if (conflicting) 1 else 8, results.count { it.isSuccess }, "conflicting=$conflicting")
                assertEquals(if (conflicting) 7 else 0,
                    results.count { it.exceptionOrNull() is IllegalStateException }, "conflicting=$conflicting")
                val first = results.first { it.isSuccess }.getOrThrow()
                results.filter { it.isSuccess }.forEach { assertSame(first, it.getOrThrow()) }
                assertSame(first, createTvheadendSession())
            } finally {
                results.mapNotNull { it.getOrNull() }.distinct().forEach { it.shutdown() }
            }
        }
    }

    private suspend fun acquireConcurrently(policies: List<EpgCoveragePolicy>): List<Result<TvheadendSession>> =
        coroutineScope {
            val ready = Channel<Unit>(policies.size)
            val start = CompletableDeferred<Unit>()
            val acquisitions = policies.map { policy ->
                async(Dispatchers.Default) {
                    ready.send(Unit)
                    start.await()
                    try {
                        Result.success(createTvheadendSession(policy, elapsedTimeSource))
                    } catch (failure: IllegalStateException) {
                        Result.failure(failure)
                    }
                }
            }
            repeat(policies.size) { ready.receive() }
            start.complete(Unit)
            acquisitions.awaitAll()
        }

    @Test
    fun `factory enforces one production owner and releases it after shutdown`() = runTest {
        val first = createTvheadendSession(EpgCoveragePolicy.create(7.days), elapsedTimeSource)
        val same = createTvheadendSession()
        assertSame(first, same)

        first.shutdown()
        val replacement = createTvheadendSession()
        try {
            assertNotSame(first, replacement)
        } finally {
            replacement.shutdown()
        }
    }

    @Test
    fun `factory passes the policy and time source to the gateway and the policy to the worker`() = runTest {
        val policy = EpgCoveragePolicy.create(
            futureHorizon = 7.days,
            maximumRetainedEvents = 123,
        )
        var gatewayPolicy: EpgCoveragePolicy? = null
        var gatewayTimeSource: TimeSource? = null
        var workerPolicy: EpgCoveragePolicy? = null
        val owner = SessionRegistry.acquire(policy, elapsedTimeSource = elapsedTimeSource) { acquired, _, timeSource ->
            SessionRegistry.createOwner(
                epgCoveragePolicy = acquired,
                elapsedTimeSource = timeSource,
                gatewayFactory = { suppliedPolicy, suppliedTimeSource ->
                    gatewayPolicy = suppliedPolicy
                    gatewayTimeSource = suppliedTimeSource
                    HtspProtocolGateway(Dispatchers.Unconfined, suppliedPolicy, suppliedTimeSource)
                },
                childrenFactory = { gateway, metadata, settings ->
                    workerPolicy = settings.coveragePolicy
                    PlaybackSessionChildren(
                        gateway = gateway,
                        metadata = metadata,
                        dispatcher = Dispatchers.Unconfined,
                        epgSettings = settings,
                    )
                },
            )
        }

        try {
            assertSame(policy, gatewayPolicy)
            assertSame(elapsedTimeSource, gatewayTimeSource)
            assertSame(policy, workerPolicy)
        } finally {
            owner.shutdown()
        }
    }
}
