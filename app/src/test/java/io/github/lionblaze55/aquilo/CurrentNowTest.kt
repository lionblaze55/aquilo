/*
 * Checks WeatherBundle.currentNow: widgets keep moving through the day from the stored hourly
 * forecast when no new download has come in.
 */
package io.github.lionblaze55.aquilo

import io.github.lionblaze55.aquilo.data.Clock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.LocalDate

/** "Now" for widgets, fresh and a few hours after the last download. */
class CurrentNowTest {
    @get:org.junit.Rule val clock = StoppedClock()

    /** Epoch seconds for [hour]:[minute] today in the fixture's time zone. */
    private fun today(hour: Int, minute: Int = 0) =
        Clock.instant().atZone(Fixture.zone).toLocalDate().atStartOfDay(Fixture.zone).toEpochSecond() + hour * 3600L + minute * 60L

    /** Right after a download the reported conditions are used as they are. */
    @Test fun freshUsesReported() {
        val b = Fixture.bundle(3, isDay = true).let { it.copy(fetchedAt = today(10) * 1000) }
        assertSame(b.current, b.currentNow(today(10, 20)))
    }

    /** Hours later it follows the hourly forecast, easing between hours. */
    @Test fun staleFollowsHourly() {
        val b = Fixture.bundle(3, isDay = true).let { it.copy(fetchedAt = today(8) * 1000) }
        val h14 = b.hourly.first { it.time == today(14) }
        val h15 = b.hourly.first { it.time == today(15) }
        val now = b.currentNow(today(14, 30))
        assertEquals((h14.temp + h15.temp) / 2, now.temp, 0.01)
        assertEquals(h14.code, now.code)
        assertEquals(h14.humidity, now.humidity)
    }
}
