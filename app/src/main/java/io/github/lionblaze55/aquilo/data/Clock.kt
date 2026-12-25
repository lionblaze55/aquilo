/*
 * The app's clock. Everything that depends on the time asks here instead of Android, so tests can
 * stop the clock and get the same screens every time.
 */
package io.github.lionblaze55.aquilo.data

import java.time.Instant

/** What time it is. */
object Clock {
    /** Stops the clock at this time (milliseconds since 1970) in tests. Null in the app. */
    @Volatile var fixedMs: Long? = null

    /** Now, in milliseconds since 1970. */
    fun nowMs(): Long = fixedMs ?: System.currentTimeMillis()

    /** Now, in seconds since 1970. Forecast times are in seconds. */
    fun nowSec(): Long = nowMs() / 1000

    /** Now, for converting to a date or a local time. */
    fun instant(): Instant = Instant.ofEpochMilli(nowMs())
}
