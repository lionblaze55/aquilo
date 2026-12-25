/*
 * Checks that "today" only describes weather still to come (WeatherBundle.todayAhead): a high,
 * low or chance of rain from earlier in the day must not show up in the evening.
 */
package io.github.lionblaze55.aquilo

import io.github.lionblaze55.aquilo.data.Clock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Today's forecast at different times of day, against the fixture's hourly curve. */
class TodayAheadTest {
    @get:org.junit.Rule val clock = StoppedClock()

    private val b by lazy { Fixture.bundle(3, isDay = true) }

    /** Epoch seconds for [hour]:00 today in the fixture's time zone. */
    private fun today(hour: Int) = Clock.instant().atZone(Fixture.zone).toLocalDate().atStartOfDay(Fixture.zone).toEpochSecond() + hour * 3600L

    /** Early in the morning the day's warmest hours are still ahead, so the high is kept. */
    @Test fun morningKeepsTheHigh() {
        val ahead = b.todayAhead(today(6))!!
        val afternoonPeak = b.hourly.filter { it.time in today(6) until today(24) }.maxOf { it.temp }
        assertEquals(afternoonPeak, ahead.tMax, 0.01)
        assertFalse(ahead.dayOver)
    }

    /** In the evening the afternoon high and the morning low are gone; only tonight is left. */
    @Test fun eveningDropsWhatsPast() {
        val ahead = b.todayAhead(today(20))!!
        val rest = b.hourly.filter { it.time in today(20) until today(24) }.map { it.temp } + b.current.temp
        assertEquals(rest.max(), ahead.tMax, 0.01)
        assertEquals(rest.min(), ahead.tMin, 0.01)
        val afternoonPeak = b.hourly.filter { it.time in today(12) until today(18) }.maxOf { it.temp }
        assertTrue("evening high must not be the afternoon's", ahead.tMax < afternoonPeak)
        assertTrue("daylight is over", ahead.dayOver)
    }

    /** The chance of rain counts only hours still to come. */
    @Test fun precipitationOnlyAhead() {
        val ahead = b.todayAhead(today(20))!!
        val later = b.hourly.filter { it.time > today(20) && it.time <= today(24) }.maxOf { it.precipProb }
        assertEquals(later, ahead.precipProbMax)
    }

    /** The 10-day list keeps today's full high and low; only its chance of rain looks ahead. */
    @Test fun forecastDaysKeepFullDayHighLow() {
        val first = b.forecastDays.first()
        assertEquals(Clock.instant().atZone(Fixture.zone).toLocalDate(), first.date)
        assertEquals(b.todayDaily!!.tMax, first.tMax, 0.01)
        assertEquals(b.todayDaily!!.tMin, first.tMin, 0.01)
        assertEquals(b.todayAhead()!!.precipProbMax, first.precipProbMax)
    }
}
