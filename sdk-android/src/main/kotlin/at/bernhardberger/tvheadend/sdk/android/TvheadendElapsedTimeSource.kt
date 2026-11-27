package at.bernhardberger.tvheadend.sdk.android

import android.os.SystemClock
import kotlin.time.AbstractLongTimeSource
import kotlin.time.DurationUnit
import kotlin.time.TimeSource

/**
 * Time since boot, including deep sleep, for `createTvheadendSession`.
 *
 * A Tvheadend connection can survive device sleep, during which [TimeSource.Monotonic] stops on
 * Android. Changes to the device's wall clock do not affect this source.
 */
public object TvheadendElapsedTimeSource : TimeSource.WithComparableMarks by ElapsedRealtime

private object ElapsedRealtime : AbstractLongTimeSource(DurationUnit.NANOSECONDS) {
    override fun read(): Long = SystemClock.elapsedRealtimeNanos()
}
