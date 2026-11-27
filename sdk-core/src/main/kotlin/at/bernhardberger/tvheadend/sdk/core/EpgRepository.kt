@file:OptIn(at.bernhardberger.tvheadend.sdk.playback.ExperimentalTvheadendApi::class)

package at.bernhardberger.tvheadend.sdk.core

import at.bernhardberger.tvheadend.sdk.playback.TvheadendFailure
import java.util.Collections
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val EPG_U32_MAX: Long = 0xffff_ffffL

/** Stable Tvheadend EPG episode identifier. */
@JvmInline
public value class EpgEpisodeId(public val value: Long) {
    init {
        requireEpgU32("EpgEpisodeId", value)
    }

    override fun toString(): String = "EpgEpisodeId(<redacted>)"
}

/** Stable Tvheadend EPG series-link identifier. */
@JvmInline
public value class EpgSeriesLinkId(public val value: Long) {
    init {
        requireEpgU32("EpgSeriesLinkId", value)
    }

    override fun toString(): String = "EpgSeriesLinkId(<redacted>)"
}

/** Stable Tvheadend DVR entry identifier referenced by EPG metadata. */
@JvmInline
public value class DvrEntryId(public val value: Long) {
    init {
        requireEpgU32("DvrEntryId", value)
    }

    override fun toString(): String = "DvrEntryId(<redacted>)"
}

/** Content-rating observations attached to one EPG event. */
public data class EpgRating(
    public val age: Long?,
    public val label: String?,
    public val icon: String?,
    public val authority: String?,
    public val country: String?,
    public val stars: Long?,
) {
    init {
        age?.let { requireEpgU32("EpgRating age", it) }
        stars?.let { requireEpgU32("EpgRating stars", it) }
    }

    override fun toString(): String = "EpgRating(<redacted>)"
}

/** Episode, season, and part numbering attached to one EPG event. */
public data class EpgEpisode(
    public val id: EpgEpisodeId?,
    public val seriesLinkId: EpgSeriesLinkId?,
    public val seasonNumber: Long?,
    public val seasonCount: Long?,
    public val episodeNumber: Long?,
    public val episodeCount: Long?,
    public val partNumber: Long?,
    public val partCount: Long?,
    public val onscreen: String?,
) {
    init {
        listOfNotNull(
            seasonNumber,
            seasonCount,
            episodeNumber,
            episodeCount,
            partNumber,
            partCount,
        ).forEach { requireEpgU32("EpgEpisode number", it) }
    }

    override fun toString(): String = "EpgEpisode(<redacted>)"
}

/** Immutable programme metadata with wall-clock timing. */
@ConsistentCopyVisibility
public data class EpgEvent private constructor(
    public val id: EventId,
    public val channelId: ChannelId?,
    public val start: Instant,
    public val stop: Instant,
    public val title: String?,
    public val subtitle: String?,
    public val summary: String?,
    public val description: String?,
    public val genre: String?,
    public val categories: List<String>?,
    public val keywords: List<String>?,
    public val seriesLinkUri: String?,
    public val episodeUri: String?,
    public val contentGenre: ContentGenre?,
    public val rating: EpgRating?,
    public val copyrightYear: Long?,
    public val firstAired: Instant?,
    public val isNew: Boolean?,
    public val episode: EpgEpisode?,
    public val image: ArtworkId?,
    public val dvrEntryId: DvrEntryId?,
    public val nextEventId: EventId?,
    /**
     * Cast and crew in server order, or null when no credits were sent. Absence is normal:
     * Tvheadend emits these only for XMLTV with "scrape extra" enabled, not DVB EIT or basic
     * HTSP output (src/htsp_server.c:1373-1374; src/epggrab/module/xmltv.c:705-709,793,884).
     * Each wire name/role pair is retained in server order. Names can repeat, for example
     * when the same person is both director and writer; the SDK preserves both entries.
     *
     * Estimated incremental retention on a compressed-reference JVM with 20-character Latin-1
     * names: about 96 bytes per credit (including name and list slots), plus about 128 bytes
     * per credited event for reducer/public list containers. Known roles are shared constants.
     * At 6,340 events, five credits each is about 3.7 MiB; twenty each is about 12.4 MiB.
     * These are estimates, not measurements; string encoding and VM layout affect actual use.
     */
    @at.bernhardberger.tvheadend.sdk.playback.ExperimentalTvheadendApi
    public val credits: List<EpgCredit>? = null,
    /**
     * Programme image as an absolute HTTP(S) URL, or null. Tvheadend sends one instead of an
     * image-cache selector for [image] when its image cache is off, for example for XMLTV
     * images. Set it on application fakes with [withRemoteImage].
     */
    public val remoteImage: RemoteArtworkUrl? = null,
    /**
     * Whether the server flags this broadcast as a repeat: true when it does, false when it does
     * not and the connection is known to have negotiated HTSP 45 or later, and null when that is
     * unknown, for example on a connection that negotiated an older version or for a guide cached
     * by an earlier SDK version. A flag the server sends is always kept. False only means the
     * server's own repeat flag is clear, which is what its automatic recordings test, not that
     * the broadcast is a first showing; [isNew] being null or false does not make a broadcast a
     * repeat either.
     */
    public val isRepeat: Boolean? = null,
    /** Holds the programme poster from HTSP 46 or later. See [stillImage] for fallbacks. */
    public val posterImage: ProgrammeImage? = null,
    /** Holds the programme backdrop from HTSP 46 or later. See [stillImage] for fallbacks. */
    public val backdropImage: ProgrammeImage? = null,
    /**
     * Holds the programme still from HTSP 46 or later.
     *
     * Each typed image is null if the server has none, does not send typed images, sends a value
     * that is neither an image-cache selector nor an HTTP(S) URL, or an earlier SDK version
     * cached the guide. Fall back to [image] or [remoteImage].
     */
    public val stillImage: ProgrammeImage? = null,
) {
    // Events are immutable and shared by successive snapshots. Preserve the data-class hash,
    // but compute it only once rather than rehashing every field on each guide publication.
    private val contentHash: Int = run {
        var result = id.hashCode()
        result = 31 * result + channelId.hashCode()
        result = 31 * result + start.hashCode()
        result = 31 * result + stop.hashCode()
        result = 31 * result + title.hashCode()
        result = 31 * result + subtitle.hashCode()
        result = 31 * result + summary.hashCode()
        result = 31 * result + description.hashCode()
        result = 31 * result + genre.hashCode()
        result = 31 * result + categories.hashCode()
        result = 31 * result + keywords.hashCode()
        result = 31 * result + seriesLinkUri.hashCode()
        result = 31 * result + episodeUri.hashCode()
        result = 31 * result + contentGenre.hashCode()
        result = 31 * result + rating.hashCode()
        result = 31 * result + copyrightYear.hashCode()
        result = 31 * result + firstAired.hashCode()
        result = 31 * result + isNew.hashCode()
        result = 31 * result + episode.hashCode()
        result = 31 * result + image.hashCode()
        result = 31 * result + dvrEntryId.hashCode()
        result = 31 * result + nextEventId.hashCode()
        result = 31 * result + credits.hashCode()
        result = 31 * result + remoteImage.hashCode()
        result = 31 * result + isRepeat.hashCode()
        result = 31 * result + posterImage.hashCode()
        result = 31 * result + backdropImage.hashCode()
        31 * result + stillImage.hashCode()
    }

    override fun hashCode(): Int = contentHash

    override fun toString(): String = "EpgEvent(<redacted>)"

    /**
     * Returns this event with [remoteImage] replaced. Tvheadend sends either an image-cache
     * selector or a URL, so a non-null [remoteImage] also clears [image].
     */
    public fun withRemoteImage(remoteImage: RemoteArtworkUrl?): EpgEvent =
        copy(image = image.takeIf { remoteImage == null }, remoteImage = remoteImage)

    public companion object {
        /** Creates an event while validating timing and defensively copying collections. */
        public fun create(
            id: EventId,
            channelId: ChannelId? = null,
            start: Instant,
            stop: Instant,
            title: String? = null,
            subtitle: String? = null,
            summary: String? = null,
            description: String? = null,
            genre: String? = null,
            categories: List<String>? = null,
            keywords: List<String>? = null,
            seriesLinkUri: String? = null,
            episodeUri: String? = null,
            contentGenre: ContentGenre? = null,
            rating: EpgRating? = null,
            copyrightYear: Long? = null,
            firstAired: Instant? = null,
            isNew: Boolean? = null,
            episode: EpgEpisode? = null,
            image: ArtworkId? = null,
            dvrEntryId: DvrEntryId? = null,
            nextEventId: EventId? = null,
            isRepeat: Boolean? = null,
            posterImage: ProgrammeImage? = null,
            backdropImage: ProgrammeImage? = null,
            stillImage: ProgrammeImage? = null,
        ): EpgEvent = create(
            id, channelId, start, stop, title, subtitle, summary, description, genre,
            categories, keywords, seriesLinkUri, episodeUri, contentGenre, rating,
            copyrightYear, firstAired, isNew, episode, image, dvrEntryId, nextEventId,
            credits = null,
            isRepeat = isRepeat,
            posterImage = posterImage,
            backdropImage = backdropImage,
            stillImage = stillImage,
        )

        /** Creates an event with explicitly supplied credits, defensively copying collections. */
        @at.bernhardberger.tvheadend.sdk.playback.ExperimentalTvheadendApi
        public fun create(
            id: EventId,
            channelId: ChannelId? = null,
            start: Instant,
            stop: Instant,
            title: String? = null,
            subtitle: String? = null,
            summary: String? = null,
            description: String? = null,
            genre: String? = null,
            categories: List<String>? = null,
            keywords: List<String>? = null,
            seriesLinkUri: String? = null,
            episodeUri: String? = null,
            contentGenre: ContentGenre? = null,
            rating: EpgRating? = null,
            copyrightYear: Long? = null,
            firstAired: Instant? = null,
            isNew: Boolean? = null,
            episode: EpgEpisode? = null,
            image: ArtworkId? = null,
            dvrEntryId: DvrEntryId? = null,
            nextEventId: EventId? = null,
            credits: List<EpgCredit>?,
            isRepeat: Boolean? = null,
            posterImage: ProgrammeImage? = null,
            backdropImage: ProgrammeImage? = null,
            stillImage: ProgrammeImage? = null,
        ): EpgEvent {
            require(stop >= start) { "EpgEvent stop must not precede start" }
            copyrightYear?.let { requireEpgU32("EpgEvent copyrightYear", it) }
            return EpgEvent(
                id = id,
                channelId = channelId,
                start = start,
                stop = stop,
                title = title,
                subtitle = subtitle,
                summary = summary,
                description = description,
                genre = genre,
                categories = categories?.toEpgImmutableList(),
                keywords = keywords?.toEpgImmutableList(),
                seriesLinkUri = seriesLinkUri,
                episodeUri = episodeUri,
                contentGenre = contentGenre,
                rating = rating,
                copyrightYear = copyrightYear,
                firstAired = firstAired,
                isNew = isNew,
                isRepeat = isRepeat,
                episode = episode,
                image = image,
                dvrEntryId = dvrEntryId,
                nextEventId = nextEventId,
                credits = credits?.toEpgImmutableList(),
                posterImage = posterImage,
                backdropImage = backdropImage,
                stillImage = stillImage,
            )
        }
    }
}

/** Actual retained and successfully queried EPG horizon for one channel. */
@ConsistentCopyVisibility
public data class EpgCoverage private constructor(
    public val channelId: ChannelId,
    public val coveredFrom: Instant,
    public val coveredTo: Instant,
    public val queriedTo: Instant?,
) {
    /** Whether actual retained coverage is represented by an inverted interval. */
    public val isEmpty: Boolean
        get() = coveredFrom > coveredTo

    /** Furthest point proven by retained events or a successful query. */
    public val knownTo: Instant?
        get() = when {
            isEmpty -> queriedTo
            queriedTo == null -> coveredTo
            else -> maxOf(coveredTo, queriedTo)
        }

    override fun toString(): String = "EpgCoverage(<redacted>)"

    public companion object {
        /** Creates non-empty actual coverage for one channel. */
        public fun create(
            channelId: ChannelId,
            coveredFrom: Instant,
            coveredTo: Instant,
            queriedTo: Instant? = null,
        ): EpgCoverage {
            require(coveredTo >= coveredFrom) { "EpgCoverage stop must not precede start" }
            return EpgCoverage(channelId, coveredFrom, coveredTo, queriedTo)
        }

        /** Creates canonical empty actual coverage as an inverted interval. */
        public fun empty(
            channelId: ChannelId,
            queriedTo: Instant? = null,
        ): EpgCoverage = EpgCoverage(
            channelId = channelId,
            coveredFrom = Instant.DISTANT_FUTURE,
            coveredTo = Instant.DISTANT_PAST,
            queriedTo = queriedTo,
        )
    }
}

/** One immutable EPG event and per-channel coverage snapshot. */
@ConsistentCopyVisibility
public data class EpgSnapshot private constructor(
    /**
     * Programmes for display. After a warm start or same-profile reconnect, this can include
     * cached or previously retained carryover programmes starting beyond their channel's live
     * coverage; they carry no live proof and disappear once live coverage reaches them.
     */
    public val events: List<EpgEvent>,
    /** Per-channel coverage proven by live data only; carryover events never extend it. */
    public val coverages: List<EpgCoverage>,
    /** Deleted, ended programmes retained for display only; never live schedule or action authority. */
    public val historicalEvents: List<EpgEvent>,
) {
    // Snapshots hold up to hundreds of thousands of events and are compared by state flows and
    // UI keys on every publication. The content hash is computed once on the producing thread so
    // that unequal snapshots are rejected without walking both event lists.
    private val contentHash: Int = 31 * (31 * events.hashCode() + coverages.hashCode()) + historicalEvents.hashCode()

    // Shared only for equal, ordered immutable event lists. Holders capture the lists rather
    // than earlier snapshots, so an unprepared index cannot retain a chain of publications.
    private var eventIndexes = EpgEventIndexes(events)
    private var historyIndexes = EpgEventIndexes(historicalEvents)

    @get:JvmSynthetic
    internal val eventsById: Map<EventId, EpgEvent?> get() = eventIndexes.byId

    @get:JvmSynthetic
    internal val eventsByChannel: Map<ChannelId?, List<EpgEvent>> get() = eventIndexes.byChannel

    @get:JvmSynthetic
    internal val historyByChannel: Map<ChannelId?, List<EpgEvent>> get() = historyIndexes.byChannel

    /** Session producers prepare lookup storage before exposing a snapshot to UI observers. */
    internal fun prepareForObservation() {
        eventsById
        eventsByChannel
        historyByChannel
    }

    override fun equals(other: Any?): Boolean =
        this === other ||
            other is EpgSnapshot &&
            contentHash == other.contentHash &&
            events == other.events &&
            coverages == other.coverages &&
            historicalEvents == other.historicalEvents

    override fun hashCode(): Int = contentHash

    override fun toString(): String = "EpgSnapshot(<redacted>)"

    // Coverage changes still rebuild the snapshot, but need no new event storage or indexes.
    // Exact list equality (including order and duplicates), never hashes alone, proves reuse.
    internal fun withUpdatedContent(
        events: List<EpgEvent>,
        coverages: List<EpgCoverage>,
        historicalEvents: List<EpgEvent>,
    ): EpgSnapshot {
        val sameEvents = this.events == events
        val sameHistory = this.historicalEvents == historicalEvents
        return EpgSnapshot(
            events = if (sameEvents) this.events else events.toEpgImmutableList(),
            coverages = coverages.toEpgImmutableList(),
            historicalEvents = if (sameHistory) this.historicalEvents else historicalEvents.toEpgImmutableList(),
        ).also { snapshot ->
            if (sameEvents) snapshot.eventIndexes = eventIndexes
            if (sameHistory) snapshot.historyIndexes = historyIndexes
        }
    }

    public companion object {
        /** Creates a snapshot while defensively copying both lists. */
        public fun create(
            events: List<EpgEvent> = emptyList(),
            coverages: List<EpgCoverage> = emptyList(),
            historicalEvents: List<EpgEvent> = emptyList(),
        ): EpgSnapshot = EpgSnapshot(
            events = events.toEpgImmutableList(),
            coverages = coverages.toEpgImmutableList(),
            historicalEvents = historicalEvents.toEpgImmutableList(),
        )
    }
}

private class EpgEventIndexes(private val events: List<EpgEvent>) {
    // Null values preserve singleOrNull semantics for duplicate IDs in consumer-created snapshots.
    val byId: Map<EventId, EpgEvent?> by lazy {
        buildMap(events.size) {
            val duplicates = HashSet<EventId>()
            for (event in events) {
                if (put(event.id, event) != null) duplicates.add(event.id)
            }
            // Mark ambiguity only after insertion so third and later duplicates stay ambiguous.
            for (id in duplicates) put(id, null)
        }
    }

    val byChannel: Map<ChannelId?, List<EpgEvent>> by lazy { events.groupBy(EpgEvent::channelId) }
}

/**
 * Bounds explicit EPG acquisition and retained future programme metadata.
 *
 * The default remains 24 hours with at most 100,000 retained events. Configured horizons use
 * whole-second precision and range from 24 hours through seven days, inclusive. Retained-event
 * limits range from 1 through 250,000, inclusive. The limit counts current programmes only;
 * display-only carryover uses spare room and yields first.
 *
 * When the event limit is full, the SDK makes room instead of refusing new programmes. It evicts
 * programmes that have already ended, then the far ends of channel schedules, farthest from a
 * protected window first, down to slightly below the limit so one pass serves many additions.
 * Protected are the next 20 hours of every channel and, up to its boundary, every channel of the
 * eight most recent explicit coverage calls and of every pending one; a batch call counts once
 * for all its channels. A call stays among the recent eight until newer calls displace it or the
 * session generation changes. Eviction removes a channel's far end only and caps that channel's
 * coverage just before the earliest evicted start, so coverage never claims an evicted programme
 * and a later request for it queries again. Programmes added beyond the cap are kept but never
 * extend coverage; only a successful query for that channel past the cap raises it. Only when the
 * protected programmes alone would exceed the limit is an asynchronous addition ignored, or a
 * query rejected atomically without advancing its coverage boundary.
 * Policies compare by their horizon and retained-event limit.
 */
public class EpgCoveragePolicy private constructor(
    public val futureHorizon: Duration,
    public val maximumRetainedEvents: Int,
) {
    init {
        require(futureHorizon.isFinite()) {
            "EpgCoveragePolicy futureHorizon must be finite"
        }
        require(futureHorizon == futureHorizon.inWholeSeconds.seconds) {
            "EpgCoveragePolicy futureHorizon must use whole seconds"
        }
        require(futureHorizon in EPG_COVERAGE_MINIMUM_HORIZON..EPG_COVERAGE_MAXIMUM_HORIZON) {
            "EpgCoveragePolicy futureHorizon must be between 24 hours and 7 days"
        }
        require(maximumRetainedEvents in 1..EPG_COVERAGE_MAXIMUM_RETAINED_EVENTS) {
            "EpgCoveragePolicy maximumRetainedEvents must be between 1 and 250000"
        }
    }

    override fun equals(other: Any?): Boolean =
        other is EpgCoveragePolicy &&
            futureHorizon == other.futureHorizon &&
            maximumRetainedEvents == other.maximumRetainedEvents

    override fun hashCode(): Int = 31 * futureHorizon.hashCode() + maximumRetainedEvents

    override fun toString(): String =
        "EpgCoveragePolicy(futureHorizon=$futureHorizon, " +
            "maximumRetainedEvents=$maximumRetainedEvents)"

    public companion object {
        /** Creates a bounded policy from a typed Kotlin duration. */
        public fun create(
            futureHorizon: Duration = EPG_COVERAGE_MINIMUM_HORIZON,
        ): EpgCoveragePolicy = EpgCoveragePolicy(
            futureHorizon,
            EPG_COVERAGE_DEFAULT_MAXIMUM_RETAINED_EVENTS,
        )

        /** Creates a bounded policy with an explicit retained-event limit. */
        public fun create(
            futureHorizon: Duration,
            maximumRetainedEvents: Int,
        ): EpgCoveragePolicy = EpgCoveragePolicy(futureHorizon, maximumRetainedEvents)

        /** Creates a bounded policy for Java callers using whole hours. */
        @JvmStatic
        public fun createFromHours(futureHorizonHours: Long): EpgCoveragePolicy =
            create(futureHorizonHours.hours)

        /** Creates a bounded policy with an explicit retained-event limit for Java callers. */
        @JvmStatic
        public fun createFromHours(
            futureHorizonHours: Long,
            maximumRetainedEvents: Int,
        ): EpgCoveragePolicy = create(futureHorizonHours.hours, maximumRetainedEvents)
    }
}

/** Freshness and synchronization state of programme-guide metadata. */
public sealed interface EpgRepositoryState {
    /** No EPG snapshot has been synchronized. */
    public data object Empty : EpgRepositoryState

    /** A new EPG snapshot is synchronizing, optionally retaining prior data. */
    public data class Synchronizing(
        public val staleSnapshot: EpgSnapshot?,
    ) : EpgRepositoryState {
        override fun toString(): String = "EpgRepositoryState.Synchronizing(<redacted>)"
    }

    /** The EPG snapshot is current for the active connection generation. */
    public data class Current(
        public val snapshot: EpgSnapshot,
    ) : EpgRepositoryState {
        override fun toString(): String = "EpgRepositoryState.Current(<redacted>)"
    }

    /** The retained EPG snapshot belongs to an inactive connection generation. */
    public data class Stale(
        public val snapshot: EpgSnapshot,
    ) : EpgRepositoryState {
        override fun toString(): String = "EpgRepositoryState.Stale(<redacted>)"
    }
}

/** Returns this state's current or retained EPG snapshot for display without copying it. */
public val EpgRepositoryState.epgSnapshotForDisplay: EpgSnapshot?
    get() = when (this) {
        EpgRepositoryState.Empty -> null
        is EpgRepositoryState.Synchronizing -> staleSnapshot
        is EpgRepositoryState.Current -> snapshot
        is EpgRepositoryState.Stale -> snapshot
    }

/** Describes the provenance and synchronization state of [epgSnapshotForDisplay]. */
public val EpgRepositoryState.epgSnapshotAuthority: RetainedMetadataAuthority
    get() = when (this) {
        EpgRepositoryState.Empty -> RetainedMetadataAuthority.ABSENT
        is EpgRepositoryState.Synchronizing -> if (staleSnapshot == null) {
            RetainedMetadataAuthority.SYNCHRONIZING_WITHOUT_RETAINED_DATA
        } else {
            RetainedMetadataAuthority.SYNCHRONIZING_WITH_RETAINED_DATA
        }
        is EpgRepositoryState.Current -> RetainedMetadataAuthority.CURRENT
        is EpgRepositoryState.Stale -> RetainedMetadataAuthority.STALE
    }

/** Settled outcome of acquiring EPG coverage for one exact session observation. */
public sealed interface EpgCoverageAcquisitionResult {
    /** Coverage settled with retained programme data in this exact immutable observation. */
    public class CoveredWithData(
        public val observation: SessionObservation,
    ) : EpgCoverageAcquisitionResult {
        override fun toString(): String = "EpgCoverageAcquisitionResult.CoveredWithData(<redacted>)"
    }

    /** A successful query proved coverage without retaining programme data. */
    public class CoveredEmpty(
        public val observation: SessionObservation,
    ) : EpgCoverageAcquisitionResult {
        override fun toString(): String = "EpgCoverageAcquisitionResult.CoveredEmpty(<redacted>)"
    }

    /** The channel, configured future window, or server query capability is not eligible. */
    public data object Ineligible : EpgCoverageAcquisitionResult

    /**
     * The configured retained-event limit cannot hold this request's programmes.
     *
     * The query result would not fit even after evicting every programme outside the protected
     * windows described by [EpgCoveragePolicy], so it was rejected atomically and coverage did not
     * advance. A later request may succeed once time passes, newer coverage calls displace the
     * protected request windows, or server deletions free capacity. A repeated request for the same or an earlier boundary waits
     * for the channel cooldown before it queries again; a later boundary queries at once.
     */
    public data object CapacityExhausted : EpgCoverageAcquisitionResult

    /** The originating observation is no longer current for its owning session. */
    public data object ObservationExpired : EpgCoverageAcquisitionResult
}

/** Ordered settlement of one channel in a batch EPG coverage acquisition. */
public sealed interface EpgCoverageBatchSettlement {
    /** Channel selected by the consumer. */
    public val channelId: ChannelId

    /** Authoritative coverage settled with retained programme data. */
    public class CoveredWithData(
        override val channelId: ChannelId,
        public val observation: SessionObservation,
    ) : EpgCoverageBatchSettlement {
        override fun toString(): String = "EpgCoverageBatchSettlement.CoveredWithData(<redacted>)"
    }

    /** An authoritative successful query settled without retained programme data. */
    public class CoveredEmpty(
        override val channelId: ChannelId,
        public val observation: SessionObservation,
    ) : EpgCoverageBatchSettlement {
        override fun toString(): String = "EpgCoverageBatchSettlement.CoveredEmpty(<redacted>)"
    }

    /** The selected channel was absent from the originating observation. */
    public class TargetAbsent(
        override val channelId: ChannelId,
    ) : EpgCoverageBatchSettlement {
        override fun toString(): String = "EpgCoverageBatchSettlement.TargetAbsent(<redacted>)"
    }

    /** The target horizon, channel, or server query capability rejected this channel request. */
    public class Rejected(
        override val channelId: ChannelId,
    ) : EpgCoverageBatchSettlement {
        override fun toString(): String = "EpgCoverageBatchSettlement.Rejected(<redacted>)"
    }

    /**
     * The configured retained-event limit cannot hold this channel request's programmes.
     *
     * The query result would not fit even after evicting every programme outside the protected
     * windows described by [EpgCoveragePolicy], so it was rejected atomically and coverage did not
     * advance. A later request may succeed once time passes, newer coverage calls displace the
     * protected request windows, or server deletions free capacity. A repeated request for the same or an earlier boundary waits
     * for the channel cooldown before it queries again; a later boundary queries at once.
     */
    public class CapacityExhausted(
        override val channelId: ChannelId,
    ) : EpgCoverageBatchSettlement {
        override fun toString(): String = "EpgCoverageBatchSettlement.CapacityExhausted(<redacted>)"
    }

    /** The originating observation expired before this channel settled. */
    public class ObservationExpired(
        override val channelId: ChannelId,
    ) : EpgCoverageBatchSettlement {
        override fun toString(): String = "EpgCoverageBatchSettlement.ObservationExpired(<redacted>)"
    }
}

/** Immutable ordered settlements for one deduplicated EPG coverage batch. */
@ConsistentCopyVisibility
public data class EpgCoverageBatchResult private constructor(
    public val settlements: List<EpgCoverageBatchSettlement>,
) {
    override fun toString(): String = "EpgCoverageBatchResult(<redacted>)"

    public companion object {
        /** Creates a result while defensively copying settlements in association order. */
        public fun create(
            settlements: List<EpgCoverageBatchSettlement>,
        ): EpgCoverageBatchResult = EpgCoverageBatchResult(settlements.toEpgImmutableList())
    }
}

/**
 * Immutable filters for one explicit server-backed EPG text search.
 *
 * [contentType] is an unsigned eight-bit genre code. Tvheadend servers using HTSP before version
 * 6 reinterpret values `0..15` as legacy major categories, so only those inputs are distinct on
 * such servers. Durations use finite whole seconds within the server's signed 32-bit storage.
 *
 * [query] matches titles by default. [fullText] also matches subtitle, summary, description,
 * credits and keywords. [mergeText] matches one string merged from the event's text fields, the
 * way an [AutorecRule] with [AutorecRule.mergeText] matches, and takes priority over [fullText].
 * Tvheadend added merge-text matching without a protocol version change; older servers ignore
 * [mergeText] and search as if it were false.
 */
@ConsistentCopyVisibility
public data class EpgSearchRequest private constructor(
    public val query: String,
    public val fullText: Boolean,
    public val mergeText: Boolean,
    public val channelId: ChannelId?,
    public val tagId: ChannelTagId?,
    public val contentType: Long?,
    public val language: String?,
    public val minimumDuration: Duration?,
    public val maximumDuration: Duration?,
) {
    init {
        contentType?.let {
            require(it in 0L..EPG_CONTENT_TYPE_MAX) {
                "EpgSearchRequest contentType must be an unsigned 8-bit value"
            }
        }
        minimumDuration?.requireEpgSearchDuration("minimumDuration")
        maximumDuration?.requireEpgSearchDuration("maximumDuration")
        require(minimumDuration == null || maximumDuration == null || minimumDuration <= maximumDuration) {
            "EpgSearchRequest minimumDuration must not exceed maximumDuration"
        }
    }

    override fun toString(): String = "EpgSearchRequest(<redacted>)"

    public companion object {
        /** Creates one validated search request from typed Kotlin filter values. */
        public fun create(
            query: String,
            fullText: Boolean = false,
            mergeText: Boolean = false,
            channelId: ChannelId? = null,
            tagId: ChannelTagId? = null,
            contentType: Long? = null,
            language: String? = null,
            minimumDuration: Duration? = null,
            maximumDuration: Duration? = null,
        ): EpgSearchRequest = EpgSearchRequest(
            query = query,
            fullText = fullText,
            mergeText = mergeText,
            channelId = channelId,
            tagId = tagId,
            contentType = contentType,
            language = language,
            minimumDuration = minimumDuration,
            maximumDuration = maximumDuration,
        )

        /** Creates one validated request for Java callers using numeric IDs and whole seconds. */
        @JvmStatic
        public fun createFromSeconds(
            query: String,
            fullText: Boolean,
            mergeText: Boolean,
            channelId: Long?,
            tagId: Long?,
            contentType: Long?,
            language: String?,
            minimumDurationSeconds: Long?,
            maximumDurationSeconds: Long?,
        ): EpgSearchRequest = create(
            query = query,
            fullText = fullText,
            mergeText = mergeText,
            channelId = channelId?.let(::ChannelId),
            tagId = tagId?.let(::ChannelTagId),
            contentType = contentType,
            language = language,
            minimumDuration = minimumDurationSeconds?.seconds,
            maximumDuration = maximumDurationSeconds?.seconds,
        )
    }
}

/** Settled outcome of one explicit EPG search for an exact session observation. */
public sealed interface EpgSearchResult {
    /** The server returned this immutable finite event list, which may be empty. */
    public class Available private constructor(
        public val events: List<EpgEvent>,
        /**
         * Exact proof that authorized this operation.
         *
         * Provenance does not guarantee that the proof is still current when the result is read.
         */
        public val originatingSession: CurrentSessionObservation,
    ) : EpgSearchResult {
        override fun toString(): String = "EpgSearchResult.Available(<redacted>)"

        public companion object {
            /** Creates a successful result while defensively copying the event list. */
            public fun create(
                events: List<EpgEvent>,
                originatingSession: CurrentSessionObservation,
            ): Available = Available(
                events = events.toEpgImmutableList(),
                originatingSession = originatingSession,
            )
        }
    }

    /**
     * EPG search failed. Tvheadend answers inaccessible channel or tag filters with its generic
     * rejection, [TvheadendFailure.SERVER_REJECTED]; [TvheadendFailure.ACCESS_DENIED] means the
     * protocol explicitly denied EPG search permission. Unsupported means the requested filters
     * are unavailable. A malformed reply implies neither transport loss nor automatic retry.
     * An expired observation was retired before dispatch; a connection change occurred in flight.
     */
    public data class Failed(public val failure: TvheadendFailure) : EpgSearchResult {
        override fun toString(): String = "EpgSearchResult.Failed(failure=$failure)"
    }
}

/** Programme-guide commands for the selected server profile. */
public interface EpgRepository {
    /**
     * Searches the server's EPG for [request] without reading or mutating retained coverage.
     *
     * The request is dispatched only while [currentSession] belongs to this repository's current
     * generation. A generation replacement during the round trip is reported distinctly, and
     * cancellation remains owned by the caller.
     */
    public suspend fun search(
        currentSession: CurrentSessionObservation,
        request: EpgSearchRequest,
    ): EpgSearchResult {
        currentCoroutineContext().ensureActive()
        return EpgSearchResult.Failed(TvheadendFailure.NOT_SUPPORTED)
    }

    /**
     * Acquires settled coverage for one channel through [through].
     *
     * The boundary is floored to the protocol's whole-second precision. An uncovered boundary at
     * or before the current second, or beyond the session's configured [EpgCoveragePolicy], is
     * ineligible. A request may dispatch during the channel's background top-up cooldown, but
     * never beside another query for that channel; after an unsuccessful attempt, an equal or
     * smaller boundary waits for the cooldown its query started, while a later boundary may
     * dispatch again. Repeated requests deduplicate, and ordinary catalog work keeps a fair share
     * of each batch. Cancellation remains owned by the caller.
     */
    public suspend fun acquireCoverage(
        currentSession: CurrentSessionObservation,
        channelId: ChannelId,
        through: Instant,
    ): EpgCoverageAcquisitionResult

    /**
     * Acquires settled coverage for the first occurrence of each [channelIds] entry through
     * [through], preserving that order in the returned association.
     *
     * The whole batch is bound to [currentSession]. Worker-owned cooldown, fairness, spacing,
     * coalescing, and concurrency apply exactly as for [acquireCoverage]. Cancellation remains
     * owned by the caller and does not cancel work shared with another waiter. Visible-channel
     * selection, horizon choice, paging, timeout presentation, and retries remain application
     * policy.
     */
    public suspend fun acquireCoverageBatch(
        currentSession: CurrentSessionObservation,
        channelIds: List<ChannelId>,
        through: Instant,
    ): EpgCoverageBatchResult

    /** Java bridge for [acquireCoverageBatch] using numeric channel identifiers. */
    public suspend fun acquireCoverageBatchFromIds(
        currentSession: CurrentSessionObservation,
        channelIds: LongArray,
        through: Instant,
    ): EpgCoverageBatchResult {
        currentCoroutineContext().ensureActive()
        return acquireCoverageBatch(
            currentSession,
            channelIds.map(::ChannelId),
            through,
        )
    }
}

private fun requireEpgU32(name: String, value: Long) {
    require(value in 0L..EPG_U32_MAX) { "$name must be an unsigned 32-bit value" }
}

private fun Duration.requireEpgSearchDuration(name: String) {
    require(isFinite() && this >= Duration.ZERO) { "EpgSearchRequest $name must be finite and non-negative" }
    require(this == inWholeSeconds.seconds) { "EpgSearchRequest $name must use whole seconds" }
    require(inWholeSeconds <= EPG_SEARCH_DURATION_MAX_SECONDS) {
        "EpgSearchRequest $name must not exceed $EPG_SEARCH_DURATION_MAX_SECONDS seconds"
    }
}

private fun <T> Collection<T>.toEpgImmutableList(): List<T> =
    Collections.unmodifiableList(ArrayList(this))

private const val EPG_CONTENT_TYPE_MAX: Long = 0xff
private const val EPG_SEARCH_DURATION_MAX_SECONDS: Long = 2_147_483_647
private val EPG_COVERAGE_MINIMUM_HORIZON: Duration = 24.hours
private val EPG_COVERAGE_MAXIMUM_HORIZON: Duration = 7.days
private const val EPG_COVERAGE_DEFAULT_MAXIMUM_RETAINED_EVENTS = 100_000
private const val EPG_COVERAGE_MAXIMUM_RETAINED_EVENTS = 250_000
