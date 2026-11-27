@file:OptIn(at.bernhardberger.tvheadend.sdk.playback.ExperimentalTvheadendApi::class)

package at.bernhardberger.tvheadend.sdk.core.metadata

import at.bernhardberger.tvheadend.sdk.core.AutorecRule
import at.bernhardberger.tvheadend.sdk.core.ArtworkId
import at.bernhardberger.tvheadend.sdk.core.BroadcastType
import at.bernhardberger.tvheadend.sdk.core.ContentGenre
import at.bernhardberger.tvheadend.sdk.core.DuplicateDetection
import at.bernhardberger.tvheadend.sdk.core.DvrPriority
import at.bernhardberger.tvheadend.sdk.core.RemoteArtworkUrl
import at.bernhardberger.tvheadend.sdk.core.parseProgrammeImage
import at.bernhardberger.tvheadend.sdk.core.toAutorecTime
import at.bernhardberger.tvheadend.sdk.core.toDvrDays
import at.bernhardberger.tvheadend.sdk.core.toDvrExtraDuration
import at.bernhardberger.tvheadend.sdk.core.toDvrLocalTime
import at.bernhardberger.tvheadend.sdk.core.toDvrRemoval
import at.bernhardberger.tvheadend.sdk.core.toDvrRetention
import at.bernhardberger.tvheadend.sdk.core.DvrEntry
import at.bernhardberger.tvheadend.sdk.core.DvrRecordingFile
import at.bernhardberger.tvheadend.sdk.core.DvrSnapshot
import at.bernhardberger.tvheadend.sdk.core.EpgEpisode
import at.bernhardberger.tvheadend.sdk.core.EpgRating
import at.bernhardberger.tvheadend.sdk.core.TimerecRule
import at.bernhardberger.tvheadend.sdk.core.gateway.AutorecRuleId
import at.bernhardberger.tvheadend.sdk.core.gateway.ChannelId
import at.bernhardberger.tvheadend.sdk.core.gateway.DvrConfigId
import at.bernhardberger.tvheadend.sdk.core.gateway.DvrEntryId
import at.bernhardberger.tvheadend.sdk.core.gateway.DvrEntryState
import at.bernhardberger.tvheadend.sdk.core.gateway.DvrSubscriptionError
import at.bernhardberger.tvheadend.sdk.core.gateway.EventId
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayAutorecRule
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayDvrEntry
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayDvrFailure
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayDvrRecordingFile
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayDvrStats
import at.bernhardberger.tvheadend.sdk.core.gateway.GatewayTimerecRule
import at.bernhardberger.tvheadend.sdk.core.gateway.MetadataEvent
import at.bernhardberger.tvheadend.sdk.core.gateway.TimerecRuleId
import java.util.Collections
import kotlin.time.Duration
import kotlin.time.Instant

@ConsistentCopyVisibility
internal data class ReducedDvrEntry private constructor(
    internal val id: DvrEntryId,
    internal val uuid: String?,
    internal val enabled: Boolean?,
    internal val channelId: ChannelId?,
    internal val channelName: String?,
    internal val eventId: EventId?,
    internal val autorecRuleId: AutorecRuleId?,
    internal val timerecRuleId: TimerecRuleId?,
    internal val start: Instant?,
    internal val stop: Instant?,
    internal val startExtraMinutes: Long?,
    internal val stopExtraMinutes: Long?,
    internal val retentionDays: Long?,
    internal val removalDays: Long?,
    internal val priority: Long?,
    internal val contentType: Long?,
    internal val ageRating: Long?,
    internal val ratingLabel: String?,
    internal val ratingIcon: String?,
    internal val ratingAuthority: String?,
    internal val ratingCountry: String?,
    internal val playCount: Long?,
    internal val playPosition: Duration?,
    internal val seasonNumber: Long?,
    internal val seasonCount: Long?,
    internal val episodeOnscreen: String?,
    internal val episodeNumber: Long?,
    internal val episodeCount: Long?,
    internal val partNumber: Long?,
    internal val partCount: Long?,
    internal val title: String?,
    internal val description: String?,
    internal val summary: String?,
    internal val subtitle: String?,
    internal val owner: String?,
    internal val creator: String?,
    internal val comment: String?,
    internal val image: String?,
    internal val fanartImage: String?,
    internal val imagePoster: String?,
    internal val imageBackdrop: String?,
    internal val imageStill: String?,
    internal val copyrightYear: Long?,
    internal val files: List<GatewayDvrRecordingFile>?,
    internal val path: String?,
    internal val configId: DvrConfigId?,
    internal val duplicate: Long?,
    internal val state: DvrEntryState?,
    internal val failure: GatewayDvrFailure?,
    internal val subscriptionError: DvrSubscriptionError?,
    internal val streamErrors: Long?,
    internal val dataErrors: Long?,
    internal val dataSizeBytes: Long?,
) {
    override fun toString(): String = "ReducedDvrEntry(<redacted>)"

    internal fun patch(stats: GatewayDvrStats): ReducedDvrEntry = copy(
        uuid = stats.uuid,
        state = stats.state,
        duplicate = stats.duplicate,
        failure = stats.failure,
        subscriptionError = stats.subscriptionError,
        streamErrors = stats.streamErrors,
        dataErrors = stats.dataErrors,
        dataSizeBytes = stats.dataSizeBytes,
    )

    internal fun toPublicOrNull(): DvrEntry? {
        if (hasInvalidTiming()) return null
        return DvrEntry.create(
            id = id,
            uuid = uuid,
            enabled = enabled,
            channelId = channelId,
            channelName = channelName,
            eventId = eventId,
            autorecRuleId = autorecRuleId,
            timerecRuleId = timerecRuleId,
            start = start,
            stop = stop,
            startExtraMinutes = startExtraMinutes?.toDvrExtraDuration(),
            stopExtraMinutes = stopExtraMinutes?.toDvrExtraDuration(),
            retention = retentionDays?.toDvrRetention(),
            removal = removalDays?.toDvrRemoval(),
            priority = priority?.let(DvrPriority::fromWire),
            contentGenre = ContentGenre.fromDvrContentType(contentType),
            rating = ratingOrNull(),
            playCount = playCount,
            playPosition = playPosition,
            episode = episodeOrNull(),
            title = title,
            description = description,
            summary = summary,
            subtitle = subtitle,
            owner = owner,
            creator = creator,
            comment = comment,
            image = ArtworkId.parse(image),
            fanartImage = ArtworkId.parse(fanartImage),
            copyrightYear = copyrightYear,
            files = files?.mapNotNull(GatewayDvrRecordingFile::toPublicOrNull),
            path = path,
            configId = configId,
            duplicate = duplicate?.let { it != 0L },
            state = resolvedState(),
            subscriptionError = subscriptionError,
            streamErrors = streamErrors,
            dataErrors = dataErrors,
            dataSizeBytes = dataSizeBytes,
            remoteImage = RemoteArtworkUrl.parse(image),
            remoteFanartImage = RemoteArtworkUrl.parse(fanartImage),
            posterImage = parseProgrammeImage(imagePoster),
            backdropImage = parseProgrammeImage(imageBackdrop),
            stillImage = parseProgrammeImage(imageStill),
        )
    }

    private fun hasInvalidTiming(): Boolean = start != null && stop != null && stop < start

    private fun resolvedState(): DvrEntryState? = when (failure) {
        GatewayDvrFailure.FILE_MISSING -> DvrEntryState.REMOVED
        GatewayDvrFailure.ABORTED, GatewayDvrFailure.PRESENT -> when (state) {
            DvrEntryState.RECORDING -> DvrEntryState.RECORDING_ERROR
            DvrEntryState.COMPLETED -> DvrEntryState.COMPLETED_ERROR
            null -> DvrEntryState.UNKNOWN
            else -> state
        }
        GatewayDvrFailure.NONE, null -> state
    }

    private fun ratingOrNull(): EpgRating? {
        if (
            ageRating == null &&
            ratingLabel == null &&
            ratingIcon == null &&
            ratingAuthority == null &&
            ratingCountry == null
        ) {
            return null
        }
        return EpgRating(
            age = ageRating,
            label = ratingLabel,
            icon = ratingIcon,
            authority = ratingAuthority,
            country = ratingCountry,
            stars = null,
        )
    }

    private fun episodeOrNull(): EpgEpisode? {
        if (
            seasonNumber == null &&
            seasonCount == null &&
            episodeOnscreen == null &&
            episodeNumber == null &&
            episodeCount == null &&
            partNumber == null &&
            partCount == null
        ) {
            return null
        }
        return EpgEpisode(
            id = null,
            seriesLinkId = null,
            seasonNumber = seasonNumber,
            seasonCount = seasonCount,
            episodeNumber = episodeNumber,
            episodeCount = episodeCount,
            partNumber = partNumber,
            partCount = partCount,
            onscreen = episodeOnscreen,
        )
    }

    internal companion object {
        internal fun fromAdd(entry: GatewayDvrEntry): ReducedDvrEntry? = ReducedDvrEntry(
            id = entry.id,
            uuid = entry.uuid,
            enabled = entry.enabled,
            channelId = entry.channelId,
            channelName = entry.channelName,
            eventId = entry.eventId,
            autorecRuleId = entry.autorecRuleId,
            timerecRuleId = entry.timerecRuleId,
            start = entry.start,
            stop = entry.stop,
            startExtraMinutes = entry.startExtraMinutes,
            stopExtraMinutes = entry.stopExtraMinutes,
            retentionDays = entry.retentionDays,
            removalDays = entry.removalDays,
            priority = entry.priority,
            contentType = entry.contentType,
            ageRating = entry.ageRating,
            ratingLabel = entry.ratingLabel,
            ratingIcon = entry.ratingIcon,
            ratingAuthority = entry.ratingAuthority,
            ratingCountry = entry.ratingCountry,
            playCount = entry.playCount,
            playPosition = entry.playPosition,
            seasonNumber = entry.seasonNumber,
            seasonCount = entry.seasonCount,
            episodeOnscreen = entry.episodeOnscreen,
            episodeNumber = entry.episodeNumber,
            episodeCount = entry.episodeCount,
            partNumber = entry.partNumber,
            partCount = entry.partCount,
            title = entry.title,
            description = entry.description,
            summary = entry.summary,
            subtitle = entry.subtitle,
            owner = entry.owner,
            creator = entry.creator,
            comment = entry.comment,
            image = entry.image,
            fanartImage = entry.fanartImage,
            imagePoster = entry.imagePoster,
            imageBackdrop = entry.imageBackdrop,
            imageStill = entry.imageStill,
            copyrightYear = entry.copyrightYear,
            files = entry.files?.toImmutableList(),
            path = entry.path,
            configId = entry.configId,
            duplicate = entry.duplicate,
            state = entry.state,
            failure = entry.failure,
            subscriptionError = entry.subscriptionError,
            streamErrors = entry.streamErrors,
            dataErrors = entry.dataErrors,
            dataSizeBytes = entry.dataSizeBytes,
        ).takeUnless(ReducedDvrEntry::hasInvalidTiming)

    }
}

@ConsistentCopyVisibility
internal data class ReducedAutorecRule private constructor(
    internal val id: AutorecRuleId,
    internal val enabled: Boolean?,
    internal val maxDuration: Duration?,
    internal val minDuration: Duration?,
    internal val retentionDays: Long?,
    internal val removalDays: Long?,
    internal val daysOfWeekMask: Long?,
    internal val approximateStartMinutesSinceMidnight: Int?,
    internal val startMinutesSinceMidnight: Int?,
    internal val startWindowEndMinutesSinceMidnight: Int?,
    internal val priority: Long?,
    internal val startExtraMinutes: Long?,
    internal val stopExtraMinutes: Long?,
    internal val duplicateDetection: Long?,
    internal val maximumRecordingCount: Long?,
    internal val broadcastType: Long?,
    internal val comment: String?,
    internal val title: String?,
    internal val fullText: Boolean?,
    internal val mergeText: Boolean?,
    internal val name: String?,
    internal val directory: String?,
    internal val owner: String?,
    internal val creator: String?,
    internal val channelId: ChannelId?,
    internal val seriesLinkUri: String?,
    internal val configId: DvrConfigId?,
) {
    override fun toString(): String = "ReducedAutorecRule(<redacted>)"

    internal fun replace(rule: GatewayAutorecRule): ReducedAutorecRule = fromAdd(rule)

    internal fun toPublic(): AutorecRule = AutorecRule.create(
        id = id,
        enabled = enabled,
        maxDuration = maxDuration,
        minDuration = minDuration,
        retention = retentionDays?.toDvrRetention(),
        removal = removalDays?.toDvrRemoval(),
        daysOfWeekMask = daysOfWeekMask?.toDvrDays(),
        approximateStartMinutesSinceMidnight = approximateStartMinutesSinceMidnight?.toAutorecTime(),
        startMinutesSinceMidnight = startMinutesSinceMidnight?.toAutorecTime(),
        startWindowEndMinutesSinceMidnight = startWindowEndMinutesSinceMidnight?.toAutorecTime(),
        priority = priority?.let(DvrPriority::fromWire),
        startExtraMinutes = startExtraMinutes?.toDvrExtraDuration(),
        stopExtraMinutes = stopExtraMinutes?.toDvrExtraDuration(),
        duplicateDetection = duplicateDetection?.let(DuplicateDetection::fromWire),
        maximumRecordingCount = maximumRecordingCount,
        broadcastType = broadcastType?.let(BroadcastType::fromWire),
        comment = comment,
        title = title,
        fullText = fullText,
        mergeText = mergeText,
        name = name,
        directory = directory,
        owner = owner,
        creator = creator,
        channelId = channelId,
        seriesLinkUri = seriesLinkUri,
        configId = configId,
    )

    internal companion object {
        internal fun fromAdd(rule: GatewayAutorecRule): ReducedAutorecRule = ReducedAutorecRule(
            id = rule.id,
            enabled = rule.enabled,
            maxDuration = rule.maxDuration,
            minDuration = rule.minDuration,
            retentionDays = rule.retentionDays,
            removalDays = rule.removalDays,
            daysOfWeekMask = rule.daysOfWeekMask,
            approximateStartMinutesSinceMidnight = rule.approximateStartMinutesSinceMidnight,
            startMinutesSinceMidnight = rule.startMinutesSinceMidnight,
            startWindowEndMinutesSinceMidnight = rule.startWindowEndMinutesSinceMidnight,
            priority = rule.priority,
            startExtraMinutes = rule.startExtraMinutes,
            stopExtraMinutes = rule.stopExtraMinutes,
            duplicateDetection = rule.duplicateDetection,
            maximumRecordingCount = rule.maximumRecordingCount,
            broadcastType = rule.broadcastType,
            comment = rule.comment,
            title = rule.title,
            fullText = rule.fullText,
            mergeText = rule.mergeText,
            name = rule.name,
            directory = rule.directory,
            owner = rule.owner,
            creator = rule.creator,
            channelId = rule.channelId,
            seriesLinkUri = rule.seriesLinkUri,
            configId = rule.configId,
        )

        internal fun fromUpdate(rule: GatewayAutorecRule): ReducedAutorecRule = fromAdd(rule)
    }
}

@ConsistentCopyVisibility
internal data class ReducedTimerecRule private constructor(
    internal val id: TimerecRuleId,
    internal val enabled: Boolean?,
    internal val name: String?,
    internal val title: String?,
    internal val channelId: ChannelId?,
    internal val startMinutesSinceMidnight: Int?,
    internal val stopMinutesSinceMidnight: Int?,
    internal val daysOfWeekMask: Long?,
    internal val priority: Long?,
    internal val retentionDays: Long?,
    internal val removalDays: Long?,
    internal val directory: String?,
    internal val owner: String?,
    internal val creator: String?,
    internal val configId: DvrConfigId?,
    internal val comment: String?,
) {
    override fun toString(): String = "ReducedTimerecRule(<redacted>)"

    internal fun toPublic(): TimerecRule {
        return TimerecRule.create(
            id = id,
            enabled = enabled,
            name = name,
            title = title,
            channelId = channelId,
            startMinutesSinceMidnight = startMinutesSinceMidnight?.toDvrLocalTime(),
            stopMinutesSinceMidnight = stopMinutesSinceMidnight?.toDvrLocalTime(),
            daysOfWeekMask = daysOfWeekMask?.toDvrDays(),
            priority = priority?.let(DvrPriority::fromWire),
            retention = retentionDays?.toDvrRetention(),
            removal = removalDays?.toDvrRemoval(),
            directory = directory,
            owner = owner,
            creator = creator,
            configId = configId,
            comment = comment,
        )
    }

    internal companion object {
        internal fun fromAdd(rule: GatewayTimerecRule): ReducedTimerecRule = ReducedTimerecRule(
            id = rule.id,
            enabled = rule.enabled,
            name = rule.name,
            title = rule.title,
            channelId = rule.channelId,
            startMinutesSinceMidnight = rule.startMinutesSinceMidnight,
            stopMinutesSinceMidnight = rule.stopMinutesSinceMidnight,
            daysOfWeekMask = rule.daysOfWeekMask,
            priority = rule.priority,
            retentionDays = rule.retentionDays,
            removalDays = rule.removalDays,
            directory = rule.directory,
            owner = rule.owner,
            creator = rule.creator,
            configId = rule.configId,
            comment = rule.comment,
        )

        internal fun fromUpdate(rule: GatewayTimerecRule): ReducedTimerecRule = fromAdd(rule)
    }
}

internal class DvrReducer {
    private val entries = linkedMapOf<DvrEntryId, ReducedDvrEntry>()
    private val autorecRules = linkedMapOf<AutorecRuleId, ReducedAutorecRule>()
    private val timerecRules = linkedMapOf<TimerecRuleId, ReducedTimerecRule>()
    private var cachedSnapshot: DvrSnapshot? = null

    internal fun entry(id: DvrEntryId): ReducedDvrEntry? = entries[id]

    internal fun clear() {
        cachedSnapshot = null
        entries.clear()
        autorecRules.clear()
        timerecRules.clear()
    }

    internal fun accept(event: MetadataEvent): Boolean = when (event) {
        is MetadataEvent.DvrEntryAdded -> acceptEntryAdd(event.entry)
        is MetadataEvent.DvrEntryUpdated -> acceptEntryAdd(event.entry)
        is MetadataEvent.DvrEntryStatsUpdated -> acceptStats(event.stats)
        is MetadataEvent.DvrEntryDeleted -> {
            entries.remove(event.entryId)
            true
        }
        is MetadataEvent.AutorecRuleAdded -> {
            acceptAutorecAdd(event.rule)
            true
        }
        is MetadataEvent.AutorecRuleUpdated -> {
            acceptAutorecUpdate(event.rule)
            true
        }
        is MetadataEvent.AutorecRuleDeleted -> {
            autorecRules.remove(event.ruleId)
            true
        }
        is MetadataEvent.TimerecRuleAdded -> acceptTimerecAdd(event.rule)
        is MetadataEvent.TimerecRuleUpdated -> acceptTimerecUpdate(event.rule)
        is MetadataEvent.TimerecRuleDeleted -> {
            timerecRules.remove(event.ruleId)
            true
        }
        is MetadataEvent.ChannelAdded,
        is MetadataEvent.ChannelUpdated,
        is MetadataEvent.ChannelNowNextUpdated,
        is MetadataEvent.ChannelDeleted,
        is MetadataEvent.TagAdded,
        is MetadataEvent.TagUpdated,
        is MetadataEvent.TagDeleted,
        is MetadataEvent.EventAdded,
        is MetadataEvent.EventUpdated,
        is MetadataEvent.EventDeleted,
        is MetadataEvent.InitialSyncCompleted,
        -> false
    }.also { accepted -> if (accepted) cachedSnapshot = null }

    internal fun snapshot(): DvrSnapshot = cachedSnapshot ?: DvrSnapshot.create(
        entries = entries.values.mapNotNull(ReducedDvrEntry::toPublicOrNull),
        autorecRules = autorecRules.values.map(ReducedAutorecRule::toPublic),
        timerecRules = timerecRules.values.map(ReducedTimerecRule::toPublic),
    ).also { cachedSnapshot = it }

    private fun acceptEntryAdd(entry: GatewayDvrEntry): Boolean {
        val candidate = ReducedDvrEntry.fromAdd(entry) ?: return false
        entries[entry.id] = candidate
        return true
    }

    private fun acceptStats(stats: GatewayDvrStats): Boolean {
        // A patch cannot establish the identity's full recording metadata.
        val current = entries[stats.id] ?: return false
        entries[stats.id] = current.patch(stats)
        return true
    }

    private fun acceptAutorecAdd(rule: GatewayAutorecRule) {
        autorecRules[rule.id] = autorecRules[rule.id]?.replace(rule) ?: ReducedAutorecRule.fromAdd(rule)
    }

    private fun acceptAutorecUpdate(rule: GatewayAutorecRule) {
        autorecRules[rule.id] = ReducedAutorecRule.fromUpdate(rule)
    }

    private fun acceptTimerecAdd(rule: GatewayTimerecRule): Boolean {
        val candidate = ReducedTimerecRule.fromAdd(rule)
        timerecRules[rule.id] = candidate
        return true
    }

    private fun acceptTimerecUpdate(rule: GatewayTimerecRule): Boolean {
        val candidate = ReducedTimerecRule.fromUpdate(rule)
        timerecRules[rule.id] = candidate
        return true
    }
}

/**
 * Whether a full DVR entry is a completed recording without its file ([DvrEntryState.REMOVED]).
 *
 * HTSP sends "File missing" only for a completed entry whose file size cannot be read
 * (`src/htsp_server.c`, `htsp_build_dvrentry`). Tvheadend's web interface lists such entries
 * under "Removed" (`dvr_entry_is_finished` in `src/dvr/dvr_db.c`). The hidden `fileremoved`
 * property is not sent, and the `files` field does not tell a user delete apart from a file
 * lost outside Tvheadend, a recording that never wrote a file, or a previously-recorded mark.
 * The web interface reads cached file sizes while HTSP refreshes them, so the two can briefly
 * disagree.
 */
internal fun isRemovedRecording(failure: GatewayDvrFailure?): Boolean = failure == GatewayDvrFailure.FILE_MISSING

private fun GatewayDvrRecordingFile.toPublicOrNull(): DvrRecordingFile? {
    if (start != null && stop != null && stop < start) return null
    return DvrRecordingFile(
        fileId = fileId,
        path = path,
        start = start,
        stop = stop,
        sizeBytes = sizeBytes,
        streams = streams?.toImmutableList(),
    )
}

private fun <T> Collection<T>.toImmutableList(): List<T> =
    Collections.unmodifiableList(ArrayList(this))
