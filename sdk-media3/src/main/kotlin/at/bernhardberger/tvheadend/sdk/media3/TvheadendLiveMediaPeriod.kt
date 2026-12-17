@file:androidx.media3.common.util.UnstableApi
@file:OptIn(
    at.bernhardberger.tvheadend.sdk.playback.ExperimentalTvheadendApi::class,
    at.bernhardberger.tvheadend.sdk.playback.SubscriptionInfrastructureApi::class,
)

package at.bernhardberger.tvheadend.sdk.media3

import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.LoadingInfo
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.SampleQueue
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleTranscodingExtractorOutput
import at.bernhardberger.tvheadend.sdk.playback.ActiveSubscription
import at.bernhardberger.tvheadend.sdk.playback.MuxFrameType
import at.bernhardberger.tvheadend.sdk.playback.SkipOutcome
import at.bernhardberger.tvheadend.sdk.playback.StreamIndex
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionEvent
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionEventConsumer
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionStream
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionStreamType
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionTracks
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal class TvheadendLiveMediaPeriod(
    private val allocator: Allocator,
    private val timeshiftControls: LiveTimeshiftControlBridge.Attachment? = null,
    private val onUnsupportedStream: (SubscriptionStreamType) -> Unit,
    workerDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val callbackSchedulerFactory: () -> CoordinatorLooper = {
        HandlerCoordinatorLooper(checkNotNull(Looper.myLooper()))
    },
    private val onRelease: (TvheadendLiveMediaPeriod) -> Unit = {},
) : MediaPeriod, SubscriptionEventConsumer {
    private val lock = Any()
    private val rootJob = SupervisorJob()
    private val scope = CoroutineScope(rootJob + workerDispatcher)
    private val adapters = linkedMapOf<StreamIndex, ReaderBinding>()
    private val unsupportedStreams = mutableSetOf<StreamIndex>()
    private val excludedStreams = mutableSetOf<StreamIndex>()
    private val outputs = mutableListOf<QueueExtractorOutput>()
    private var callback: MediaPeriod.Callback? = null
    private var playbackHandler: CoordinatorLooper? = null
    private var alternativeFormatsWait: Job? = null
    private var alternativeFormatsExpired = false
    private var prepared = false
    private var preparationPosted = false
    private var subscriptionOpened = false
    private var tracksInitialized = false
    @Volatile private var released = false
    @Volatile private var interrupted = false
    private var sampleOriginUs: Long? = null
    private val preOriginEvents = ArrayDeque<SubscriptionEvent>()
    private var preOriginBytes = 0L
    @Volatile private var cleanEndOfStream = false
    @Volatile private var prepareError: IOException? = null
    // Queues filled without server timeshift; the coordinator decides how the target ends.
    @Volatile private var exhausted = false
    // Completed under the period (and source) lock; safe only because every waiter resumes on a
    // dispatching (never inline) dispatcher.
    @Volatile private var exhaustionDecision: CompletableDeferred<Boolean>? = null
    private var trackGroups = TrackGroupArray.EMPTY
    private var seekDiscontinuityPending = false
    private var finitePausedInputPending = false
    private var finitePausedVideoReady = false

    override fun prepare(callback: MediaPeriod.Callback, positionUs: Long) {
        synchronized(lock) {
            check(this.callback == null) { "Media period is already prepared" }
            this.callback = callback
            playbackHandler = callbackSchedulerFactory()
        }
        maybeFinishPreparation()
    }

    internal fun bind(subscription: ActiveSubscription) {
        synchronized(lock) {
            if (released || interrupted) return
            subscriptionOpened = true
            timeshiftControls?.bind(subscription)
            maybeFinishPreparation()
        }
    }

    internal fun terminal(subscription: ActiveSubscription?) {
        synchronized(lock) {
            if (!cleanEndOfStream) failPeriod()
            subscription?.let { timeshiftControls?.terminal(it) }
        }
    }

    internal fun interrupt() {
        synchronized(lock) {
            interrupted = true
            exhaustionDecision?.complete(false)
            outputs.forEach { it.preview = null }
            clearPreOriginEvents()
            alternativeFormatsWait?.cancel()
            timeshiftControls?.detach()
        }
    }

    override fun maybeThrowPrepareError() {
        prepareError?.let { throw it }
    }

    override fun getTrackGroups(): TrackGroupArray = synchronized(lock) { trackGroups }

    override fun selectTracks(
        selections: Array<out ExoTrackSelection?>,
        mayRetainStreamFlags: BooleanArray,
        streams: Array<SampleStream?>,
        streamResetFlags: BooleanArray,
        positionUs: Long,
    ): Long = synchronized(lock) {
        outputs.forEach { it.enabled = false }
        for (index in selections.indices) {
            val selection = selections[index]
            if (selection == null) {
                streams[index] = null
                continue
            }
            check(selection.length() == 1 && selection.getIndexInTrackGroup(0) == 0) {
                "Selected Media3 track index is unavailable"
            }
            // Media3 overrides can carry an equal group from an earlier period.
            val output = outputs.firstOrNull { it.trackGroup == selection.trackGroup }
                ?: error("Selected Media3 track is unavailable")
            output.enabled = true
            if (!mayRetainStreamFlags[index] || (streams[index] as? QueueSampleStream)?.queue !== output.queue) {
                output.preview = null
                output.queue.seekTo(positionUs, true)
                streams[index] = QueueSampleStream(output, lock, { cleanEndOfStream }, ::currentError,
                    { interrupted || released || seekDiscontinuityPending },
                    { timeUs, confirmation -> timeshiftControls?.frameRendered(timeUs, confirmation) },
                    { started -> timeshiftControls?.videoRendererStarted(started) })
                streamResetFlags[index] = true
            }
        }
        outputs.filter { !it.enabled }.forEach { it.preview = null }
        positionUs
    }

    override fun discardBuffer(positionUs: Long, toKeyframe: Boolean) {
        synchronized(lock) {
            outputs.forEach { if (it.preview == null) it.queue.discardTo(positionUs, toKeyframe, it.enabled) }
        }
    }

    override fun readDiscontinuity(): Long = synchronized(lock) {
        if (!seekDiscontinuityPending || interrupted || released || prepareError != null) return C.TIME_UNSET
        val selected = outputs.filter { it.enabled }
        val required = selected.filter {
            it.trackType == C.TRACK_TYPE_VIDEO || (!finitePausedVideoReady && it.trackType == C.TRACK_TYPE_AUDIO)
        }
            .ifEmpty { selected }
        if (required.isEmpty() || required.any { it.queue.firstTimestampUs == Long.MIN_VALUE }) return C.TIME_UNSET
        // SampleQueue reset requires a keyframe. Reader arrival alone cannot establish this point.
        val positionUs = required.minOf { it.queue.firstTimestampUs }
        seekDiscontinuityPending = false
        timeshiftControls?.playbackDiscontinuity()
        positionUs
    }

    override fun seekToUs(positionUs: Long): Long = positionUs

    override fun getAdjustedSeekPositionUs(positionUs: Long, seekParameters: SeekParameters): Long = positionUs

    override fun getBufferedPositionUs(): Long = synchronized(lock) {
        if (cleanEndOfStream) return C.TIME_END_OF_SOURCE
        val selected = outputs.filter { it.enabled }.ifEmpty { outputs }
        val audioVideo = selected.filter { output ->
            val type = MimeTypes.getTrackType(output.format?.sampleMimeType)
            type == C.TRACK_TYPE_AUDIO || type == C.TRACK_TYPE_VIDEO
        }
        val required = audioVideo.ifEmpty { selected }
        if (required.isEmpty()) return 0L
        val timestamps = required.map { it.queue.largestQueuedTimestampUs }
        if (timestamps.any { it == Long.MIN_VALUE }) return 0L
        timestamps.min()
    }

    override fun getNextLoadPositionUs(): Long = getBufferedPositionUs()

    override fun continueLoading(loadingInfo: LoadingInfo): Boolean = false

    override fun isLoading(): Boolean =
        !cleanEndOfStream && prepareError == null && !released && !interrupted && !exhausted

    override fun reevaluateBuffer(positionUs: Long): Unit = Unit

    override suspend fun accept(event: SubscriptionEvent) {
        acceptOrdered(event)
        awaitExhaustionDecision()
    }

    /**
     * Wait outside source/period locks until actor admission settles (or release interrupts it).
     * Rejected admission then fails the original consumer call, even if no next packet arrives.
     */
    internal suspend fun awaitExhaustionDecision() {
        if (exhaustionDecision?.await() == true) throw LiveSampleBufferLimitException()
    }

    internal fun acceptOrdered(event: SubscriptionEvent): Unit = synchronized(lock) {
        if (released || interrupted) return
        if (event is SubscriptionEvent.Stopped) {
            interrupt()
            return
        }
        val terminalEvent = event is SubscriptionEvent.Terminated
        try {
            try {
                if (!consumeEvent(event, terminalEvent)) return
            } finally {
                if (terminalEvent) timeshiftControls?.accept(event)
            }
            // Only an active period contributes mapping; packets must reach a supported reader.
            if (!terminalEvent) timeshiftControls?.accept(event)
            // Publish the capacity regained by an accepted skip only once accept has applied its seek.
            if (event is SubscriptionEvent.Skipped && event.outcome == SkipOutcome.ACCEPTED) updateBufferingCapacity()
        } catch (cancellation: CancellationException) {
            failPeriod()
            throw cancellation
        } catch (failure: LiveSampleBufferLimitException) {
            if (exhaust()) return
            failPeriod(SAMPLE_BUFFER_LIMIT_FAILURE)
            throw failure
        } catch (failure: Exception) {
            failPeriod()
            throw failure
        }
    }

    /**
     * Hands queues that filled without server timeshift to the coordinator for retirement.
     * Returns false when no current target accepts them, so the period fails instead.
     */
    private fun exhaust(): Boolean = synchronized(lock) {
        if (released || interrupted || prepareError != null) return false
        val decision = CompletableDeferred<Boolean>()
        val accepted = timeshiftControls?.bufferExhausted { failed ->
            if (failed) failPeriod(SAMPLE_BUFFER_LIMIT_FAILURE)
            decision.complete(failed)
        } == true
        if (!accepted) return false
        exhaustionDecision = decision
        exhausted = true
        clearPreOriginEvents()
        true
    }

    private fun consumeEvent(event: SubscriptionEvent, terminalEvent: Boolean): Boolean = synchronized(lock) {
        if (released || interrupted || prepareError != null || cleanEndOfStream || exhausted) return false
        when (event) {
            is SubscriptionEvent.Packet -> {
                val binding = adapterFor(event.streamIndex) ?: return false
                check(event.payload.size <= MAX_PACKET_BYTES) { "Media3 packet size limit reached" }
                if (sampleOriginUs == null) {
                    // Tvheadend stamps text pages from the PCR, usually ahead of audio and video.
                    // Such an early page cannot anchor the timeline; the next page replaces it.
                    if (binding.type == SubscriptionStreamType.TEXT_SUBTITLE) return false
                    val origin = event.presentationTimeUs?.takeUnless { it == C.TIME_UNSET || it == Long.MIN_VALUE }
                    if (origin == null) {
                        retainPreOriginEvent(event)
                        return false
                    }
                    sampleOriginUs = origin
                    outputs.forEach { it.queue.setSampleOffsetUs(Math.negateExact(origin)) }
                    timeshiftControls?.sampleOrigin(origin)
                    // Readers may need untimed parameter sets before the first timestamped access
                    // unit. Replay only after every queue has the same established sample offset.
                    while (preOriginEvents.isNotEmpty()) {
                        when (val retained = preOriginEvents.removeFirst()) {
                            is SubscriptionEvent.Packet -> {
                                preOriginBytes -= retained.payload.size
                                consumePacket(retained)
                            }
                            else -> currentAdapters().forEach { it.adapter.accept(retained) }
                        }
                    }
                }
                consumePacket(event)
            }
            is SubscriptionEvent.Skipped,
            is SubscriptionEvent.Dropped,
            is SubscriptionEvent.Stopped,
            is SubscriptionEvent.Terminated,
            -> {
                if (event is SubscriptionEvent.Dropped || terminalEvent) {
                    outputs.forEach { it.preview = null }
                    finitePausedInputPending = false
                }
                if (event is SubscriptionEvent.Skipped && event.outcome == SkipOutcome.ACCEPTED) {
                    outputs.forEach { it.preview = null; it.queue.reset() }
                    finitePausedInputPending =
                        timeshiftControls?.bufferingSeek != true &&
                            (timeshiftControls?.availableState() as? LiveTimeshiftState.Available)?.serverPaused == true
                    finitePausedVideoReady = false
                    clearPreOriginEvents()
                    seekDiscontinuityPending = true
                }
                if (terminalEvent) clearPreOriginEvents()
                if (sampleOriginUs == null && preOriginEvents.isNotEmpty()) {
                    // Keep discontinuity controls in their original position among retained bytes.
                    retainPreOriginEvent(event)
                } else {
                    currentAdapters().forEach { it.adapter.accept(event) }
                }
                if (terminalEvent) {
                    cleanEndOfStream = true
                    if (!prepared) failPeriod()
                }
            }
            is SubscriptionEvent.Started,
            is SubscriptionEvent.Status,
            is SubscriptionEvent.Grace,
            is SubscriptionEvent.Speed,
            is SubscriptionEvent.Timeshift,
            is SubscriptionEvent.Queue,
            is SubscriptionEvent.Signal,
            is SubscriptionEvent.Descramble,
            -> Unit
        }
        // Readers have returned: omitted outputs can now be retired without resetting a
        // SampleQueue from inside its own upstream-format callback.
        maybeFinishPreparation()
        true
    }

    private fun adapterFor(index: StreamIndex): ReaderBinding? = synchronized(lock) {
        check(adapters.isNotEmpty()) { "Subscription packet arrived before validated tracks" }
        adapters[index] ?: if (index in unsupportedStreams || index in excludedStreams) {
            null
        } else {
            error("Subscription packet referenced an unavailable stream")
        }
    }

    /** Called under the period lock, including during pre-origin replay. */
    private fun consumePacket(packet: SubscriptionEvent.Packet) {
        updateBufferingCapacity()
        val adapter = adapterFor(packet.streamIndex) ?: return
        if (finitePausedInputPending && adapter.output.enabled &&
            adapter.output.format?.sampleMimeType == MimeTypes.VIDEO_H264 && packet.frameType == MuxFrameType.I
        ) {
            val index = adapter.output.queue.writeIndex
            val finiteIdr = adapter.adapter.acceptFiniteIdr(packet)
            val endIndex = adapter.output.queue.writeIndex
            if (finiteIdr && endIndex > index) {
                finitePausedInputPending = false
                adapter.output.preview = FinitePreview(index, endIndex)
                finitePausedVideoReady = true
            }
        } else {
            adapter.adapter.accept(packet)
        }
        updateBufferingCapacity()
    }

    private fun retainPreOriginEvent(event: SubscriptionEvent) {
        val bytes = (event as? SubscriptionEvent.Packet)?.payload?.size?.toLong() ?: 0L
        check(preOriginEvents.size < MAX_PRE_ORIGIN_EVENTS && bytes <= MAX_PRE_ORIGIN_BYTES - preOriginBytes) {
            "Media3 timestamp prefix limit reached"
        }
        preOriginEvents.addLast(event)
        preOriginBytes += bytes
    }

    private fun clearPreOriginEvents() {
        preOriginEvents.clear()
        preOriginBytes = 0L
    }

    private fun currentAdapters(): List<ReaderBinding> = synchronized(lock) {
        check(adapters.isNotEmpty()) { "Subscription packet arrived before validated tracks" }
        adapters.values.toList()
    }

    override fun tracksReady(tracks: SubscriptionTracks) {
        synchronized(lock) {
            if (released || interrupted) return
            check(adapters.isEmpty()) { "Media3 tracks are already initialized" }
            var nextTrackId = 0
            tracks.streams.forEach { stream ->
                when (val result = createElementaryStreamReader(stream)) {
                    is ReaderResult.Supported -> {
                        val output = QueueExtractorOutput(allocator, stream)
                        val subtitleOutput = if (stream.type == SubscriptionStreamType.DVB_SUBTITLE) {
                            SubtitleTranscodingExtractorOutput(output, DefaultSubtitleParserFactory())
                        } else {
                            null
                        }
                        outputs += output
                        adapters[stream.index] = ReaderBinding(
                            SubscriptionElementaryStreamAdapter(
                                reader = result.reader,
                                output = subtitleOutput ?: output,
                                firstTrackId = nextTrackId,
                                onDiscontinuity = subtitleOutput?.let { it::resetSubtitleParsers },
                            ),
                            output,
                            stream.type,
                        )
                        nextTrackId += 1
                    }
                    ReaderResult.Unsupported -> {
                        unsupportedStreams += stream.index
                        onUnsupportedStream(stream.type)
                    }
                }
            }
            // Text pages never anchor the timeline, so they cannot carry a period on their own.
            check(adapters.values.any { it.type != SubscriptionStreamType.TEXT_SUBTITLE }) {
                "Subscription contains no supported Media3 streams"
            }
            tracksInitialized = true
            timeshiftControls?.tracksReady(tracks)
        }
        maybeFinishPreparation()
    }

    internal fun release() {
        synchronized(lock) {
            if (released) return
            released = true
            exhaustionDecision?.complete(false)
            outputs.forEach { it.preview = null }
            clearPreOriginEvents()
            alternativeFormatsWait?.cancel()
            outputs.forEach { it.queue.release() }
        }
        timeshiftControls?.detach()
        scope.cancel()
        onRelease(this)
    }

    private fun updateBufferingCapacity() {
        timeshiftControls?.bufferingCapacityAvailable = allocator.totalBytesAllocated < MAX_ALLOCATED_BYTES / 2 &&
            outputs.all { it.queue.writeIndex - it.queue.readIndex < MAX_BUFFERED_SAMPLES / 2 }
        timeshiftControls?.bufferingCapacitySeek = timeshiftControls?.currentSeek()
    }

    private fun maybeFinishPreparation() {
        val completion = synchronized(lock) {
            if (
                released || interrupted || callback == null || prepared || preparationPosted || !subscriptionOpened || !tracksInitialized ||
                !hasRequiredFormats() || prepareError != null
            ) {
                null
            } else if (outputs.any { it.format == null } && !alternativeFormatsExpired) {
                // Healthy language/codec alternatives can initialize after the first A/V pair.
                // Bound discovery without adding delay once every supported format is known.
                if (alternativeFormatsWait == null) {
                    alternativeFormatsWait = scope.launch {
                        delay(1.seconds)
                        synchronized(lock) {
                            alternativeFormatsExpired = true
                            maybeFinishPreparation()
                        }
                    }
                }
                null
            } else {
                if (!alternativeFormatsExpired) alternativeFormatsWait?.cancel()
                alternativeFormatsWait = null
                preparationPosted = true
                val excluded = adapters.filterValues { it.output.format == null }
                excluded.forEach { (index, binding) ->
                    excludedStreams += index
                    adapters.remove(index)
                    outputs.remove(binding.output)
                    binding.output.queue.release()
                }
                outputs.forEach { it.freezeFormat() }
                trackGroups = TrackGroupArray(*outputs.map { checkNotNull(it.trackGroup) }.toTypedArray())
                callback
            }
        }
        completion?.let { periodCallback ->
            val posted = playbackHandler?.post {
                val deliver = synchronized(lock) {
                    if (released || interrupted || prepareError != null || !subscriptionOpened) {
                        preparationPosted = false
                        false
                    } else {
                        prepared = true
                        true
                    }
                }
                if (deliver) periodCallback.onPrepared(this)
            }
            if (posted != true) failPeriod()
        }
    }

    private fun hasRequiredFormats(): Boolean {
        if (outputs.none { it.format != null }) return false
        return listOf(C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_VIDEO).all { type ->
            outputs.none { it.trackType == type } || outputs.any { it.trackType == type && it.format != null }
        }
    }

    private fun failPeriod(message: String = "Live subscription preparation failed") {
        synchronized(lock) {
            outputs.forEach { it.preview = null }
            clearPreOriginEvents()
            if (!released && prepareError == null) prepareError = IOException(message)
        }
    }

    private fun currentError(): IOException? = prepareError

    private class ReaderBinding(
        val adapter: SubscriptionElementaryStreamAdapter,
        val output: QueueExtractorOutput,
        val type: SubscriptionStreamType,
    )

    private companion object {
        const val MAX_PRE_ORIGIN_EVENTS = 256
        const val MAX_PRE_ORIGIN_BYTES = 4L * 1024L * 1024L
        const val MAX_PACKET_BYTES = 1024 * 1024
        const val SAMPLE_BUFFER_LIMIT_FAILURE = "Live sample buffer limit reached"
    }
}

private const val MAX_ALLOCATED_BYTES = 64 * 1024 * 1024
private const val MAX_BUFFERED_SAMPLES = 4_096

/** The bounded queues are full; the period decides whether that ends or fails the live target. */
private class LiveSampleBufferLimitException : IllegalStateException("Media3 sample buffer limit reached")

private class QueueExtractorOutput(
    private val allocator: Allocator,
    stream: SubscriptionStream,
) : ExtractorOutput {
    internal val queue: SampleQueue = SampleQueue.createWithoutDrm(allocator)
    internal var preview: FinitePreview? = null
    internal var format: Format? = null
        private set
    internal var trackGroup: TrackGroup? = null
        private set
    internal var enabled: Boolean = false
    internal var trackType: Int = C.TRACK_TYPE_UNKNOWN
        private set
    private var formatFrozen = false
    private val boundedOutput = object : TrackOutput by queue {
        // Set these after subtitle transcoding so both the track group and samples see them.
        override fun format(format: Format) {
            val caption = when (stream.type) {
                SubscriptionStreamType.DVB_SUBTITLE -> stream.subtitlingType in 0x20L..0x25L
                SubscriptionStreamType.TEXT_SUBTITLE -> stream.teletextType == 5L
                else -> false
            }
            val page = stream.teletextPage?.takeIf { stream.type == SubscriptionStreamType.TEXT_SUBTITLE && it in 100..899 }
            if (!caption && page == null) return queue.format(format)
            val builder = format.buildUpon()
            if (caption) builder.setRoleFlags(format.roleFlags or C.ROLE_FLAG_CAPTION)
            if (page != null) builder.setLabel(page.toString())
            queue.format(builder.build())
        }

        private fun checkBytes(length: Int) {
            val block = allocator.individualAllocationLength.toLong()
            val reservation = (length.toLong() + block - 1) / block * block
            if (allocator.totalBytesAllocated.toLong() + reservation > MAX_ALLOCATED_BYTES) {
                throw LiveSampleBufferLimitException()
            }
        }

        override fun sampleData(data: androidx.media3.common.util.ParsableByteArray, length: Int) =
            sampleData(data, length, TrackOutput.SAMPLE_DATA_PART_MAIN)

        override fun sampleData(data: androidx.media3.common.util.ParsableByteArray, length: Int, sampleDataPart: Int) {
            checkBytes(length)
            queue.sampleData(data, length, sampleDataPart)
        }

        override fun sampleData(input: androidx.media3.common.DataReader, length: Int, allowEndOfInput: Boolean): Int =
            sampleData(input, length, allowEndOfInput, TrackOutput.SAMPLE_DATA_PART_MAIN)

        override fun sampleData(input: androidx.media3.common.DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
            checkBytes(length)
            return queue.sampleData(input, length, allowEndOfInput, sampleDataPart)
        }

        override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
            if (queue.writeIndex - queue.readIndex >= MAX_BUFFERED_SAMPLES) throw LiveSampleBufferLimitException()
            queue.sampleMetadata(timeUs, flags, size, offset, cryptoData)
        }
    }

    init {
        queue.setUpstreamFormatChangeListener { newFormat ->
            if (!formatFrozen) {
                format = newFormat
                if (trackGroup == null) trackGroup = TrackGroup(newFormat)
            }
        }
    }

    internal fun freezeFormat() {
        formatFrozen = true
    }

    override fun track(id: Int, type: Int): TrackOutput {
        trackType = type
        return boundedOutput
    }
    override fun endTracks(): Unit = Unit
    override fun seekMap(seekMap: SeekMap): Unit = Unit
}

private class FinitePreview(val index: Int, val endIndex: Int) {
    var queued = false
}

private class QueueSampleStream(
    private val output: QueueExtractorOutput,
    private val lock: Any,
    private val loadingFinished: () -> Boolean,
    private val sourceError: () -> IOException?,
    private val invalidated: () -> Boolean,
    private val onFrameRendered: (Long, PausedSeekConfirmation) -> Unit,
    private val onRendererStarted: (Boolean) -> Unit,
) : SampleStream, FinitePreviewSampleStream {
    val queue: SampleQueue get() = output.queue
    private var readPreview: FinitePreview? = null

    override fun outputAllowed(): Boolean = synchronized(lock) {
        !invalidated() && output.enabled && sourceError() == null
    }

    override fun inputQueued(): Unit = synchronized(lock) {
        readPreview?.takeIf { it === output.preview }?.queued = true
        readPreview = null
    }

    override fun frameRendered(presentationTimeUs: Long, confirmation: PausedSeekConfirmation): Unit =
        synchronized(lock) {
            if (output.trackType == C.TRACK_TYPE_VIDEO && outputAllowed()) onFrameRendered(presentationTimeUs, confirmation)
        }

    override fun rendererStarted(started: Boolean): Unit = synchronized(lock) {
        if (output.trackType == C.TRACK_TYPE_VIDEO) onRendererStarted(started)
    }

    override fun keepQueuedPreview(): Unit = synchronized(lock) {
        if (!invalidated() && output.preview?.queued == true) output.preview = null
    }

    override fun drainAndRewind(): Boolean = synchronized(lock) {
        val preview = output.preview ?: return false
        if (invalidated() || !preview.queued) return false
        output.preview = null
        check(queue.seekTo(preview.index)) { "Finite preview sample is unavailable" }
        true
    }
    override fun isReady(): Boolean = synchronized(lock) { !invalidated() && queue.isReady(loadingFinished()) }
    override fun maybeThrowError(): Unit = synchronized(lock) {
        sourceError()?.let { throw it }
        queue.maybeThrowError()
    }
    override fun readData(holder: FormatHolder, buffer: androidx.media3.decoder.DecoderInputBuffer, readFlags: Int): Int =
        synchronized(lock) {
            if (invalidated()) C.RESULT_NOTHING_READ else {
                val index = queue.readIndex
                queue.read(holder, buffer, readFlags, loadingFinished()).also { result ->
                    if (result == C.RESULT_BUFFER_READ && queue.readIndex > index) {
                        readPreview = output.preview?.takeIf { it.endIndex == queue.readIndex }
                    }
                }
            }
        }

    override fun skipData(positionUs: Long): Int =
        synchronized(lock) {
            if (invalidated()) 0 else queue.getSkipCount(positionUs, loadingFinished()).also(queue::skip)
        }
}
