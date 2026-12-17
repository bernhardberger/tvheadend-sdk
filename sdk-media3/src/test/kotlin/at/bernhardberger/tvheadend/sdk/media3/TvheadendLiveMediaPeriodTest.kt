@file:androidx.media3.common.util.UnstableApi
@file:OptIn(
    at.bernhardberger.tvheadend.sdk.playback.ExperimentalTvheadendApi::class,
    at.bernhardberger.tvheadend.sdk.playback.SubscriptionInfrastructureApi::class,
    kotlinx.coroutines.ExperimentalCoroutinesApi::class,
)

package at.bernhardberger.tvheadend.sdk.media3

import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.LoadingInfo
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.trackselection.FixedTrackSelection
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.exoplayer.upstream.Allocator
import at.bernhardberger.tvheadend.sdk.playback.ActiveSubscription
import at.bernhardberger.tvheadend.sdk.playback.MuxFrameType
import at.bernhardberger.tvheadend.sdk.playback.SkipOutcome
import at.bernhardberger.tvheadend.sdk.playback.StreamIndex
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionBinary
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionChannelId
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionCondition
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionConfirmation
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionEvent
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionEventConsumer
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionOpenResult
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionOperationResult
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionOptions
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionSeekInvalidation
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionSeekResult
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionSeekTarget
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionState
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionStream
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionStreamType
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionTerminalReason
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionTermination
import at.bernhardberger.tvheadend.sdk.playback.SubscriptionTracks
import at.bernhardberger.tvheadend.sdk.playback.createSubscriptionManager
import at.bernhardberger.tvheadend.sdk.testing.ScriptedSubscriptionConnection
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

internal class TvheadendLiveMediaPeriodTest {
    @Test
    fun `paused buffering reserves sample-count headroom before the hard cap`() = runTest {
        val bridge = LiveTimeshiftControlBridge(PlaybackTargetToken()) {}
        val attachment = bridge.newAttachment()
        val harness = PeriodHarness(this, attachment)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO)
            repeat(2_047) { harness.audio() }
            assertTrue(attachment.bufferingCapacityAvailable)
            harness.audio()
            assertFalse(attachment.bufferingCapacityAvailable)
            harness.period.maybeThrowPrepareError()
            val seek = TimeshiftSeekToken(attachment)
            attachment.pendingSeeks.add(LiveTimeshiftControlBridge.SeekAttempt(seek))
            harness.seek(0.seconds)
            assertTrue(attachment.bufferingCapacityAvailable)
            // Capacity is attributed to the seek just applied, before any post-seek packet arrives.
            assertSame(seek, attachment.bufferingCapacitySeek)
        } finally {
            harness.close()
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["idr", "multiple"])
    fun `paused finite video releases discontinuity without audio and drains only after last sample`(shape: String) = runTest {
        val bridge = LiveTimeshiftControlBridge(PlaybackTargetToken()) {}
        val harness = PeriodHarness(this, bridge.newAttachment())
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.H264)
            harness.audio()
            val idr = checkNotNull(javaClass.getResourceAsStream("/synthetic-idr.h264")).use { it.readBytes() }
            harness.packet(1, PeriodCountingBinary(idr + idr))
            harness.looper.runAll()
            val streams = arrayOfNulls<SampleStream>(2)
            harness.period.selectTracks(
                Array(2) { FixedTrackSelection(harness.period.trackGroups[it], 0) },
                BooleanArray(2), streams, BooleanArray(2), 0,
            )
            val video = requireNotNull(streams[1])
            val preview = video as FinitePreviewSampleStream
            harness.connection.emit(SubscriptionEvent.Timeshift(0, 0, 0, 120_000_000, 0))
            runCurrent()
            harness.seek(0.seconds)
            // A candidate with no sample must not spend the opportunity for the following input.
            harness.packet(1, PeriodCountingBinary(byteArrayOf()))
            assertEquals(C.TIME_UNSET, harness.period.readDiscontinuity())
            val frame = when (shape) {
                "multiple" -> idr + idr
                else -> idr
            }
            harness.packet(1, PeriodCountingBinary(frame))
            assertTrue(harness.period.readDiscontinuity() != C.TIME_UNSET)
            val holder = FormatHolder()
            val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
            assertEquals(C.RESULT_FORMAT_READ, video.readData(holder, buffer, 0))
            val original = mutableListOf<Triple<ByteArray, Long, Boolean>>()
            val peek = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
            assertFalse(preview.drainAndRewind())
            while (true) {
                buffer.clear()
                val result = video.readData(holder, buffer, 0)
                assertEquals(C.RESULT_BUFFER_READ, result)
                assertFalse(buffer.isEndOfStream)
                buffer.flip()
                original += Triple(ByteArray(checkNotNull(buffer.data).remaining()).also {
                    checkNotNull(buffer.data).get(it)
                }, buffer.timeUs, buffer.isKeyFrame)
                assertTrue(original.size <= 8)
                assertFalse(preview.drainAndRewind())
                preview.inputQueued()
                peek.clear()
                val more = video.readData(holder, peek, SampleStream.FLAG_PEEK) == C.RESULT_BUFFER_READ
                assertEquals(!more, preview.drainAndRewind())
                if (!more) break
            }
            assertTrue(original.size >= if (shape == "multiple") 2 else 1)
            assertFalse(preview.drainAndRewind())
            original.forEach { (bytes, time, keyframe) ->
                buffer.clear()
                assertEquals(C.RESULT_BUFFER_READ, video.readData(holder, buffer, 0))
                buffer.flip()
                assertArrayEquals(bytes, ByteArray(checkNotNull(buffer.data).remaining()).also {
                    checkNotNull(buffer.data).get(it)
                })
                assertEquals(time, buffer.timeUs)
                assertEquals(keyframe, buffer.isKeyFrame)
            }
        } finally {
            harness.close()
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["replay", "second-seek", "interrupt", "release", "deselect"])
    fun `finite IDR retains exact sample once and fences stale queue callbacks`(boundary: String) = runTest {
        val bridge = LiveTimeshiftControlBridge(PlaybackTargetToken()) {}
        val harness = PeriodHarness(this, bridge.newAttachment())
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.H264)
            harness.audio()
            harness.video()
            harness.looper.runAll()
            val stream = harness.select(1)
            val preview = stream as FinitePreviewSampleStream
            harness.connection.emit(SubscriptionEvent.Timeshift(0, 0, 0, 120_000_000, 0))
            runCurrent()
            harness.seek(0.seconds)
            assertFalse(preview.outputAllowed())
            harness.video()
            assertTrue(harness.period.readDiscontinuity() != C.TIME_UNSET)
            val holder = FormatHolder()
            val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
            assertEquals(C.RESULT_FORMAT_READ, stream.readData(holder, buffer, 0))
            assertEquals(C.RESULT_BUFFER_READ, stream.readData(holder, buffer, 0))
            buffer.flip()
            val original = ByteArray(checkNotNull(buffer.data).remaining()).also { checkNotNull(buffer.data).get(it) }
            val time = buffer.timeUs
            assertFalse(preview.drainAndRewind())
            harness.period.discardBuffer(Long.MAX_VALUE, true)
            when (boundary) {
                "second-seek" -> harness.seek(120.seconds)
                "interrupt" -> harness.period.interrupt()
                "release" -> harness.period.release()
                "deselect" -> harness.period.selectTracks(arrayOfNulls<ExoTrackSelection>(1), booleanArrayOf(false),
                    arrayOf<SampleStream?>(stream), booleanArrayOf(false), 0)
            }
            preview.inputQueued()
            assertEquals(boundary == "replay", preview.drainAndRewind())
            assertFalse(preview.drainAndRewind())
            if (boundary == "replay") {
                buffer.clear()
                assertEquals(C.RESULT_BUFFER_READ, stream.readData(holder, buffer, 0))
                buffer.flip()
                val replay = ByteArray(checkNotNull(buffer.data).remaining()).also { checkNotNull(buffer.data).get(it) }
                assertArrayEquals(original, replay)
                assertEquals(time, buffer.timeUs)
                assertTrue(buffer.isKeyFrame)
                preview.inputQueued()
                assertFalse(preview.drainAndRewind())
            } else {
                assertFalse(preview.outputAllowed())
            }
        } finally {
            harness.close()
        }
    }

    @Test
    fun `tunnelled decoder keeps a queued finite IDR without a rewind`() = runTest {
        val bridge = LiveTimeshiftControlBridge(PlaybackTargetToken()) {}
        val harness = PeriodHarness(this, bridge.newAttachment())
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.H264)
            harness.audio()
            harness.video()
            harness.looper.runAll()
            val stream = harness.select(1)
            val preview = stream as FinitePreviewSampleStream
            harness.connection.emit(SubscriptionEvent.Timeshift(0, 0, 0, 120_000_000, 0))
            runCurrent()
            harness.seek(0.seconds)
            harness.video()
            assertTrue(harness.period.readDiscontinuity() != C.TIME_UNSET)
            val holder = FormatHolder()
            val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
            assertEquals(C.RESULT_FORMAT_READ, stream.readData(holder, buffer, 0))
            assertEquals(C.RESULT_BUFFER_READ, stream.readData(holder, buffer, 0))
            preview.keepQueuedPreview()
            preview.inputQueued()
            preview.keepQueuedPreview()
            assertFalse(preview.drainAndRewind())
            harness.period.discardBuffer(Long.MAX_VALUE, true)
            buffer.clear()
            assertEquals(C.RESULT_NOTHING_READ, stream.readData(holder, buffer, 0))
            assertTrue(preview.outputAllowed())
        } finally {
            harness.close()
        }
    }

    @Test
    fun `frame reported before the seek discontinuity is read cannot render the new seek`() = runTest {
        val bridge = LiveTimeshiftControlBridge(PlaybackTargetToken()) {}
        val attachment = bridge.newAttachment()
        val harness = PeriodHarness(this, attachment)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.H264)
            harness.audio()
            harness.video()
            harness.looper.runAll()
            val stream = harness.select(1) as FinitePreviewSampleStream
            harness.connection.emit(SubscriptionEvent.Timeshift(0, 0, 0, 120_000_000, 0))
            runCurrent()
            val seek = TimeshiftSeekToken(attachment)
            attachment.pendingSeeks.add(LiveTimeshiftControlBridge.SeekAttempt(seek))
            attachment.bufferingSeek = true
            harness.seek(0.seconds)
            // Outside finite paused input, the reader emits an access unit once the next one starts.
            harness.video()
            harness.video()

            // Both packets carry one timestamp, so the queued sample is also the resume position.
            val resumedUs = harness.period.bufferedPositionUs

            // Before the discontinuity is read, even a post-seek timestamp, such as a tunnel render or
            // a key frame handed to the codec, carries no seek.
            stream.frameRendered(resumedUs, PausedSeekConfirmation.FRAME_RENDERED)
            assertNull(attachment.renderedSeek)

            assertEquals(resumedUs, harness.period.readDiscontinuity())
            stream.frameRendered(resumedUs, PausedSeekConfirmation.FRAME_RENDERED)
            assertSame(seek, attachment.renderedSeek)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `started video renderer withdraws the paused seek confirmation of its stream`() = runTest {
        val bridge = LiveTimeshiftControlBridge(PlaybackTargetToken()) {}
        val attachment = bridge.newAttachment()
        val harness = PeriodHarness(this, attachment)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.H264)
            harness.audio()
            harness.video()
            harness.looper.runAll()
            val stream = harness.select(1) as FinitePreviewSampleStream
            harness.connection.emit(SubscriptionEvent.Timeshift(0, 0, 0, 120_000_000, 0))
            runCurrent()
            val seek = TimeshiftSeekToken(attachment)
            attachment.pendingSeeks.add(LiveTimeshiftControlBridge.SeekAttempt(seek))
            attachment.bufferingSeek = true
            harness.seek(0.seconds)
            harness.video()
            harness.video()
            val resumedUs = harness.period.bufferedPositionUs
            assertEquals(resumedUs, harness.period.readDiscontinuity())
            stream.frameRendered(resumedUs, PausedSeekConfirmation.FRAME_RENDERED)
            attachment.bufferingSeek = false
            val sink = MutableStateFlow<PausedSeekConfirmation?>(null)
            assertTrue(attachment.publishConfirmation(seek, sink))
            assertSame(PausedSeekConfirmation.FRAME_RENDERED, sink.value)

            stream.rendererStarted(true)
            assertNull(sink.value)
            assertFalse(attachment.publishConfirmation(seek, sink))
            assertNull(sink.value)

            stream.rendererStarted(false)
            assertTrue(attachment.publishConfirmation(seek, sink))
            harness.period.interrupt()
            assertNull(sink.value, "A detached period withdraws its confirmation")
            assertFalse(attachment.publishConfirmation(seek, sink))
        } finally {
            harness.close()
        }
    }

    @ParameterizedTest
    @ValueSource(longs = [0, 120])
    fun `accepted edge seek discards old queues and waits for complete new samples`(edge: Long) = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO)
            harness.audio()
            harness.looper.runAll()
            val stream = harness.select(0)
            val holder = FormatHolder()
            val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
            assertTrue(stream.isReady)
            harness.seek(edge.seconds)
            assertFalse(stream.isReady)
            assertEquals(C.RESULT_NOTHING_READ, stream.readData(holder, buffer, 0))
            assertEquals(0, stream.skipData(Long.MAX_VALUE))
            assertEquals(C.TIME_UNSET, harness.period.readDiscontinuity())
            // A timestamp anchor with no elementary sample cannot settle the seek.
            harness.packet(0, PeriodCountingBinary(byteArrayOf()), edge * 1_000_000)
            assertEquals(C.TIME_UNSET, harness.period.readDiscontinuity())
            harness.packet(0, PeriodCountingBinary(fixture("mpeg-audio.bin")), edge * 1_000_000 + 40_000)
            assertFalse(stream.isReady)
            val resumed = harness.period.readDiscontinuity()
            assertTrue(resumed >= 40_000, "Discontinuity uses the new rebased period coordinate")
            assertEquals(C.TIME_UNSET, harness.period.readDiscontinuity())
            assertEquals(C.RESULT_FORMAT_READ, stream.readData(holder, buffer, 0))
            assertEquals(C.RESULT_BUFFER_READ, stream.readData(holder, buffer, 0))
            assertEquals(resumed, buffer.timeUs)
            assertTrue(buffer.isKeyFrame)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `equal fresh group retains only its current queue and supports deselection`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.AAC)
            harness.audio()
            harness.packet(1, PeriodCountingBinary(fixture("aac-adts.bin")))
            harness.looper.runAll()
            val group = harness.period.trackGroups[0]
            val fresh = TrackGroup(group.id, group.getFormat(0).buildUpon().build())
            assertEquals(group, fresh)
            assertNotSame(group, fresh)
            val streams = arrayOf<SampleStream?>(harness.select(0))
            val original = streams[0]
            val reset = booleanArrayOf(false)
            harness.period.selectTracks(arrayOf(FixedTrackSelection(fresh, 0)), booleanArrayOf(true), streams, reset, 0)
            assertSame(original, streams[0])
            assertFalse(reset[0])
            harness.period.selectTracks(
                arrayOf(FixedTrackSelection(harness.period.trackGroups[1], 0)), booleanArrayOf(true), streams, reset, 0,
            )
            assertNotSame(original, streams[0])
            assertTrue(reset[0])
            val holder = FormatHolder()
            assertEquals(C.RESULT_FORMAT_READ, checkNotNull(streams[0]).readData(
                holder, DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL), 0,
            ))
            assertEquals(MimeTypes.AUDIO_AAC, holder.format?.sampleMimeType)
            reset[0] = false
            harness.period.selectTracks(arrayOfNulls<ExoTrackSelection>(1), booleanArrayOf(true), streams, reset, 0)
            assertNull(streams[0])
            assertFalse(reset[0])
            harness.period.selectTracks(arrayOf(FixedTrackSelection(fresh, 0)), booleanArrayOf(false), streams, reset, 0)
            assertTrue(reset[0])
            harness.period.interrupt()
            assertFalse(checkNotNull(streams[0]).isReady)
            assertEquals(C.RESULT_NOTHING_READ, checkNotNull(streams[0]).readData(
                holder, DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL), 0,
            ))
        } finally {
            harness.close()
        }
    }

    @Test
    fun `unavailable group and invalid single track indices are rejected`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO)
            harness.audio()
            harness.looper.runAll()
            val group = harness.period.trackGroups[0]
            val valid = FixedTrackSelection(group, 0)
            val invalidSelections = listOf(
                FixedTrackSelection(TrackGroup("unavailable", group.getFormat(0)), 0),
                object : ExoTrackSelection by valid { override fun getIndexInTrackGroup(index: Int): Int = 1 },
                object : ExoTrackSelection by valid { override fun getIndexInTrackGroup(index: Int): Int = -1 },
                object : ExoTrackSelection by valid { override fun length(): Int = 2 },
            )
            invalidSelections.forEach { selection ->
                assertThrows(IllegalStateException::class.java) {
                    harness.period.selectTracks(arrayOf(selection), booleanArrayOf(false),
                        arrayOfNulls<SampleStream>(1), booleanArrayOf(false), 0)
                }
            }
            harness.select(0).maybeThrowError()
        } finally {
            harness.close()
        }
    }

    companion object {
        @BeforeAll
        @JvmStatic
        fun enableStrictMedia3BoundsChecks() {
            ParsableByteArray.setShouldEnforceLimitOnLegacyMethods(true)
        }
    }

    @Test
    fun `primary audio video prepares without silent alternative audio and freezes groups`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.H264, SubscriptionStreamType.AAC)
            harness.audio()
            harness.video()
            harness.looper.runAll()
            assertEquals(0, harness.preparations)
            advanceTimeBy(999.milliseconds)
            runCurrent()
            harness.looper.runAll()
            assertEquals(0, harness.preparations)
            advanceTimeBy(1.milliseconds)
            runCurrent()
            harness.looper.runAll()
            assertEquals(1, harness.preparations)
            val groups = harness.period.trackGroups
            assertEquals(2, groups.length)
            assertEquals(MimeTypes.AUDIO_MPEG_L2, groups[0].getFormat(0).sampleMimeType)
            assertEquals(MimeTypes.VIDEO_H264, groups[1].getFormat(0).sampleMimeType)
            assertEquals(720, groups[1].getFormat(0).width)
            assertEquals(576, groups[1].getFormat(0).height)
            val allocated = harness.allocator.totalBytesAllocated
            val late = PeriodCountingBinary(fixture("aac-adts.bin"))
            repeat(100) { harness.packet(2, late) }
            assertEquals(0, late.copies)
            assertEquals(allocated, harness.allocator.totalBytesAllocated)
            assertSame(groups, harness.period.trackGroups)
            assertSame(groups[0], harness.period.trackGroups[0])
            assertSame(groups[1], harness.period.trackGroups[1])
            assertEquals(1, harness.preparations)
            harness.period.maybeThrowPrepareError()
            val audio = harness.select(0)
            val holder = FormatHolder()
            val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
            assertEquals(C.RESULT_FORMAT_READ, audio.readData(holder, buffer, 0))
            assertEquals(MimeTypes.AUDIO_MPEG_L2, holder.format?.sampleMimeType)
            assertEquals(C.RESULT_BUFFER_READ, audio.readData(holder, buffer, 0))
            assertEquals(576, buffer.data?.position())
            val sample = ByteArray(576)
            checkNotNull(buffer.data).flip()
            checkNotNull(buffer.data).get(sample)
            assertArrayEquals(fixture("mpeg-audio.bin"), sample)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `healthy interleaved audio alternatives remain selectable without waiting for deadline`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.MPEG2_AUDIO)
            harness.audio()
            harness.looper.runAll()
            assertEquals(0, harness.preparations)
            advanceTimeBy(100.milliseconds)
            harness.packet(1, PeriodCountingBinary(fixture("mpeg-audio.bin")))
            harness.looper.runAll()
            assertEquals(1, harness.preparations)
            assertEquals(2, harness.period.trackGroups.length)
            advanceTimeBy(1.seconds)
            runCurrent()
            harness.looper.runAll()
            assertEquals(1, harness.preparations)
            val audio = harness.select(1)
            assertEquals(
                C.RESULT_FORMAT_READ,
                audio.readData(FormatHolder(), DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL), 0),
            )
        } finally {
            harness.close()
        }
    }

    @Test
    fun `live audio track groups and sample formats carry audio_type role flags`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(
                SubscriptionStreamType.MPEG2_AUDIO,
                SubscriptionStreamType.MPEG2_AUDIO,
                SubscriptionStreamType.MPEG2_AUDIO,
                audioTypes = listOf(null, 3L, 3L),
                describe = { if (index == StreamIndex(2)) copy(receiverMix = true) else this },
            )
            harness.audio()
            harness.packet(1, PeriodCountingBinary(fixture("mpeg-audio.bin")))
            harness.packet(2, PeriodCountingBinary(fixture("mpeg-audio.bin")))
            harness.looper.runAll()
            assertEquals(1, harness.preparations)
            assertEquals(2, harness.period.trackGroups.length)
            assertEquals(0, harness.period.trackGroups[0].getFormat(0).roleFlags)
            assertEquals(C.ROLE_FLAG_DESCRIBES_VIDEO, harness.period.trackGroups[1].getFormat(0).roleFlags)
            val holder = FormatHolder()
            assertEquals(
                C.RESULT_FORMAT_READ,
                harness.select(1).readData(holder, DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL), 0),
            )
            assertEquals(C.ROLE_FLAG_DESCRIBES_VIDEO, holder.format?.roleFlags)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `healthy alternative audio arriving after primary audio video is retained`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.H264, SubscriptionStreamType.AAC)
            harness.audio()
            harness.video()
            harness.packet(2, PeriodCountingBinary(fixture("aac-adts.bin")))
            harness.looper.runAll()
            assertEquals(1, harness.preparations)
            assertEquals(3, harness.period.trackGroups.length)
            assertEquals(MimeTypes.AUDIO_AAC, harness.period.trackGroups[2].getFormat(0).sampleMimeType)
        } finally {
            harness.close()
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `release and terminal state fence pending alternative discovery`(terminal: Boolean) = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.MPEG2_AUDIO)
            harness.audio()
            if (terminal) {
                harness.connection.emit(SubscriptionEvent.Terminated(SubscriptionTermination.LOCAL_RETIREMENT))
                runCurrent()
            } else {
                harness.period.release()
            }
            advanceTimeBy(1.seconds)
            runCurrent()
            harness.looper.runAll()
            assertEquals(0, harness.preparations)
            assertFalse(harness.period.isLoading)
            if (terminal) assertThrows(IOException::class.java) { harness.period.maybeThrowPrepareError() }
        } finally {
            harness.close()
        }
    }

    @Test
    fun `earlier audio cannot bypass advertised video`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.H264)
            harness.audio()
            harness.looper.runAll()
            assertEquals(0, harness.preparations)
            assertTrue(harness.period.isLoading)
            harness.video()
            harness.looper.runAll()
            assertEquals(1, harness.preparations)
            assertEquals(2, harness.period.trackGroups.length)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `subtitle and video cannot bypass supported but silent audio category`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.H264, SubscriptionStreamType.DVB_SUBTITLE)
            harness.looper.runAll()
            assertEquals(0, harness.preparations)
            harness.video()
            harness.looper.runAll()
            assertEquals(0, harness.preparations)
            assertTrue(harness.period.isLoading)
            harness.audio()
            harness.looper.runAll()
            assertEquals(1, harness.preparations)
            assertEquals(3, harness.period.trackGroups.length)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `text subtitle track is prepared before its first page and queues pages at their presentation time`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(
                SubscriptionStreamType.MPEG2_AUDIO,
                SubscriptionStreamType.H264,
                SubscriptionStreamType.TEXT_SUBTITLE,
                languages = listOf(null, null, "ger"),
                describe = { if (type == SubscriptionStreamType.TEXT_SUBTITLE) copy(teletextPage = 888, teletextType = 5) else this },
            )
            harness.audio()
            harness.video()
            harness.looper.runAll()
            assertEquals(1, harness.preparations)
            assertEquals(3, harness.period.trackGroups.length)
            val textGroup = (0 until harness.period.trackGroups.length).single { index ->
                harness.period.trackGroups[index].type == C.TRACK_TYPE_TEXT
            }
            val format = harness.period.trackGroups[textGroup].getFormat(0)
            assertEquals(MimeTypes.APPLICATION_MEDIA3_CUES, format.sampleMimeType)
            assertEquals("de", format.language)
            assertEquals("888", format.label)
            assertTrue(format.roleFlags and C.ROLE_FLAG_CAPTION != 0)

            val text = harness.select(textGroup)
            harness.packet(2, PeriodCountingBinary("Hallo\n\u0000".toByteArray()), 1_617_733)
            val holder = FormatHolder()
            val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
            assertEquals(C.RESULT_FORMAT_READ, text.readData(holder, buffer, 0))
            assertEquals(MimeTypes.APPLICATION_MEDIA3_CUES, holder.format?.sampleMimeType)
            assertEquals(format.roleFlags, holder.format?.roleFlags)
            assertEquals(format.label, holder.format?.label)
            assertEquals(C.RESULT_BUFFER_READ, text.readData(holder, buffer, 0))
            assertEquals(500_000L, buffer.timeUs)
            assertTrue(buffer.isKeyFrame)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `text page ahead of audio and video neither anchors the sample origin nor is queued`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.H264, SubscriptionStreamType.TEXT_SUBTITLE)
            val early = PeriodCountingBinary("Früh\n\u0000".toByteArray())
            harness.packet(2, early, 2_000_000)
            assertEquals(0, early.copies)
            harness.audio()
            harness.video()
            harness.looper.runAll()
            assertEquals(1, harness.preparations)
            val textGroup = (0 until harness.period.trackGroups.length).single { index ->
                harness.period.trackGroups[index].type == C.TRACK_TYPE_TEXT
            }

            val text = harness.select(textGroup)
            val holder = FormatHolder()
            val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
            assertEquals(C.RESULT_FORMAT_READ, text.readData(holder, buffer, 0))
            assertEquals(C.RESULT_NOTHING_READ, text.readData(holder, buffer, 0))
            harness.packet(2, PeriodCountingBinary("Später\n\u0000".toByteArray()), 1_617_733)
            assertEquals(C.RESULT_BUFFER_READ, text.readData(holder, buffer, 0))
            // Audio and video at 1_117_733 us anchored the timeline.
            assertEquals(500_000L, buffer.timeUs)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `text subtitles alone fail as unsupported while DVB subtitles alone still prepare`() = runTest {
        val textOnly = PeriodHarness(this)
        try {
            val error = assertThrows(IllegalStateException::class.java) {
                textOnly.period.tracksReady(
                    SubscriptionTracks(
                        listOf(
                            subscriptionStream(0, SubscriptionStreamType.UNKNOWN),
                            subscriptionStream(1, SubscriptionStreamType.UNKNOWN),
                            subscriptionStream(2, SubscriptionStreamType.TEXT_SUBTITLE),
                        ),
                    ),
                )
            }
            assertEquals("Subscription contains no supported Media3 streams", error.message)
        } finally {
            textOnly.close()
        }
        val dvbOnly = PeriodHarness(this)
        try {
            dvbOnly.start(SubscriptionStreamType.UNKNOWN, SubscriptionStreamType.DVB_SUBTITLE,
                describe = { copy(subtitlingType = 0x24) })
            dvbOnly.looper.runAll()
            assertEquals(1, dvbOnly.preparations)
            assertEquals(1, dvbOnly.period.trackGroups.length)
            assertEquals(C.TRACK_TYPE_TEXT, dvbOnly.period.trackGroups[0].type)
            val subtitle = dvbOnly.period.trackGroups[0].getFormat(0)
            assertTrue(subtitle.roleFlags and C.ROLE_FLAG_CAPTION != 0)
            assertEquals(MimeTypes.APPLICATION_DVBSUBS, subtitle.codecs)
        } finally {
            dvbOnly.close()
        }
    }

    @Test
    fun `unsupported packets are ignored but unknown indices still fail the period`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.UNKNOWN)
            harness.audio()
            harness.looper.runAll()
            assertEquals(1, harness.preparations)
            val ignored = PeriodCountingBinary(byteArrayOf(1))
            harness.packet(1, ignored)
            assertEquals(0, ignored.copies)
            harness.period.maybeThrowPrepareError()
            harness.packet(2, ignored)
            assertEquals(0, ignored.copies)
            assertFalse(harness.period.isLoading)
            assertThrows(IOException::class.java) { harness.period.maybeThrowPrepareError() }
        } finally {
            harness.close()
        }
    }

    @Test
    fun `partial alternative video allocation is retired at preparation before late packets`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.H264, SubscriptionStreamType.H264)
            harness.video()
            val primaryVideoBytes = harness.allocator.totalBytesAllocated
            harness.packet(2, PeriodCountingBinary(fixture("channel-016-stream-01-packet-001.bin").copyOf(2)))
            assertEquals(primaryVideoBytes + 1_024, harness.allocator.totalBytesAllocated)
            harness.audio()
            harness.period.bufferedPositionUs
            harness.period.nextLoadPositionUs
            harness.period.discardBuffer(0, false)
            advanceTimeBy(1.seconds)
            runCurrent()
            // One MPEG-audio allocation replaces the omitted partial-video allocation.
            assertEquals(primaryVideoBytes + 1_024, harness.allocator.totalBytesAllocated)
            val late = PeriodCountingBinary(fixture("channel-016-stream-01-packet-001.bin"))
            harness.packet(2, late)
            assertEquals(0, late.copies)
            harness.looper.runAll()
            assertEquals(1, harness.preparations)
            assertEquals(2, harness.period.trackGroups.length)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `state only unanchorable terminal after real preparation reaches period and sample stream`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO)
            harness.audio()
            harness.looper.runAll()
            assertEquals(1, harness.preparations)
            val stream = harness.select(0)
            harness.invalidateResumedSegment()
            assertFalse(harness.period.isLoading)
            val error = assertThrows(IOException::class.java) { harness.period.maybeThrowPrepareError() }
            assertEquals("Live subscription preparation failed", error.message)
            assertSame(error, assertThrows(IOException::class.java) { stream.maybeThrowError() })
        } finally {
            harness.close()
        }
    }

    @Test
    fun `state only terminal before preparation fences queued callback`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO)
            harness.audio()
            harness.invalidateResumedSegment()
            harness.looper.runAll()
            assertEquals(0, harness.preparations)
            assertFalse(harness.period.isLoading)
            assertThrows(IOException::class.java) { harness.period.maybeThrowPrepareError() }
        } finally {
            harness.close()
        }
    }

    @Test
    fun `delivered clean termination retains eos without state observer error`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO)
            harness.audio()
            harness.looper.runAll()
            val stream = harness.select(0)
            harness.connection.emit(SubscriptionEvent.Terminated(SubscriptionTermination.LOCAL_RETIREMENT))
            runCurrent()
            assertFalse(harness.period.isLoading)
            harness.period.maybeThrowPrepareError()
            stream.maybeThrowError()
            assertEquals(C.TIME_END_OF_SOURCE, harness.period.bufferedPositionUs)
            val holder = FormatHolder()
            val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
            assertEquals(C.RESULT_FORMAT_READ, stream.readData(holder, buffer, 0))
            assertEquals(C.RESULT_BUFFER_READ, stream.readData(holder, buffer, 0))
            buffer.clear()
            assertEquals(C.RESULT_BUFFER_READ, stream.readData(holder, buffer, 0))
            assertTrue(buffer.isEndOfStream)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `release before queued preparation fences callback and late packet`() = runTest {
        val harness = PeriodHarness(this)
        harness.start(SubscriptionStreamType.MPEG2_AUDIO)
        harness.audio()
        harness.period.release()
        val late = PeriodCountingBinary(fixture("mpeg-audio.bin"))
        harness.period.accept(packetEvent(0, late))
        harness.close()
        assertEquals(0, harness.preparations)
        assertFalse(harness.period.isLoading)
        assertEquals(0, late.copies)
        assertEquals(0, harness.allocator.totalBytesAllocated)
        harness.period.maybeThrowPrepareError()
    }

    @Test
    fun `rejected preparation callback stops loading with safe error`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO)
            harness.looper.accepting = false
            harness.audio()
            assertFalse(harness.period.isLoading)
            assertThrows(IOException::class.java) { harness.period.maybeThrowPrepareError() }
            assertEquals(0, harness.preparations)
        } finally {
            harness.close()
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["callback-last", "tracks-last", "binding-last"])
    fun `preparation completes when the last prerequisite arrives`(order: String) = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.DVB_SUBTITLE, preparationOrder = order)
            harness.looper.runAll()
            assertEquals(1, harness.preparations)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `silent streams never prepare merely because the alternative deadline passed`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO)
            advanceTimeBy(1.seconds)
            runCurrent()
            harness.looper.runAll()
            assertEquals(0, harness.preparations)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `push driven loading reports no synchronous progress`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO)
            assertFalse(harness.period.continueLoading(LoadingInfo.Builder().setPlaybackPositionUs(0).build()))
        } finally {
            harness.close()
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["rounded-overflow", "exact-budget", "aligned-reservation"])
    fun `sample byte reservations respect the shared allocator budget`(boundary: String) = runTest {
        val block = if (boundary == "aligned-reservation") 4 else 1_024
        // The MPEG audio reader writes mpeg-audio.bin as 572-byte sample chunks: 575 bytes cover the
        // raw chunk but not its 1,024-byte block, and 572 bytes fit it exactly in 4-byte blocks.
        val remaining = when (boundary) {
            "rounded-overflow" -> 575
            "aligned-reservation" -> 572
            else -> 1_024
        }
        val allocator = object : Allocator by DefaultAllocator(false, block) {
            override fun getTotalBytesAllocated(): Int = 64 * 1_024 * 1_024 - remaining
        }
        val harness = PeriodHarness(this, allocator = allocator)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO)
            val packet = packetEvent(0, PeriodCountingBinary(fixture("mpeg-audio.bin")))
            if (boundary == "rounded-overflow") {
                assertThrows(IllegalStateException::class.java) { harness.period.acceptOrdered(packet) }
                assertThrows(IOException::class.java) { harness.period.maybeThrowPrepareError() }
            } else {
                harness.period.acceptOrdered(packet)
                harness.looper.runAll()
                val stream = harness.select(0)
                val holder = FormatHolder()
                val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
                assertEquals(C.RESULT_FORMAT_READ, stream.readData(holder, buffer, 0))
                assertEquals(C.RESULT_BUFFER_READ, stream.readData(holder, buffer, 0))
            }
        } finally {
            harness.close()
        }
    }

    @Test
    fun `sample limit counts unread samples rather than lifetime queue indices`() = runTest {
        val attachment = LiveTimeshiftControlBridge(PlaybackTargetToken()) {}.newAttachment()
        val harness = PeriodHarness(this, attachment)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO)
            val data = PeriodCountingBinary(fixture("mpeg-audio.bin"))
            repeat(4_096) { harness.period.acceptOrdered(packetEvent(0, data, 1_117_733L + it * 40_000)) }
            harness.looper.runAll()
            val stream = harness.select(0)
            val holder = FormatHolder()
            val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
            assertEquals(C.RESULT_FORMAT_READ, stream.readData(holder, buffer, 0))
            repeat(4_096) {
                buffer.clear()
                assertEquals(C.RESULT_BUFFER_READ, stream.readData(holder, buffer, 0))
            }
            harness.period.acceptOrdered(packetEvent(0, data, 165_000_000))
            assertTrue(attachment.bufferingCapacityAvailable, "Consumed samples do not occupy the unread budget")
            repeat(4_095) { harness.period.acceptOrdered(packetEvent(0, data, 165_040_000L + it * 40_000)) }
            harness.period.maybeThrowPrepareError()
            assertThrows(IllegalStateException::class.java) {
                harness.period.acceptOrdered(packetEvent(0, data, 330_000_000))
            }
        } finally {
            harness.close()
        }
    }

    @Test
    fun `buffer positions follow the slowest selected audio video and ignore text`() = runTest {
        val harness = PeriodHarness(this)
        try {
            assertEquals(0, harness.period.bufferedPositionUs)
            harness.start(SubscriptionStreamType.MPEG2_AUDIO, SubscriptionStreamType.MPEG2_AUDIO,
                SubscriptionStreamType.TEXT_SUBTITLE)
            harness.audio()
            harness.packet(0, PeriodCountingBinary(fixture("mpeg-audio.bin")), 1_617_733)
            harness.packet(1, PeriodCountingBinary(fixture("mpeg-audio.bin")), 1_367_733)
            harness.looper.runAll()
            assertEquals(250_000, harness.period.bufferedPositionUs)
            assertEquals(250_000, harness.period.nextLoadPositionUs)
            val selections = Array(3) { FixedTrackSelection(harness.period.trackGroups[it], 0) }
            val streams = arrayOfNulls<SampleStream>(3)
            assertEquals(123_456, harness.period.selectTracks(selections, BooleanArray(3), streams, BooleanArray(3), 123_456))
            assertEquals(250_000, harness.period.bufferedPositionUs, "The silent text queue is not a required AV queue")
            harness.select(0)
            assertEquals(500_000, harness.period.bufferedPositionUs)
            harness.period.selectTracks(arrayOf(FixedTrackSelection(harness.period.trackGroups[2], 0)),
                booleanArrayOf(false), arrayOfNulls<SampleStream>(1), booleanArrayOf(false), 0)
            harness.packet(2, PeriodCountingBinary("Caption".toByteArray()), 1_867_733)
            assertEquals(750_000, harness.period.bufferedPositionUs, "Text-only selection uses its own range")
        } finally {
            harness.close()
        }
    }

    @Test
    fun `skipping queued samples returns the count and advances the stream`() = runTest {
        val harness = PeriodHarness(this)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO)
            repeat(3) { harness.packet(0, PeriodCountingBinary(fixture("mpeg-audio.bin")), 1_117_733L + it * 40_000) }
            harness.looper.runAll()
            val stream = harness.select(0)
            assertEquals(2, stream.skipData(80_000))
            val holder = FormatHolder()
            val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
            assertEquals(C.RESULT_FORMAT_READ, stream.readData(holder, buffer, 0))
            assertEquals(C.RESULT_BUFFER_READ, stream.readData(holder, buffer, 0))
            assertEquals(80_000, buffer.timeUs)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `paused buffering reserves byte headroom at exactly half the shared budget`() = runTest {
        val attachment = LiveTimeshiftControlBridge(PlaybackTargetToken()) {}.newAttachment()
        var allocated = 32 * 1_024 * 1_024 - 1
        val allocator = object : Allocator by DefaultAllocator(false, 1_024) {
            override fun getTotalBytesAllocated(): Int = allocated
        }
        val harness = PeriodHarness(this, attachment, allocator)
        try {
            harness.start(SubscriptionStreamType.MPEG2_AUDIO)
            harness.audio()
            assertTrue(attachment.bufferingCapacityAvailable)
            allocated++
            harness.audio()
            assertFalse(attachment.bufferingCapacityAvailable)
        } finally {
            harness.close()
        }
    }
}

private class PeriodHarness(
    private val scope: TestScope,
    attachment: LiveTimeshiftControlBridge.Attachment? = null,
    val allocator: Allocator = DefaultAllocator(false, 1_024),
) {
    val looper = QueuedCoordinatorLooper()
    val connection = ScriptedSubscriptionConnection()
    private val dispatcher = StandardTestDispatcher(scope.testScheduler)
    private val manager = createSubscriptionManager(connection, dispatcher)
    private lateinit var subscription: ActiveSubscription
    var preparations = 0
    val period = TvheadendLiveMediaPeriod(
        allocator = allocator,
        timeshiftControls = attachment,
        onUnsupportedStream = {},
        workerDispatcher = dispatcher,
        callbackSchedulerFactory = { looper },
    )

    suspend fun start(
        vararg types: SubscriptionStreamType,
        audioTypes: List<Long?> = emptyList(),
        languages: List<String?> = emptyList(),
        preparationOrder: String = "binding-last",
        describe: SubscriptionStream.() -> SubscriptionStream = { this },
    ) {
        connection.scriptSubscribe(SubscriptionOperationResult.Ok(SubscriptionConfirmation(null, null, null, 120)))
        manager.startAdmission()
        val callback = object : MediaPeriod.Callback {
            override fun onPrepared(mediaPeriod: MediaPeriod) {
                assertTrue(looper.isCurrent())
                preparations++
            }
            override fun onContinueLoadingRequested(source: MediaPeriod) = Unit
        }
        if (preparationOrder != "callback-last") period.prepare(callback, 0)
        var deferredTracks: SubscriptionTracks? = null
        val consumer = object : SubscriptionEventConsumer by period {
            override fun tracksReady(tracks: SubscriptionTracks) {
                if (preparationOrder == "tracks-last") deferredTracks = tracks else period.tracksReady(tracks)
            }
        }
        val opening = scope.async { manager.open(SubscriptionChannelId(1), consumer, 120.seconds) }
        scope.runCurrent()
        connection.emit(SubscriptionEvent.Started(types.mapIndexed { index, type ->
            subscriptionStream(index.toLong(), type, languages.getOrNull(index), audioTypes.getOrNull(index)).describe()
        }, null))
        scope.runCurrent()
        subscription = (opening.await() as SubscriptionOpenResult.Opened).subscription
        period.bind(subscription)
        deferredTracks?.let(period::tracksReady)
        if (preparationOrder == "callback-last") period.prepare(callback, 0)
        scope.backgroundScope.launch {
            subscription.state.first { it is SubscriptionState.Terminal }
            period.terminal(subscription)
        }
        assertTrue(subscription.state.value is SubscriptionState.Playable)
    }

    suspend fun audio() = packet(0, PeriodCountingBinary(fixture("mpeg-audio.bin")))

    suspend fun video() = packet(1, PeriodCountingBinary(fixture("channel-016-stream-01-packet-001.bin")))

    suspend fun packet(index: Long, payload: SubscriptionBinary, timeUs: Long = 1_117_733) {
        connection.emit(packetEvent(index, payload, timeUs))
        scope.runCurrent()
    }

    suspend fun seek(position: kotlin.time.Duration, outcome: SkipOutcome = SkipOutcome.ACCEPTED) {
        val seeking = scope.async { subscription.seek(SubscriptionSeekTarget.Absolute(position)) }
        scope.runCurrent()
        // A packet already in flight before the acknowledgement must not enter the resumed queues.
        connection.emit(packetEvent(0, PeriodCountingBinary(fixture("mpeg-audio.bin")), 9_000_000))
        scope.runCurrent()
        connection.emit(SubscriptionEvent.Skipped(true, outcome, position.inWholeMicroseconds, null))
        scope.runCurrent()
        seeking.await()
    }

    fun select(index: Int): SampleStream {
        val streams = arrayOfNulls<SampleStream>(1)
        period.selectTracks(
            arrayOf(FixedTrackSelection(period.trackGroups[index], 0)),
            booleanArrayOf(false), streams, booleanArrayOf(false), 0,
        )
        return checkNotNull(streams[0])
    }

    suspend fun invalidateResumedSegment() {
        val seeking = scope.async { subscription.seek(SubscriptionSeekTarget.Absolute(5.seconds)) }
        scope.runCurrent()
        connection.emit(SubscriptionEvent.Skipped(true, SkipOutcome.ACCEPTED, 5_000_000, null))
        scope.runCurrent()
        assertTrue(seeking.await() is SubscriptionSeekResult.AcceptedAt)
        repeat(1_024) {
            connection.emit(packetEvent(0, PeriodCountingBinary(byteArrayOf()), timeUs = null))
        }
        scope.runCurrent()
        val terminal = subscription.state.value as SubscriptionState.Terminal
        assertEquals(
            SubscriptionSeekInvalidation.RESUMED_SEGMENT_UNANCHORABLE,
            (terminal.reason as SubscriptionTerminalReason.SeekInvalidated).cause,
        )
    }

    suspend fun close() {
        period.release()
        scope.runCurrent()
        looper.runAll()
        manager.closeAndJoin()
    }
}

private fun subscriptionStream(
    index: Long,
    type: SubscriptionStreamType,
    language: String? = null,
    audioType: Long? = null,
) = SubscriptionStream(
    StreamIndex(index), type, language,
    if (type == SubscriptionStreamType.DVB_SUBTITLE) 1L else null,
    if (type == SubscriptionStreamType.DVB_SUBTITLE) 2L else null,
    null, null,
    null, null, null, audioType, null, null, null, null,
)

private fun packetEvent(index: Long, payload: SubscriptionBinary, timeUs: Long? = 1_117_733) =
    SubscriptionEvent.Packet(MuxFrameType.I, StreamIndex(index), timeUs, timeUs, 40_000, payload)

private fun fixture(name: String): ByteArray = checkNotNull(
    TvheadendLiveMediaPeriodTest::class.java.getResourceAsStream("/recorded-mux/$name"),
).use { it.readBytes() }

private class PeriodCountingBinary(private val bytes: ByteArray) : SubscriptionBinary {
    var copies = 0
    override val size: Int = bytes.size
    override fun copyInto(destination: ByteArray, destinationOffset: Int): Int {
        copies++
        bytes.copyInto(destination, destinationOffset)
        return bytes.size
    }
}
