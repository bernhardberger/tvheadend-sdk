@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package at.bernhardberger.tvheadend.sdk.core.cache

import at.bernhardberger.tvheadend.sdk.core.ArtworkId
import at.bernhardberger.tvheadend.sdk.core.ChannelIcon
import at.bernhardberger.tvheadend.sdk.core.Channel
import at.bernhardberger.tvheadend.sdk.core.ChannelCatalog
import at.bernhardberger.tvheadend.sdk.core.ChannelId
import at.bernhardberger.tvheadend.sdk.core.ChannelService
import at.bernhardberger.tvheadend.sdk.core.ChannelTag
import at.bernhardberger.tvheadend.sdk.core.ChannelTagId
import at.bernhardberger.tvheadend.sdk.core.DvrEntryId
import at.bernhardberger.tvheadend.sdk.core.EpgCoverage
import at.bernhardberger.tvheadend.sdk.core.EpgEpisode
import at.bernhardberger.tvheadend.sdk.core.EpgEpisodeId
import at.bernhardberger.tvheadend.sdk.core.EpgEvent
import at.bernhardberger.tvheadend.sdk.core.EpgRating
import at.bernhardberger.tvheadend.sdk.core.EpgSeriesLinkId
import at.bernhardberger.tvheadend.sdk.core.EpgSnapshot
import at.bernhardberger.tvheadend.sdk.core.EventId
import at.bernhardberger.tvheadend.sdk.core.ProgrammeImage
import at.bernhardberger.tvheadend.sdk.core.RemoteArtworkUrl
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

internal class CacheDtosTest {
    @Test
    fun `channel catalog round trips through the DTO with every nullable field set and null`() {
        val serviceWithConditionalAccess = ChannelService(
            name = "Service One",
            type = "SDTV",
            content = 1L,
            conditionalAccessId = 7L,
            conditionalAccessName = "OSCam",
            providerName = "Provider",
        )
        val serviceWithoutConditionalAccess = ChannelService(
            name = "Service Two",
            type = "HDTV",
            content = 2L,
            conditionalAccessId = null,
            conditionalAccessName = null,
            providerName = null,
        )
        val populatedChannel = Channel.create(
            id = ChannelId(1L),
            name = "Channel One",
            uuid = "uuid-1",
            number = 1L,
            numberMinor = 0L,
            icon = ChannelIcon.ImageCache(ArtworkId(12)),
            currentEventId = EventId(100L),
            nextEventId = EventId(101L),
            services = listOf(serviceWithConditionalAccess, serviceWithoutConditionalAccess),
            tagIds = listOf(ChannelTagId(10L), ChannelTagId(20L)),
        )
        val emptyChannel = Channel.create(id = ChannelId(2L))
        val populatedTag = ChannelTag.create(
            id = ChannelTagId(10L),
            name = "Tag One",
            uuid = "tag-uuid-1",
            index = 1L,
            icon = ChannelIcon.ImageCache(ArtworkId(34)),
            titledIcon = true,
            channelIds = listOf(ChannelId(1L)),
        )
        val emptyTag = ChannelTag.create(id = ChannelTagId(20L))
        val catalog = ChannelCatalog.create(
            channels = listOf(populatedChannel, emptyChannel),
            tags = listOf(populatedTag, emptyTag),
        )

        val restored = catalog.toDto().toModel()

        assertEquals(catalog, restored)
    }

    @Test
    fun `cached icon selectors restore image cache artwork and remote URLs but drop malformed icons`() {
        assertEquals("imagecache/12", Channel.create(ChannelId(1L), icon = ChannelIcon.ImageCache(ArtworkId(12))).toDto().icon)
        assertEquals("imagecache/34", ChannelTag.create(ChannelTagId(1L), icon = ChannelIcon.ImageCache(ArtworkId(34))).toDto().icon)
        assertEquals(ChannelIcon.ImageCache(ArtworkId(12)), ChannelDto(id = 1L, icon = "/imagecache/12").toModel().icon)
        val url = "http://example.invalid/logo.png"
        assertEquals(ChannelIcon.parse(url), ChannelDto(id = 1L, icon = url).toModel().icon)
        assertNull(ChannelTagDto(id = 1L, icon = "picon/x").toModel().icon)
        assertNull(ChannelDto(id = 1L, icon = "https://").toModel().icon)
        assertNull(ChannelTagDto(id = 1L, icon = "file:///logo.png").toModel().icon)
    }

    @Test
    fun `epg snapshot round trips through the DTO including an empty coverage`() {
        val populatedRating = EpgRating(
            age = 12L,
            label = null,
            icon = "rating-icon",
            authority = null,
            country = "AT",
            stars = null,
        )
        val populatedEpisode = EpgEpisode(
            id = EpgEpisodeId(5L),
            seriesLinkId = null,
            seasonNumber = 1L,
            seasonCount = null,
            episodeNumber = 3L,
            episodeCount = null,
            partNumber = 1L,
            partCount = null,
            onscreen = "S01E03",
        )
        val start = Instant.fromEpochMilliseconds(1_700_000_000_000L)
        val stop = Instant.fromEpochMilliseconds(1_700_003_600_000L)
        val populatedEvent = EpgEvent.create(
            id = EventId(1L),
            channelId = ChannelId(1L),
            start = start,
            stop = stop,
            title = "Title",
            subtitle = "Subtitle",
            summary = "Summary",
            description = "Description",
            genre = "Genre",
            categories = listOf("Category A", "Category B"),
            keywords = listOf("keyword"),
            seriesLinkUri = "series-uri",
            episodeUri = "episode-uri",
            contentGenre = at.bernhardberger.tvheadend.sdk.core.ContentGenre.fromContentType(16),
            rating = populatedRating,
            copyrightYear = 2024L,
            firstAired = start,
            isNew = true,
            episode = populatedEpisode,
            image = ArtworkId(7),
            dvrEntryId = DvrEntryId(9L),
            nextEventId = EventId(2L),
            isRepeat = true,
            posterImage = ProgrammeImage.ImageCache(ArtworkId(8)),
            backdropImage = ProgrammeImage.Remote(
                requireNotNull(RemoteArtworkUrl.parse("https://images.invalid/backdrop.jpg")),
            ),
            stillImage = ProgrammeImage.ImageCache(ArtworkId(9)),
        )
        val minimalEvent = EpgEvent.create(
            id = EventId(2L),
            start = start,
            stop = stop,
        )
        val populatedCoverage = EpgCoverage.create(
            channelId = ChannelId(1L),
            coveredFrom = start,
            coveredTo = stop,
            queriedTo = null,
        )
        val emptyCoverage = EpgCoverage.empty(
            channelId = ChannelId(2L),
            queriedTo = stop,
        )
        // A URL replaces the selector, so the single cached image field restores the event.
        val remoteImageEvent = EpgEvent.create(
            id = EventId(3L), start = start, stop = stop, image = ArtworkId(9), isRepeat = false,
        )
            .withRemoteImage(RemoteArtworkUrl.parse("https://images.invalid/programme.jpg?size=2"))
        val snapshot = EpgSnapshot.create(
            events = listOf(populatedEvent, minimalEvent, remoteImageEvent),
            coverages = listOf(populatedCoverage, emptyCoverage),
        )

        val restored = EpgSnapshot.create(
            events = snapshot.events.map {
                kotlinx.serialization.json.Json.decodeFromString(EpgEventDto.serializer(),
                    kotlinx.serialization.json.Json.encodeToString(EpgEventDto.serializer(), it.toDto())).toModel()
            },
            coverages = snapshot.coverages.map { it.toDto().toModel() },
        )

        assertEquals(snapshot, restored)
        // True, false and unknown stay distinct across the cache.
        assertEquals(
            mapOf(EventId(1L) to true, EventId(2L) to null, EventId(3L) to false),
            restored.events.associate { it.id to it.isRepeat },
        )
        assertTrue(restored.coverages[1].isEmpty)
    }

    @Test
    fun `cache DTO string forms redact server-supplied URIs and icons`() {
        val rating = EpgRatingDto(icon = "rating-icon-secret")
        val event = EpgEventDto(
            id = 1L,
            start = 0L,
            stop = 1L,
            seriesLinkUri = "series-uri-secret",
            episodeUri = "episode-uri-secret",
            rating = rating,
            image = "image-uri-secret",
        )
        val channel = ChannelDto(id = 1L, icon = "channel-icon-secret")
        val tag = ChannelTagDto(id = 1L, icon = "tag-icon-secret")

        for (dto in listOf<Any>(rating, event, channel, tag)) {
            assertFalse(dto.toString().contains("secret"), dto::class.simpleName)
        }
        assertEquals(event, event.copy())
        assertEquals(
            event,
            ProtoBuf.decodeFromByteArray(
                EpgEventDto.serializer(),
                ProtoBuf.encodeToByteArray(EpgEventDto.serializer(), event),
            ),
        )
    }
}
