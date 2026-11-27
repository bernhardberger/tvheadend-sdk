@file:OptIn(at.bernhardberger.tvheadend.sdk.playback.ExperimentalTvheadendApi::class)

package at.bernhardberger.tvheadend.sdk.core.metadata

import at.bernhardberger.tvheadend.sdk.core.EpgCredit
import at.bernhardberger.tvheadend.sdk.core.EpgCreditRole

import at.bernhardberger.tvheadend.sdk.core.ChannelId
import at.bernhardberger.tvheadend.sdk.core.ArtworkId
import at.bernhardberger.tvheadend.sdk.core.EpgEpisodeId
import at.bernhardberger.tvheadend.sdk.core.EpgEvent
import at.bernhardberger.tvheadend.sdk.core.EpgSeriesLinkId
import at.bernhardberger.tvheadend.sdk.core.EventId
import at.bernhardberger.tvheadend.sdk.core.ProgrammeImage
import at.bernhardberger.tvheadend.sdk.core.RemoteArtworkUrl
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayChannelMetadata
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayEpgEvent
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayEpgQueryEvent
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayGeneration
import at.bernhardberger.tvheadend.sdk.core.gateway.MetadataEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

internal class EpgReducerTest {
    private val generation = GatewayGeneration()

    @Test
    fun `out of window query correction supersedes history without resurrecting live data`() {
        for (id in listOf(1L, 2L)) {
            val reducer = EpgReducer()
            addChannel(reducer, 1)
            reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20)))
            reducer.accept(MetadataEvent.EventDeleted(generation, EventId(1)), instant(20))
            reducer.retainOverlapping(instant(30), instant(40))
            val query = requireNotNull(reducer.beginQuery(ChannelId(1)))
            assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(query, instant(40), listOf(
                queryEvent(id, 1, 10, 20),
            ), retainFrom = 30))
            assertTrue(reducer.snapshot().historicalEvents.isEmpty())
            assertTrue(reducer.snapshot().events.isEmpty())
        }
    }

    @Test
    fun `query replacement at capacity accounts for removals in either response order`() {
        for (reverse in listOf(false, true)) {
            val reducer = EpgReducer(maximumRetainedEvents = 1)
            addChannel(reducer, 1)
            reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20)))
            reducer.retainOverlapping(instant(10), instant(40))
            val response = listOf(queryEvent(1, 1, 0, 9), queryEvent(2, 1, 20, 30))
            assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
                requireNotNull(reducer.beginQuery(ChannelId(1))), instant(40),
                if (reverse) response.reversed() else response,
                retainFrom = 10,
            ))
            assertEquals(listOf(EventId(2)), reducer.snapshot().events.map { it.id })
        }
    }

    @Test
    fun `staged new event corrected outside window frees its capacity atomically`() {
        val reducer = EpgReducer(maximumRetainedEvents = 1)
        addChannel(reducer, 1)
        reducer.retainOverlapping(instant(10), instant(40))
        assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
            requireNotNull(reducer.beginQuery(ChannelId(1))), instant(40), listOf(
                queryEvent(1, 1, 10, 20), queryEvent(1, 1, 0, 9), queryEvent(2, 1, 20, 30),
            ),
            retainFrom = 10,
        ))
        assertEquals(listOf(EventId(2)), reducer.snapshot().events.map { it.id })
    }

    @Test
    fun `admission retains inclusive past edge and ignores expired events for capacity`() {
        val reducer = EpgReducer(maximumRetainedEvents = 2)
        addChannel(reducer, 1)
        reducer.retainOverlapping(instant(10), instant(20))
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 0, 9)), retainFrom = 10)
        reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 0, 10)), retainFrom = 10)
        val query = requireNotNull(reducer.beginQuery(ChannelId(1)))
        assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(query, instant(30), listOf(
            GatewayEpgQueryEvent(EventId(3), ChannelId(1), instant(0), instant(9)),
            GatewayEpgQueryEvent(EventId(4), ChannelId(1), instant(20), instant(30)),
        ), retainFrom = 10))
        assertEquals(listOf(EventId(2), EventId(4)), reducer.snapshot().events.map { it.id })
        assertEquals(instant(30), reducer.snapshot().coverages.single().queriedTo)
        reducer.clear()
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 0, 9)))
        assertEquals(listOf(EventId(1)), reducer.snapshot().events.map { it.id })
    }

    @Test
    fun `moving an event outside retention removes it and fences stale query resurrection`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        reducer.retainOverlapping(instant(10), instant(20))
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20)))
        val query = requireNotNull(reducer.beginQuery(ChannelId(1)))
        reducer.accept(MetadataEvent.EventUpdated(generation, event(1, 1, 0, 9)), retainFrom = 10)
        assertTrue(reducer.snapshot().events.isEmpty())
        reducer.acceptSuccessfulQuery(query, instant(20), listOf(
            GatewayEpgQueryEvent(EventId(1), ChannelId(1), instant(10), instant(20)),
        ))
        assertTrue(reducer.snapshot().events.isEmpty())
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20)))
        reducer.acceptSuccessfulQuery(requireNotNull(reducer.beginQuery(ChannelId(1))), instant(30), listOf(
            GatewayEpgQueryEvent(EventId(1), ChannelId(1), instant(0), instant(9)),
        ), retainFrom = 10)
        assertTrue(reducer.snapshot().events.isEmpty())
        reducer.retainOverlapping(instant(20), instant(30))
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 21, 30)))
        assertEquals(listOf(EventId(1)), reducer.snapshot().events.map { it.id })
    }

    @Test
    fun `credits replace and clear without mutating retained snapshots`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        val actor = EpgCredit("Actor", EpgCreditRole.ACTOR)
        val writer = EpgCredit("Writer", EpgCreditRole.WRITER)
        val input = mutableListOf(actor)
        val added = GatewayEpgEvent(EventId(1), ChannelId(1), instant(10), instant(20), credits = input)
        input.clear()
        reducer.accept(MetadataEvent.EventAdded(generation, added))
        val retained = reducer.snapshot()
        assertEquals(listOf(actor), retained.events.single().credits)
        reducer.accept(MetadataEvent.EventUpdated(generation, GatewayEpgEvent(EventId(1), ChannelId(1), instant(10), instant(20), credits = listOf(actor))))
        assertSame(retained, reducer.snapshot())

        reducer.accept(MetadataEvent.EventUpdated(generation, event(1)))
        assertEquals(null, reducer.snapshot().events.single().credits)

        input.addAll(listOf(writer, actor))
        val updated = GatewayEpgEvent(EventId(1), ChannelId(1), instant(10), instant(20), credits = input)
        input.clear()
        reducer.accept(MetadataEvent.EventUpdated(generation, updated))
        assertEquals(listOf(writer, actor), reducer.snapshot().events.single().credits)
        reducer.accept(MetadataEvent.EventUpdated(generation, GatewayEpgEvent(EventId(1), ChannelId(1), instant(10), instant(20), credits = emptyList())))
        assertEquals(emptyList<EpgCredit>(), reducer.snapshot().events.single().credits)
        assertEquals(listOf(actor), retained.events.single().credits)
    }

    @Test
    fun `query credits and repeat flag replace previous metadata including absence like keywords`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        val credits = listOf(EpgCredit("Guest", EpgCreditRole.GUEST))
        for (value in listOf(credits, null, emptyList())) {
            val query = requireNotNull(reducer.beginQuery(ChannelId(1)))
            reducer.acceptSuccessfulQuery(query, instant(30), listOf(
                GatewayEpgQueryEvent(
                    EventId(1), ChannelId(1), instant(10), instant(20), credits = value,
                    isRepeat = value?.let { true },
                    imagePoster = value?.let { "imagecache/7" },
                    imageBackdrop = value?.let { "imagecache/8" },
                    imageStill = value?.let { "imagecache/9" },
                ),
            ))
            val event = reducer.snapshot().events.single()
            assertEquals(value, event.credits)
            assertEquals(value?.let { true }, event.isRepeat)
            assertEquals(
                listOf(7, 8, 9).map { id -> value?.let { ProgrammeImage.ImageCache(ArtworkId(id)) } },
                listOf(event.posterImage, event.backdropImage, event.stillImage),
            )
        }
    }

    @Test
    fun `event images expose only supported artwork identifiers`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        val url = "https://private.invalid/image"
        reducer.accept(MetadataEvent.EventAdded(
            generation,
            event(
                1, 1, 10, 20, image = "imagecache/7",
                imagePoster = "imagecache/8", imageBackdrop = url, imageStill = "imagecache/9",
            ),
        ))
        val typed = reducer.snapshot().events.single()
        assertEquals(ProgrammeImage.ImageCache(ArtworkId(8)), typed.posterImage)
        assertEquals(ProgrammeImage.Remote(requireNotNull(RemoteArtworkUrl.parse(url))), typed.backdropImage)
        assertEquals(ProgrammeImage.ImageCache(ArtworkId(9)), typed.stillImage)
        assertEquals(ArtworkId(7), reducer.snapshot().events.single().image)
        assertEquals(null, reducer.snapshot().events.single().remoteImage)
        reducer.accept(MetadataEvent.EventAdded(
            generation,
            event(1, 1, 10, 20, image = url, imageStill = ""),
        ))
        assertEquals(null, reducer.snapshot().events.single().image)
        assertEquals(RemoteArtworkUrl.parse(url), reducer.snapshot().events.single().remoteImage)
        val untyped = reducer.snapshot().events.single()
        assertEquals(null, untyped.posterImage)
        assertEquals(null, untyped.backdropImage)
        assertEquals(null, untyped.stillImage)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20, image = "private-uri")))
        assertEquals(null, reducer.snapshot().events.single().image)
        assertEquals(null, reducer.snapshot().events.single().remoteImage)
    }

    @Test
    fun `replacement invalidates history even when live capacity rejects replacement`() {
        val reducer = EpgReducer(maximumRetainedEvents = 1)
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20)))
        reducer.accept(MetadataEvent.EventDeleted(generation, EventId(1)), Instant.fromEpochSeconds(20))
        reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 30, 40)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(3, 1, 10, 20)))
        assertTrue(reducer.snapshot().historicalEvents.isEmpty())
        assertEquals(listOf(EventId(2)), reducer.snapshot().events.map { it.id })
    }

    @Test
    fun `history evicts oldest at capacity and rejects unknown time or premature deletion`() {
        val reducer = EpgReducer(maximumRetainedEvents = 2)
        addChannel(reducer, 1)
        for (id in 1L..3L) {
            reducer.accept(MetadataEvent.EventAdded(generation, event(id, 1, id * 10, id * 10 + 10)))
            reducer.accept(MetadataEvent.EventDeleted(generation, EventId(id)), Instant.fromEpochSeconds(40))
        }
        assertEquals(listOf(EventId(2), EventId(3)), reducer.snapshot().historicalEvents.map { it.id })
        reducer.accept(MetadataEvent.EventAdded(generation, event(4, 1, 50, 60)))
        reducer.accept(MetadataEvent.EventDeleted(generation, EventId(4)), Instant.fromEpochSeconds(40))
        reducer.accept(MetadataEvent.EventAdded(generation, event(5, 1, 1, 5)))
        reducer.accept(MetadataEvent.EventDeleted(generation, EventId(5)))
        assertEquals(listOf(EventId(2), EventId(3)), reducer.snapshot().historicalEvents.map { it.id })
        reducer.clear()
        assertTrue(reducer.snapshot().historicalEvents.isEmpty())
    }

    @Test
    fun `corrections and replacement supersede history and stale queries cannot restore deletion`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20)))
        val query = requireNotNull(reducer.beginQuery(ChannelId(1)))
        reducer.accept(MetadataEvent.EventDeleted(generation, EventId(1)), Instant.fromEpochSeconds(20))
        reducer.acceptSuccessfulQuery(query, Instant.fromEpochSeconds(30), listOf(
            GatewayEpgQueryEvent(EventId(1), ChannelId(1), Instant.fromEpochSeconds(10), Instant.fromEpochSeconds(20)),
        ))
        assertTrue(reducer.snapshot().events.isEmpty())
        reducer.accept(MetadataEvent.EventUpdated(generation, event(1, title = "corrected")))
        assertTrue(reducer.snapshot().historicalEvents.isEmpty())
        assertEquals("corrected", reducer.snapshot().events.single().title)
        reducer.accept(MetadataEvent.EventDeleted(generation, EventId(1)), Instant.fromEpochSeconds(20))
        reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 15, 25)))
        assertTrue(reducer.snapshot().historicalEvents.isEmpty())
        assertEquals(EventId(2), reducer.snapshot().events.single().id)
    }

    @Test
    fun `changing one event preserves unchanged public events in retained snapshots`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        repeat(1_000) { index ->
            reducer.accept(MetadataEvent.EventAdded(generation,
                event(index.toLong() + 1, 1, 10, 20, title = "original")))
        }
        val retained = reducer.snapshot()
        reducer.accept(MetadataEvent.EventUpdated(generation, event(1, title = "updated")))
        val current = reducer.snapshot()

        assertNotSame(retained.events.first(), current.events.first())
        assertEquals("original", retained.events.first().title)
        assertEquals("updated", current.events.first().title)
        for (index in 1 until retained.events.size) {
            assertSame(retained.events[index], current.events[index],
                "An unchanged programme must not be copied for every publication")
        }
    }

    @Test
    fun `identical updates reuse snapshot while still superseding an older query`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20, title = "current")))
        val retained = reducer.snapshot()
        val query = requireNotNull(reducer.beginQuery(ChannelId(1)))

        repeat(3) {
            reducer.accept(MetadataEvent.EventUpdated(generation, event(1, title = "current")))
            assertSame(retained, reducer.snapshot())
        }
        reducer.acceptSuccessfulQuery(query, instant(30), listOf(queryEvent(1, 1, 10, 20, title = "stale")))
        assertEquals("current", reducer.snapshot().events.single().title)
        reducer.accept(MetadataEvent.EventUpdated(generation, event(1, title = "changed")))
        assertEquals("changed", reducer.snapshot().events.single().title)
        assertEquals("current", retained.events.single().title)
    }

    @Test
    fun `equal collection updates reuse snapshot and isolate mutable input lists`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation,
            event(1, 1, 10, 20, categories = listOf("category"), keywords = listOf("keyword"))))
        val retained = reducer.snapshot()
        val categories = mutableListOf("category")
        val keywords = mutableListOf("keyword")

        reducer.accept(MetadataEvent.EventUpdated(generation,
            GatewayEpgEvent(EventId(1), ChannelId(1), instant(10), instant(20), categories = categories, keywords = keywords)))
        assertSame(retained, reducer.snapshot())
        categories.clear()
        keywords.clear()
        assertEquals(listOf("category"), reducer.snapshot().events.single().categories)
        assertEquals(listOf("keyword"), reducer.snapshot().events.single().keywords)

        reducer.accept(MetadataEvent.EventUpdated(generation,
            GatewayEpgEvent(EventId(1), ChannelId(1), instant(10), instant(20), categories = categories, keywords = keywords)))
        assertNotSame(retained, reducer.snapshot())
        assertEquals(emptyList<String>(), reducer.snapshot().events.single().categories)
        assertEquals(emptyList<String>(), reducer.snapshot().events.single().keywords)
        assertEquals(listOf("category"), retained.events.single().categories)
        assertEquals(listOf("keyword"), retained.events.single().keywords)
    }

    @Test
    fun `update invalidates superseded history even when live capacity rejects it`() {
        for (capacity in listOf(1, 2)) {
            val reducer = EpgReducer(maximumRetainedEvents = capacity)
            addChannel(reducer, 1)
            reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20, title = "ended")))
            reducer.accept(MetadataEvent.EventDeleted(generation, EventId(1)), instant(20))
            reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 30, 40)))
            val retained = reducer.snapshot()
            assertEquals(1, retained.historicalEvents.size)

            reducer.accept(MetadataEvent.EventUpdated(generation,
                event(3, channelId = 1, start = 10, stop = 20, title = "ended")))
            val current = reducer.snapshot()
            assertNotSame(retained, current)
            assertTrue(current.historicalEvents.isEmpty())
            assertEquals(capacity, current.events.size)
            assertEquals(1, retained.historicalEvents.size)
        }
    }

    @Test
    fun `identical historical update still restores the event to the live snapshot`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20, title = "ended")))
        reducer.accept(MetadataEvent.EventDeleted(generation, EventId(1)), instant(20))
        val retained = reducer.snapshot()

        reducer.accept(MetadataEvent.EventUpdated(generation, event(1, title = "ended")))
        assertTrue(reducer.snapshot().historicalEvents.isEmpty())
        assertEquals("ended", reducer.snapshot().events.single().title)
        assertTrue(retained.events.isEmpty())
    }

    @Test
    fun `identical live update still publishes expired history pruning`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20)))
        reducer.accept(MetadataEvent.EventDeleted(generation, EventId(1)), instant(20))
        reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 30, 40, title = "current")))
        val retained = reducer.snapshot()

        reducer.accept(MetadataEvent.EventUpdated(generation, event(2, start = 30, stop = 40, title = "current")), instant(21_620))
        assertTrue(reducer.snapshot().historicalEvents.isEmpty())
        assertEquals(1, retained.historicalEvents.size)
    }

    @Test
    fun `known channel updates reuse snapshot but new channel membership rebuilds coverage`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(10, 1, 10, 20)))
        val retained = reducer.snapshot()
        repeat(1_000) { index ->
            reducer.accept(MetadataEvent.ChannelUpdated(
                generation, GatewayChannelMetadata(
                    id = ChannelId(1), name = null, uuid = null, number = null, numberMinor = null,
                    icon = null, currentEventId = EventId(index.toLong() + 1), nextEventId = null,
                    services = null, tagIds = null,
                ),
            ))
            assertSame(retained, reducer.snapshot())
        }
        reducer.accept(MetadataEvent.ChannelUpdated(generation, GatewayChannelMetadata(
            id = ChannelId(2), name = null, uuid = null, number = null, numberMinor = null,
            icon = null, currentEventId = null, nextEventId = null, services = null, tagIds = null,
        )))
        assertNotSame(retained, reducer.snapshot())
        assertEquals(listOf(ChannelId(1)), retained.coverages.map { it.channelId })
        assertEquals(listOf(ChannelId(1), ChannelId(2)), reducer.snapshot().coverages.map { it.channelId })
    }

    @Test
    fun `complete add and update replace nullable values`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        reducer.accept(
            MetadataEvent.EventAdded(
                generation,
                event(
                    id = 10,
                    channelId = 1,
                    start = 10,
                    stop = 20,
                    title = "old",
                    categories = listOf("private-category"),
                    keywords = listOf("private-keyword"),
                    ageRating = 12,
                    episodeId = EpgEpisodeId(30),
                    seriesLinkId = EpgSeriesLinkId(31),
                    isRepeat = true,
                ),
            ),
        )
        assertEquals(true, reducer.snapshot().events.single().isRepeat)
        reducer.accept(
            MetadataEvent.EventUpdated(
                generation,
                event(id = 10, title = "new", categories = emptyList()),
            ),
        )

        var event = reducer.snapshot().events.single()
        assertEquals(null, event.isRepeat)
        assertEquals("new", event.title)
        assertEquals(emptyList<String>(), event.categories)
        assertEquals(null, event.keywords)
        assertEquals(null, event.rating)
        assertEquals(null, event.episode)

        reducer.accept(MetadataEvent.EventAdded(generation, event(10, 1, 30, 40)))

        event = reducer.snapshot().events.single()
        assertEquals(instant(30), event.start)
        assertEquals(null, event.title)
        assertEquals(null, event.categories)
        assertEquals(null, event.keywords)
        assertEquals(null, event.rating)
        assertEquals(null, event.episode)
    }

    @Test
    fun `complete update for an unknown event inserts`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventUpdated(generation, event(10, stop = 20)))
        val event = reducer.snapshot().events.single()
        assertEquals(null, event.title)
        assertEquals(ChannelId(1), event.channelId)
        assertEquals(instant(10), event.start)
        assertEquals(instant(20), event.stop)
    }

    @Test
    fun `invalid temporal candidates never replace valid state`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(10, 1, 10, 20, title = "valid")))
        val original = reducer.snapshot().events.single()

        reducer.accept(MetadataEvent.EventUpdated(generation, event(10, stop = 9, title = "invalid")))
        assertEquals(original, reducer.snapshot().events.single())

        reducer.accept(MetadataEvent.EventAdded(generation, event(10, 1, 30, 29, title = "invalid-add")))
        assertEquals(original, reducer.snapshot().events.single())
    }

    @Test
    fun `invalid first update leaves no insertion-order placeholder`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        reducer.accept(
            MetadataEvent.EventUpdated(
                generation,
                event(id = 2, channelId = 1, start = 20, stop = 10),
            ),
        )
        reducer.accept(MetadataEvent.EventAdded(generation, event(3, 1, 30, 40)))

        reducer.accept(
            MetadataEvent.EventUpdated(
                generation,
                event(id = 2, channelId = 1, start = 50, stop = 60),
            ),
        )

        assertEquals(listOf(3L, 2L), reducer.snapshot().events.map { it.id.value })
    }

    @Test
    fun `async ingestion retains at most the configured event cardinality`() {
        val reducer = EpgReducer(maximumRetainedEvents = 2)
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 20, 30)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(3, 1, 30, 40)))

        assertEquals(listOf(1L, 2L), reducer.snapshot().events.map { it.id.value })
        reducer.accept(MetadataEvent.EventUpdated(generation, event(1, title = "updated")))
        assertEquals("updated", reducer.snapshot().events.first().title)

        reducer.accept(MetadataEvent.EventDeleted(generation, EventId(1)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(3, 1, 30, 40)))
        assertEquals(listOf(2L, 3L), reducer.snapshot().events.map { it.id.value })
    }

    @Test
    fun `query exceeding retained cardinality is atomic and does not advance coverage`() {
        val reducer = EpgReducer(maximumRetainedEvents = 1)
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20)))

        val rejected = requireNotNull(reducer.beginQuery(ChannelId(1)))
        assertEquals(
            EpgQueryAcceptance.CAPACITY_REJECTED,
            reducer.acceptSuccessfulQuery(
                query = rejected,
                queriedTo = instant(100),
                queriedEvents = listOf(queryEvent(2, 1, 20, 30)),
            ),
        )
        var snapshot = reducer.snapshot()
        assertEquals(listOf(1L), snapshot.events.map { it.id.value })
        assertEquals(null, snapshot.coverages.single().queriedTo)

        reducer.accept(MetadataEvent.EventDeleted(generation, EventId(1)))
        val accepted = requireNotNull(reducer.beginQuery(ChannelId(1)))
        assertEquals(
            EpgQueryAcceptance.APPLIED,
            reducer.acceptSuccessfulQuery(
                query = accepted,
                queriedTo = instant(100),
                queriedEvents = listOf(queryEvent(2, 1, 20, 30)),
            ),
        )
        snapshot = reducer.snapshot()
        assertEquals(listOf(2L), snapshot.events.map { it.id.value })
        assertEquals(instant(100), snapshot.coverages.single().queriedTo)
    }

    @Test
    fun `bounded authority tracking invalidates an overtaken active query`() {
        val reducer = EpgReducer(maximumRetainedEvents = 1)
        addChannel(reducer, 1)
        val overtaken = requireNotNull(reducer.beginQuery(ChannelId(1)))

        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 20, 30)))
        assertEquals(
            EpgQueryAcceptance.STALE,
            reducer.acceptSuccessfulQuery(
                query = overtaken,
                queriedTo = instant(100),
                queriedEvents = emptyList(),
            ),
        )

        val current = requireNotNull(reducer.beginQuery(ChannelId(1)))
        assertEquals(
            EpgQueryAcceptance.APPLIED,
            reducer.acceptSuccessfulQuery(
                query = current,
                queriedTo = instant(100),
                queriedEvents = emptyList(),
            ),
        )
        val snapshot = reducer.snapshot()
        assertEquals(listOf(1L), snapshot.events.map { it.id.value })
        assertEquals(instant(100), snapshot.coverages.single().queriedTo)
    }

    @Test
    fun `capacity dropped async event invalidates a query that omits it`() {
        val reducer = EpgReducer(maximumRetainedEvents = 1)
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20)))
        val overtaken = requireNotNull(reducer.beginQuery(ChannelId(1)))

        reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 20, 30)))
        assertEquals(
            EpgQueryAcceptance.STALE,
            reducer.acceptSuccessfulQuery(
                query = overtaken,
                queriedTo = instant(100),
                queriedEvents = emptyList(),
            ),
        )
        val snapshot = reducer.snapshot()
        assertEquals(listOf(1L), snapshot.events.map { it.id.value })
        assertEquals(null, snapshot.coverages.single().queriedTo)
    }

    @Test
    fun `explicit request at capacity evicts the farthest far tails and pulls back their proof`() {
        val reducer = EpgReducer(maximumRetainedEvents = 6)
        (1L..3L).forEach { addChannel(reducer, it) }
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 0, 50)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(2, 2, 0, 50)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(5, 3, 150, 250)))
        assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
            requireNotNull(reducer.beginQuery(ChannelId(2))), instant(500),
            listOf(queryEvent(3, 2, 200, 300), queryEvent(4, 2, 300, 400), queryEvent(8, 2, 400, 500)),
        ))
        val untouched = reducer.snapshot().coverages.first { it.channelId == ChannelId(3) }

        assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
            requireNotNull(reducer.beginQuery(ChannelId(1))), instant(1000),
            listOf(queryEvent(6, 1, 500, 600), queryEvent(7, 1, 600, 700)),
            capacity = window(requests = mapOf(1L to 1000)),
        ))

        val snapshot = reducer.snapshot()
        // Two must go and one more makes room ahead; channel 2's end lies farthest beyond the
        // protected window each time.
        assertEquals(listOf(1L, 2L, 5L, 6L, 7L), snapshot.events.map { it.id.value }.sorted())
        assertEquals(instant(1000), snapshot.coverages.first { it.channelId == ChannelId(1) }.queriedTo)
        val trimmed = snapshot.coverages.first { it.channelId == ChannelId(2) }
        // Query coverage is inclusive: the proof ends just before the earliest evicted start.
        assertEquals(instant(199), trimmed.queriedTo)
        assertEquals(instant(199), trimmed.knownTo)
        assertEquals(instant(199), reducer.proofCeiling(ChannelId(2)))
        assertEquals(untouched, snapshot.coverages.first { it.channelId == ChannelId(3) })
        assertEquals(null, reducer.proofCeiling(ChannelId(3)))
    }

    @Test
    fun `cut past an overlapping programme caps coverage below the evicted start`() {
        val reducer = EpgReducer(maximumRetainedEvents = 2)
        addChannel(reducer, 1)
        addChannel(reducer, 2)
        // The protected programme runs past the tail's start; the cut still frees room.
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 0, 260)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 250, 270)))

        assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
            requireNotNull(reducer.beginQuery(ChannelId(2))), instant(100), listOf(queryEvent(3, 2, 0, 10)),
            capacity = window(protectedThrough = 200),
        ))

        val snapshot = reducer.snapshot()
        assertEquals(listOf(1L, 3L), snapshot.events.map { it.id.value })
        val capped = snapshot.coverages.first { it.channelId == ChannelId(1) }
        assertEquals(instant(0), capped.coveredFrom)
        assertEquals(instant(249), capped.coveredTo)
        assertEquals(instant(249), capped.knownTo)
    }

    @Test
    fun `protected programmes alone exceeding capacity reject a query atomically`() {
        val reducer = EpgReducer(maximumRetainedEvents = 3)
        addChannel(reducer, 1)
        addChannel(reducer, 2)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 0, 50)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(2, 2, 0, 50)))
        assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
            requireNotNull(reducer.beginQuery(ChannelId(2))), instant(300), listOf(queryEvent(3, 2, 200, 300)),
        ))
        val before = reducer.snapshot()

        assertEquals(EpgQueryAcceptance.CAPACITY_REJECTED, reducer.acceptSuccessfulQuery(
            requireNotNull(reducer.beginQuery(ChannelId(1))), instant(1000),
            listOf(queryEvent(6, 1, 500, 600), queryEvent(7, 1, 600, 700)),
            capacity = window(requests = mapOf(1L to 1000)),
        ))

        assertSame(before, reducer.snapshot())
        assertEquals(null, reducer.proofCeiling(ChannelId(2)))
    }

    @Test
    fun `recent request window protects its channel tail from the next request`() {
        for (protectChannel2 in listOf(false, true)) {
            val reducer = EpgReducer(maximumRetainedEvents = 3)
            (1L..3L).forEach { addChannel(reducer, it) }
            reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 0, 50)))
            reducer.accept(MetadataEvent.EventAdded(generation, event(3, 2, 300, 400)))
            reducer.accept(MetadataEvent.EventAdded(generation, event(4, 3, 150, 250)))
            val requests = if (protectChannel2) mapOf(1L to 1000L, 2L to 400L) else mapOf(1L to 1000L)

            assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
                requireNotNull(reducer.beginQuery(ChannelId(1))), instant(1000),
                listOf(queryEvent(6, 1, 500, 600)),
                capacity = window(requests = requests),
            ))

            val expected = if (protectChannel2) listOf(1L, 3L, 6L) else listOf(1L, 6L)
            assertEquals(expected, reducer.snapshot().events.map { it.id.value }.sorted())
        }
    }

    @Test
    fun `async addition at capacity evicts a far tail instead of being refused`() {
        val reducer = EpgReducer(maximumRetainedEvents = 2)
        (1L..3L).forEach { addChannel(reducer, it) }
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 0, 50)))
        assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
            requireNotNull(reducer.beginQuery(ChannelId(2))), instant(300), listOf(queryEvent(2, 2, 200, 300)),
        ))

        assertTrue(reducer.accept(MetadataEvent.EventAdded(generation, event(3, 1, 50, 60)), capacity = window()))

        assertFalse(reducer.lastEventRefusedForCapacity)
        var snapshot = reducer.snapshot()
        assertEquals(listOf(1L, 3L), snapshot.events.map { it.id.value })
        assertEquals(instant(199), snapshot.coverages.first { it.channelId == ChannelId(2) }.queriedTo)

        // The newcomer is the farthest far end itself: admitted, evicted at once, nothing else lost.
        assertTrue(reducer.accept(MetadataEvent.EventAdded(generation, event(4, 3, 900, 1000)), capacity = window()))
        assertFalse(reducer.lastEventRefusedForCapacity)
        snapshot = reducer.snapshot()
        assertEquals(listOf(1L, 3L), snapshot.events.map { it.id.value })
        assertEquals(instant(899), reducer.proofCeiling(ChannelId(3)))
    }

    @Test
    fun `programme admitted past a cut never lifts the proof until a query reaches the evicted range`() {
        val reducer = EpgReducer(maximumRetainedEvents = 4)
        addChannel(reducer, 1)
        addChannel(reducer, 2)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 0, 50)))
        assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
            requireNotNull(reducer.beginQuery(ChannelId(2))), instant(500),
            listOf(queryEvent(2, 2, 0, 50), queryEvent(3, 2, 300, 310), queryEvent(6, 2, 350, 360)),
        ))
        reducer.accept(MetadataEvent.EventAdded(generation, event(4, 1, 50, 60)), capacity = window())
        reducer.accept(MetadataEvent.EventDeleted(generation, EventId(4)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(5, 2, 400, 410)), capacity = window())

        // Shown, but past the cut: the proof still ends just before the earliest evicted programme.
        assertEquals(listOf(1L, 2L, 5L), reducer.snapshot().events.map { it.id.value }.sorted())
        assertEquals(instant(299), reducer.snapshot().coverages.first { it.channelId == ChannelId(2) }.knownTo)
        assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
            requireNotNull(reducer.beginQuery(ChannelId(2))), instant(299), listOf(queryEvent(2, 2, 0, 50)),
        ))
        assertEquals(instant(299), reducer.snapshot().coverages.first { it.channelId == ChannelId(2) }.knownTo)

        // A query short of the latest evicted start proves only through its own end.
        assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
            requireNotNull(reducer.beginQuery(ChannelId(2))), instant(320), listOf(queryEvent(2, 2, 0, 50)),
        ))
        assertEquals(instant(320), reducer.snapshot().coverages.first { it.channelId == ChannelId(2) }.knownTo)

        // Reaching it proves the whole evicted range again; the server no longer lists either.
        assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
            requireNotNull(reducer.beginQuery(ChannelId(2))), instant(350), listOf(queryEvent(2, 2, 0, 50)),
        ))
        assertEquals(null, reducer.proofCeiling(ChannelId(2)))
        assertEquals(instant(410), reducer.snapshot().coverages.first { it.channelId == ChannelId(2) }.knownTo)
    }

    @Test
    fun `query whose own far reply is trimmed proves only up to the cut`() {
        val reducer = EpgReducer(maximumRetainedEvents = 3)
        addChannel(reducer, 1)
        addChannel(reducer, 2)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 2, 0, 50)))

        assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
            requireNotNull(reducer.beginQuery(ChannelId(1))), instant(400),
            listOf(queryEvent(2, 1, 50, 150), queryEvent(3, 1, 150, 250), queryEvent(4, 1, 250, 350)),
            capacity = window(),
        ))

        val snapshot = reducer.snapshot()
        assertEquals(listOf(1L, 2L), snapshot.events.map { it.id.value }.sorted())
        val trimmed = snapshot.coverages.first { it.channelId == ChannelId(1) }
        assertEquals(instant(149), trimmed.queriedTo)
        assertEquals(instant(149), trimmed.coveredTo)
        assertEquals(instant(149), reducer.proofCeiling(ChannelId(1)))
    }

    @Test
    fun `async flood at capacity plans room far less than once per admission`() {
        val limit = 1_000
        val reducer = EpgReducer(maximumRetainedEvents = limit)
        addChannel(reducer, 1)
        addChannel(reducer, 2)
        (1L..limit).forEach { id ->
            reducer.accept(MetadataEvent.EventAdded(generation, event(id, 2, 10_000 + id, 10_001 + id)))
        }
        var plans = 0
        val capacity = { plans += 1; window(protectedThrough = 5_000).invoke() }

        (1L..limit).forEach { offset ->
            val id = limit + offset
            assertTrue(reducer.accept(MetadataEvent.EventAdded(generation, event(id, 1, 100 + offset, 101 + offset)), capacity = capacity))
            assertFalse(reducer.lastEventRefusedForCapacity)
        }

        val snapshot = reducer.snapshot()
        assertTrue(snapshot.events.size <= limit)
        assertEquals(limit, snapshot.events.count { it.channelId == ChannelId(1) })
        assertTrue(plans <= limit / 10, "planned $plans times")
    }

    @Test
    fun `protected flood checks retained eligibility once while sampling every capacity window`() {
        val limit = 1_000
        val reducer = EpgReducer(maximumRetainedEvents = limit)
        addChannel(reducer, 1)
        repeat(limit) { index ->
            reducer.accept(MetadataEvent.EventAdded(generation, event(index.toLong() + 1, 1, 10, 10_000)))
        }
        val before = reducer.snapshot()
        var lookups = 0
        var windows = 0
        val capacity = {
            // Fresh equal maps, like coverage requests supply; count eligibility reads without
            // exposing reducer instrumentation or depending on wall-clock timings.
            val bounds = object : Map<ChannelId, Instant> by mapOf(ChannelId(1) to instant(100)) {
                override fun get(key: ChannelId): Instant? {
                    lookups += 1
                    return instant(100).takeIf { key == ChannelId(1) }
                }
            }
            EpgCapacityWindow(instant(windows++.toLong()), instant(100), bounds)
        }
        assertFalse(reducer.accept(MetadataEvent.EventAdded(generation, event(2_000, 1, 10, 20)), capacity = capacity))
        assertEquals(limit + 1, lookups)
        val query = requireNotNull(reducer.beginQuery(ChannelId(1)))
        repeat(512) { index ->
            assertFalse(reducer.accept(MetadataEvent.EventAdded(generation,
                event(2_001L + index, 1, 10, 10_000)), capacity = capacity))
            assertTrue(reducer.lastEventRefusedForCapacity)
        }
        assertEquals(513, windows)
        assertEquals(limit + 1 + 512 * 2, lookups, "one bound comparison and one newcomer lookup per refusal")
        assertSame(before, reducer.snapshot())
        assertEquals(EpgQueryAcceptance.STALE, reducer.acceptSuccessfulQuery(query, instant(20_000), emptyList()))
    }

    @Test
    fun `cached protection still admits and evicts ended and far tail newcomers`() {
        val reducer = EpgReducer(maximumRetainedEvents = 1)
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 100)))
        assertFalse(reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 20, 30)), capacity = window()))

        assertTrue(reducer.accept(MetadataEvent.EventAdded(generation, event(3, 1, 200, 300)), capacity = window()))
        assertFalse(reducer.lastEventRefusedForCapacity)
        assertEquals(instant(199), reducer.proofCeiling(ChannelId(1)))
        assertTrue(reducer.accept(MetadataEvent.EventAdded(generation, event(4, 1, -10, 0)), capacity = window()))
        assertFalse(reducer.lastEventRefusedForCapacity)
        assertEquals(listOf(EventId(1)), reducer.snapshot().events.map { it.id })
        assertFalse(reducer.accept(MetadataEvent.EventAdded(generation, event(5, 1, 20, 30)), capacity = window()))
        assertTrue(reducer.lastEventRefusedForCapacity)
    }

    @Test
    fun `cached protection expires at the inclusive earliest stop and tolerates clock reversal`() {
        val reducer = EpgReducer(maximumRetainedEvents = 1)
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20)))
        var now = instant(10)
        val capacity = { EpgCapacityWindow(now, instant(100)) }
        for (second in listOf(10L, 0L, 19L)) {
            now = instant(second)
            assertFalse(reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 20, 30)), capacity = capacity))
        }
        now = instant(20)
        assertTrue(reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 20, 30)), capacity = capacity))
        assertEquals(listOf(EventId(2)), reducer.snapshot().events.map { it.id })
        now = instant(0)
        assertFalse(reducer.accept(MetadataEvent.EventAdded(generation, event(3, 1, 10, 20)), capacity = capacity))
    }

    @Test
    fun `retreating horizon and changed request bounds invalidate cached protection`() {
        for (change in listOf("horizon", "request", "removed request")) {
            val reducer = EpgReducer(maximumRetainedEvents = 1)
            addChannel(reducer, 1)
            reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 150, 200)))
            var horizon = if (change == "horizon") 150L else 100L
            val requests = mutableMapOf<ChannelId, Instant>()
            if (change != "horizon") requests[ChannelId(1)] = instant(150)
            val capacity = { EpgCapacityWindow(instant(0), instant(horizon), requests) }
            assertFalse(reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 10, 20)), capacity = capacity))
            when (change) {
                "horizon" -> horizon = 149
                "request" -> requests[ChannelId(1)] = instant(149)
                else -> requests.clear()
            }
            assertTrue(reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 10, 20)), capacity = capacity), change)
            assertEquals(listOf(EventId(2)), reducer.snapshot().events.map { it.id }, change)
            assertEquals(instant(149), reducer.proofCeiling(ChannelId(1)), change)
        }
    }

    @Test
    fun `event and query replacements invalidate cached protection at unchanged cardinality`() {
        for (queryUpdate in listOf(false, true)) {
            for (replacement in listOf(event(1, 1, 200, 300), event(1, 1, -10, 0), event(1, 2, 50, 100))) {
                val reducer = EpgReducer(maximumRetainedEvents = 1)
                addChannel(reducer, 1)
                addChannel(reducer, 2)
                reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 50, 100)))
                val capacity = window(protectedThrough = 0, requests = mapOf(1L to 100))
                assertFalse(reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 10, 20)), capacity = capacity))
                if (queryUpdate) {
                    val channel = requireNotNull(replacement.channelId)
                    assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
                        requireNotNull(reducer.beginQuery(channel)), instant(300), listOf(
                            GatewayEpgQueryEvent(replacement.id, channel, replacement.start, replacement.stop),
                        ),
                    ))
                } else {
                    reducer.accept(MetadataEvent.EventUpdated(generation, replacement))
                }
                assertTrue(reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 10, 20)), capacity = capacity))
                assertFalse(reducer.lastEventRefusedForCapacity)
                assertEquals(listOf(EventId(2)), reducer.snapshot().events.map { it.id })
            }
        }
    }

    @Test
    fun `removal and generation reset cannot reuse protection for a refilled pool`() {
        for (removal in listOf("delete", "retention", "released retention", "expired update", "expired query", "channel", "reconcile", "clear")) {
            val reducer = EpgReducer(maximumRetainedEvents = 1)
            addChannel(reducer, 1)
            reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20)))
            val capacity = window()
            assertFalse(reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 20, 30)), capacity = capacity))
            when (removal) {
                "delete" -> reducer.accept(MetadataEvent.EventDeleted(generation, EventId(1)))
                "retention" -> reducer.retainOverlapping(instant(30), instant(400))
                "released retention" -> {
                    reducer.releaseCarryoverTracking()
                    reducer.retainOverlapping(instant(30), instant(400))
                }
                "expired update" -> reducer.accept(MetadataEvent.EventUpdated(generation, event(1)), retainFrom = 30)
                "expired query" -> reducer.acceptSuccessfulQuery(
                    requireNotNull(reducer.beginQuery(ChannelId(1))), instant(30), listOf(queryEvent(1, 1, 10, 20)), retainFrom = 30,
                )
                "channel" -> reducer.accept(MetadataEvent.ChannelDeleted(generation, ChannelId(1)))
                "reconcile" -> reducer.reconcileChannels(emptyList())
                else -> reducer.clear()
            }
            addChannel(reducer, 1)
            reducer.accept(MetadataEvent.EventAdded(generation, event(3, 1, 200, 300)))
            assertTrue(reducer.accept(MetadataEvent.EventAdded(generation, event(4, 1, 10, 20)), capacity = capacity), removal)
            assertEquals(listOf(EventId(4)), reducer.snapshot().events.map { it.id }, removal)
        }
    }

    @Test
    fun `cached refusal still supersedes history`() {
        val reducer = EpgReducer(maximumRetainedEvents = 2)
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20)))
        reducer.accept(MetadataEvent.EventDeleted(generation, EventId(1)), instant(20))
        reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 30, 40)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(4, 1, 40, 50)))
        assertFalse(reducer.accept(MetadataEvent.EventAdded(generation, event(5, 1, 80, 90)), capacity = window()))
        assertEquals(listOf(EventId(1)), reducer.snapshot().historicalEvents.map { it.id })
        assertTrue(reducer.accept(MetadataEvent.EventUpdated(generation, event(6, 1, 10, 20)), capacity = window()))
        assertTrue(reducer.lastEventRefusedForCapacity)
        assertTrue(reducer.snapshot().historicalEvents.isEmpty())
        assertEquals(listOf(EventId(2), EventId(4)), reducer.snapshot().events.map { it.id })
    }

    @Test
    fun `query plans its staged replacements independently of cached async protection`() {
        val reducer = EpgReducer(maximumRetainedEvents = 1)
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20)))
        assertFalse(reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 20, 30)), capacity = window()))
        val before = reducer.snapshot()
        assertEquals(EpgQueryAcceptance.CAPACITY_REJECTED, reducer.acceptSuccessfulQuery(
            requireNotNull(reducer.beginQuery(ChannelId(1))), instant(400),
            listOf(queryEvent(2, 1, 30, 40), queryEvent(3, 1, 200, 300)), capacity = window(),
        ))
        assertSame(before, reducer.snapshot())
        assertEquals(null, reducer.proofCeiling(ChannelId(1)))
        assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
            requireNotNull(reducer.beginQuery(ChannelId(1))), instant(400),
            listOf(queryEvent(1, 1, 200, 300), queryEvent(2, 1, 30, 40)), capacity = window(),
        ))
        assertEquals(listOf(EventId(2)), reducer.snapshot().events.map { it.id })
        assertEquals(instant(199), reducer.proofCeiling(ChannelId(1)))
    }

    @Test
    fun `ended programmes yield before any far tail`() {
        val reducer = EpgReducer(maximumRetainedEvents = 3)
        addChannel(reducer, 1)
        addChannel(reducer, 2)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, -100, -50)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(4, 1, -50, -10)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(2, 2, 200, 300)))

        assertTrue(reducer.accept(MetadataEvent.EventAdded(generation, event(3, 1, 0, 50)), capacity = window()))

        assertEquals(listOf(2L, 3L), reducer.snapshot().events.map { it.id.value })
        assertEquals(null, reducer.proofCeiling(ChannelId(2)))
    }

    @Test
    fun `eviction fences an older in flight query for the trimmed channel`() {
        val reducer = EpgReducer(maximumRetainedEvents = 2)
        addChannel(reducer, 1)
        addChannel(reducer, 2)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 0, 50)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(2, 2, 200, 300)))
        val overtaken = requireNotNull(reducer.beginQuery(ChannelId(2)))
        val unaffected = requireNotNull(reducer.beginQuery(ChannelId(1)))

        assertTrue(reducer.accept(MetadataEvent.EventAdded(generation, event(3, 1, 50, 60)), capacity = window()))
        // An older reply may predate updates of what was evicted; it must not re-advance the proof.
        assertEquals(EpgQueryAcceptance.STALE, reducer.acceptSuccessfulQuery(
            overtaken, instant(400), listOf(queryEvent(2, 2, 200, 300)), capacity = window(),
        ))
        assertEquals(listOf(1L, 3L), reducer.snapshot().events.map { it.id.value })
        assertEquals(null, reducer.snapshot().coverages.first { it.channelId == ChannelId(2) }.knownTo)
        assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
            unaffected, instant(60), emptyList(), capacity = window(),
        ))

        assertEquals(EpgQueryAcceptance.APPLIED, reducer.acceptSuccessfulQuery(
            requireNotNull(reducer.beginQuery(ChannelId(2))), instant(400), listOf(queryEvent(2, 2, 200, 300)),
            capacity = window(protectedThrough = 40, requests = mapOf(2L to 400)),
        ))
        val snapshot = reducer.snapshot()
        assertEquals(listOf(1L, 2L), snapshot.events.map { it.id.value })
        assertEquals(instant(400), snapshot.coverages.first { it.channelId == ChannelId(2) }.queriedTo)
        assertEquals(instant(49), snapshot.coverages.first { it.channelId == ChannelId(1) }.queriedTo)
    }

    @Test
    fun `carryover yields first and never resurrects evicted live programmes`() {
        val reducer = EpgReducer(maximumRetainedEvents = 4)
        addChannel(reducer, 1)
        addChannel(reducer, 2)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 0, 50)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(2, 2, 0, 50)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(3, 2, 200, 300)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(4, 2, 300, 400)))
        val evicted = reducer.snapshot().events.first { it.id == EventId(4) }
        reducer.accept(MetadataEvent.EventAdded(generation, event(5, 1, 50, 60)), capacity = window())
        reducer.accept(MetadataEvent.EventAdded(generation, event(6, 1, 60, 70)), capacity = window())
        assertEquals(listOf(1L, 2L, 5L, 6L), reducer.snapshot().events.map { it.id.value }.sorted())
        reducer.accept(MetadataEvent.EventDeleted(generation, EventId(6)))

        reducer.installCarryover(listOf(evicted, publicEvent(event(9, 2, 500, 600))), mapOf(ChannelId(2) to instant(100)))
        assertEquals(listOf(1L, 2L, 5L, 9L), reducer.snapshot().events.map { it.id.value }.sorted())

        // Carryover only borrows free room: it goes before any live programme is evicted.
        reducer.accept(MetadataEvent.EventAdded(generation, event(7, 1, 70, 80)), capacity = window())
        assertEquals(listOf(1L, 2L, 5L, 7L), reducer.snapshot().events.map { it.id.value }.sorted())
        assertEquals(instant(199), reducer.proofCeiling(ChannelId(2)))
    }

    @Test
    fun `coverage requests keep the recent eight calls and every pending one per owner`() {
        val owner = Any()
        val requests = EpgCoverageRequests()
        requests.reset(owner)
        val batch = (1L..10L).map(::ChannelId)
        val pending = requireNotNull(requests.remember(owner, batch, instant(500)))
        requests.remember(owner, listOf(ChannelId(1)), instant(400))
        assertEquals(batch.associateWith { instant(500) }, requests.bounds())
        requests.release(owner, pending)

        // A settled batch is one call: with seven later calls it is still among the recent eight.
        (11L..16L).forEach { requests.remember(owner, listOf(ChannelId(it)), instant(it * 100)) }
        assertEquals(batch.toSet() + (11L..16L).map(::ChannelId), requests.bounds().keys)
        requests.remember(owner, listOf(ChannelId(17)), instant(1700))
        assertEquals(setOf(ChannelId(1)) + (11L..17L).map(::ChannelId), requests.bounds().keys)
        assertEquals(instant(400), requests.bounds()[ChannelId(1)])

        // A pending call stays protected however many calls follow.
        val waiting = requireNotNull(requests.remember(owner, listOf(ChannelId(20)), instant(2000)))
        (21L..30L).forEach { requests.remember(owner, listOf(ChannelId(it)), instant(it * 100)) }
        assertEquals(instant(2000), requests.bounds()[ChannelId(20)])
        requests.release(owner, waiting)
        assertEquals(null, requests.bounds()[ChannelId(20)])
        assertEquals(null, requests.remember(Any(), listOf(ChannelId(31)), instant(3100)))

        requests.reset(Any())
        assertEquals(emptyMap<ChannelId, Instant>(), requests.bounds())
        assertEquals(null, requests.remember(owner, listOf(ChannelId(1)), instant(500)))
        assertEquals(emptyMap<ChannelId, Instant>(), requests.bounds())
    }

    @Test
    fun `channel migration and deletion update events and actual coverage`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        addChannel(reducer, 2)
        reducer.accept(MetadataEvent.EventAdded(generation, event(10, 1, 10, 20)))

        var snapshot = reducer.snapshot()
        assertFalse(snapshot.coverages.first { it.channelId == ChannelId(1) }.isEmpty)
        assertTrue(snapshot.coverages.first { it.channelId == ChannelId(2) }.isEmpty)

        reducer.accept(MetadataEvent.EventUpdated(generation, event(10, channelId = 2)))
        snapshot = reducer.snapshot()
        assertEquals(ChannelId(2), snapshot.events.single().channelId)
        assertTrue(snapshot.coverages.first { it.channelId == ChannelId(1) }.isEmpty)
        assertFalse(snapshot.coverages.first { it.channelId == ChannelId(2) }.isEmpty)

        reducer.accept(MetadataEvent.ChannelDeleted(generation, ChannelId(2)))
        snapshot = reducer.snapshot()
        assertEquals(emptyList<Any>(), snapshot.events)
        assertEquals(listOf(ChannelId(1)), snapshot.coverages.map { it.channelId })
    }

    @Test
    fun `successful query replaces full entity including optional metadata`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        addChannel(reducer, 2)
        reducer.accept(
            MetadataEvent.EventAdded(
                generation,
                event(
                    id = 10,
                    channelId = 1,
                    start = 10,
                    stop = 20,
                    title = "old",
                    categories = listOf("old"),
                    episodeId = EpgEpisodeId(30),
                    seriesLinkId = EpgSeriesLinkId(31),
                ),
            ),
        )

        val query = requireNotNull(reducer.beginQuery(ChannelId(2)))
        reducer.acceptSuccessfulQuery(
            query = query,
            queriedTo = instant(100),
            queriedEvents = listOf(
                GatewayEpgQueryEvent(
                    id = EventId(10),
                    channelId = ChannelId(2),
                    start = instant(30),
                    stop = instant(40),
                    title = null,
                    categories = null,
                ),
                GatewayEpgQueryEvent(
                    id = EventId(11),
                    channelId = ChannelId(1),
                    start = instant(30),
                    stop = instant(40),
                ),
                GatewayEpgQueryEvent(
                    id = EventId(12),
                    channelId = ChannelId(2),
                    start = instant(50),
                    stop = instant(49),
                ),
            ),
        )

        val snapshot = reducer.snapshot()
        val event = snapshot.events.single()
        assertEquals(EventId(10), event.id)
        assertEquals(ChannelId(2), event.channelId)
        assertEquals(instant(30), event.start)
        assertEquals(null, event.title)
        assertEquals(null, event.categories)
        assertEquals(null, event.episode)
        assertTrue(snapshot.coverages.first { it.channelId == ChannelId(1) }.isEmpty)
        assertEquals(
            instant(100),
            snapshot.coverages.first { it.channelId == ChannelId(2) }.queriedTo,
        )
    }

    @Test
    fun `overlapping query fences retain authority until every older reply completes`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 10, 20, title = "old")))

        val older = requireNotNull(reducer.beginQuery(ChannelId(1)))
        reducer.accept(MetadataEvent.EventUpdated(generation, event(1, title = "async")))
        val newer = requireNotNull(reducer.beginQuery(ChannelId(1)))

        assertEquals(
            EpgQueryAcceptance.APPLIED,
            reducer.acceptSuccessfulQuery(
                query = newer,
                queriedTo = instant(200),
                queriedEvents = listOf(queryEvent(1, 1, 10, 20, title = "async")),
            ),
        )
        assertEquals(
            EpgQueryAcceptance.APPLIED,
            reducer.acceptSuccessfulQuery(
                query = older,
                queriedTo = instant(100),
                queriedEvents = listOf(queryEvent(1, 1, 10, 20, title = "stale")),
            ),
        )
        var snapshot = reducer.snapshot()
        assertEquals("async", snapshot.events.single().title)
        assertEquals(instant(200), snapshot.coverages.single().queriedTo)

        val afterPrune = requireNotNull(reducer.beginQuery(ChannelId(1)))
        assertEquals(
            EpgQueryAcceptance.APPLIED,
            reducer.acceptSuccessfulQuery(
                query = afterPrune,
                queriedTo = instant(300),
                queriedEvents = listOf(queryEvent(1, 1, 10, 20, title = "after")),
            ),
        )
        assertEquals(
            EpgQueryAcceptance.STALE,
            reducer.acceptSuccessfulQuery(
                query = afterPrune,
                queriedTo = instant(400),
                queriedEvents = emptyList(),
            ),
        )
        snapshot = reducer.snapshot()
        assertEquals("after", snapshot.events.single().title)
        assertEquals(instant(300), snapshot.coverages.single().queriedTo)
    }

    @Test
    fun `reconciliation removes orphaned events`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(11, 2, 10, 20)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(12, null, 20, 30)))

        reducer.reconcileChannels(listOf(ChannelId(1)))

        val snapshot = reducer.snapshot()
        assertEquals(listOf(12L), snapshot.events.map { it.id.value })
        assertEquals(listOf(ChannelId(1)), snapshot.coverages.map { it.channelId })
        assertTrue(snapshot.coverages.single().isEmpty)
    }

    @Test
    fun `overlap retention is inclusive while queried horizon stays monotonic`() {
        val reducer = EpgReducer()
        addChannel(reducer, 1)
        reducer.accept(MetadataEvent.EventAdded(generation, event(1, 1, 0, 10)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(2, 1, 20, 30)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(3, 1, -5, 35)))
        reducer.accept(MetadataEvent.EventAdded(generation, event(4, 1, 31, 40)))
        reducer.recordSuccessfulQuery(ChannelId(1), instant(50))
        reducer.recordSuccessfulQuery(ChannelId(1), instant(45))

        reducer.retainOverlapping(instant(10), instant(20))

        var snapshot = reducer.snapshot()
        assertEquals(listOf(1L, 2L, 3L), snapshot.events.map { it.id.value })
        var coverage = snapshot.coverages.single()
        assertEquals(instant(-5), coverage.coveredFrom)
        assertEquals(instant(35), coverage.coveredTo)
        assertEquals(instant(50), coverage.queriedTo)
        assertEquals(instant(50), coverage.knownTo)

        reducer.accept(MetadataEvent.EventDeleted(generation, EventId(3)))
        snapshot = reducer.snapshot()
        coverage = snapshot.coverages.single()
        assertEquals(instant(0), coverage.coveredFrom)
        assertEquals(instant(30), coverage.coveredTo)
        assertEquals(instant(50), coverage.knownTo)

        reducer.accept(MetadataEvent.EventDeleted(generation, EventId(1)))
        reducer.accept(MetadataEvent.EventDeleted(generation, EventId(2)))
        coverage = reducer.snapshot().coverages.single()
        assertTrue(coverage.isEmpty)
        assertEquals(instant(50), coverage.knownTo)
    }

    @Test
    fun `gateway collection inputs and historical snapshots remain isolated`() {
        val reducer = EpgReducer()
        val categories = mutableListOf("one")
        addChannel(reducer, 1)
        reducer.accept(
            MetadataEvent.EventAdded(
                generation,
                event(1, 1, 0, 10, categories = categories),
            ),
        )
        val historical = reducer.snapshot()
        categories.clear()
        reducer.accept(MetadataEvent.EventUpdated(generation, event(1, start = 0, stop = 10, categories = listOf("two"))))

        assertEquals(listOf("one"), historical.events.single().categories)
        assertEquals(listOf("two"), reducer.snapshot().events.single().categories)
        assertFalse(
            listOf(historical, historical.events.single()).joinToString().contains("one"),
            "EPG rendering exposed event values",
        )
        assertThrows(UnsupportedOperationException::class.java) {
            (historical.events as MutableList<EpgEvent>).clear()
        }
    }

    private fun addChannel(reducer: EpgReducer, id: Long) {
        reducer.accept(
            MetadataEvent.ChannelAdded(
                generation,
                GatewayChannelMetadata(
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
                ),
            ),
        )
    }

    private fun event(
        id: Long,
        channelId: Long? = 1,
        start: Long = 10,
        stop: Long = 20,
        title: String? = null,
        categories: List<String>? = null,
        keywords: List<String>? = null,
        ageRating: Long? = null,
        episodeId: EpgEpisodeId? = null,
        seriesLinkId: EpgSeriesLinkId? = null,
        image: String? = null,
        isRepeat: Boolean? = null,
        imagePoster: String? = null,
        imageBackdrop: String? = null,
        imageStill: String? = null,
    ): GatewayEpgEvent = GatewayEpgEvent(
        id = EventId(id),
        channelId = channelId?.let(::ChannelId),
        start = instant(start),
        stop = instant(stop),
        title = title,
        categories = categories,
        keywords = keywords,
        ageRating = ageRating,
        episodeId = episodeId,
        seriesLinkId = seriesLinkId,
        isRepeat = isRepeat,
        image = image,
        imagePoster = imagePoster,
        imageBackdrop = imageBackdrop,
        imageStill = imageStill,
    )

    private fun queryEvent(
        id: Long,
        channelId: Long,
        start: Long,
        stop: Long,
        title: String? = null,
    ): GatewayEpgQueryEvent = GatewayEpgQueryEvent(
        id = EventId(id),
        channelId = ChannelId(channelId),
        start = instant(start),
        stop = instant(stop),
        title = title,
    )

    private fun window(
        protectedThrough: Long = 100,
        requests: Map<Long, Long> = emptyMap(),
    ): () -> EpgCapacityWindow = {
        EpgCapacityWindow(
            endedBefore = instant(0),
            protectedThrough = instant(protectedThrough),
            requestBounds = requests.entries.associate { (channelId, through) -> ChannelId(channelId) to instant(through) },
        )
    }

    private fun publicEvent(event: GatewayEpgEvent): EpgEvent =
        requireNotNull(ReducedEpgEvent.fromEvent(event)?.toPublicOrNull())

    private fun instant(seconds: Long): Instant = Instant.fromEpochSeconds(seconds)
}
