/*
 * Checks that one icon for many hours tells the truth: mostly rain with a little snow isn't a snow day.
 */
package io.github.lionblaze55.aquilo

import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.Conditions.RAIN_SOME_SNOW
import io.github.lionblaze55.aquilo.data.Conditions.SNOW_SOME_RAIN
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.services.OpenMeteo
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Weather codes: 0 sunny, 2 partly cloudy, 3 cloudy, 61-65 rain, 71-75 snow, 66 freezing rain, 95 thunder. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ConditionsTest {
    /** The code for a day with these hours, each written as a code and how many hours it lasts. */
    private fun day(vararg hours: Pair<Int, Int>) = Conditions.representative(hours.flatMap { (code, n) -> List(n) { code } })

    /** It rains most of the day and ends as snow. This used to be a snow icon. */
    @Test fun rainThatEndsAsSnow() {
        assertEquals(RAIN_SOME_SNOW, day(3 to 3, 63 to 7, 71 to 2))
        assertEquals(RAIN_SOME_SNOW, day(61 to 11, 75 to 1))
    }

    /** The other way around. */
    @Test fun snowThatStartsAsRain() = assertEquals(SNOW_SOME_RAIN, day(61 to 2, 73 to 8, 3 to 2))

    /** Hours that are mixed themselves count for both. */
    @Test fun mixedHours() {
        assertEquals(RAIN_SOME_SNOW, day(3 to 8, RAIN_SOME_SNOW to 4))
        assertEquals(SNOW_SOME_RAIN, day(SNOW_SOME_RAIN to 3, 73 to 6))
    }

    /** Only one kind stays that kind, as strong as it is for a good part of the time. */
    @Test fun oneKind() {
        assertEquals(63, day(3 to 4, 63 to 8))
        assertEquals(73, day(3 to 4, 73 to 8))
        assertEquals(61, day(61 to 11, 65 to 1))
        assertEquals(75, day(73 to 6, 75 to 6))
    }

    /** A short shower on a bright day keeps the sun in the icon. */
    @Test fun shortShowers() {
        assertEquals(80, day(1 to 9, 61 to 3))
        assertEquals(85, day(2 to 10, 71 to 2))
        assertEquals(61, day(3 to 9, 61 to 3))
    }

    /** One hour of light rain doesn't change the day, but one hour of real rain does. */
    @Test fun oneHour() {
        assertEquals(2, day(2 to 11, 61 to 1))
        assertEquals(81, day(2 to 11, 63 to 1))
        assertEquals(65, day(3 to 11, 65 to 1))
    }

    /** Ice and thunder are dangerous, so a single hour is enough. */
    @Test fun dangerIsNeverHidden() {
        assertEquals(66, day(3 to 6, 63 to 3, 73 to 2, 66 to 1))
        assertEquals(95, day(0 to 11, 95 to 1))
        assertEquals("Heavy snow matters more than a little ice", 75, day(75 to 8, 56 to 1))
    }

    /** Without rain or snow it's the most common sky. */
    @Test fun dry() {
        assertEquals(2, day(0 to 3, 2 to 6, 3 to 3))
        assertEquals(3, day())
    }

    /** One hour: 2 mm fell. 1.4 cm of snow would be all of it. */
    @Test fun withinAnHour() {
        assertEquals("a trace of snow in the rain", RAIN_SOME_SNOW, Conditions.withMix(71, 2.0, 0.1))
        assertEquals(RAIN_SOME_SNOW, Conditions.withMix(63, 2.0, 0.5))
        assertEquals(SNOW_SOME_RAIN, Conditions.withMix(73, 2.0, 1.0))
        assertEquals("all snow", 73, Conditions.withMix(73, 2.0, 1.4))
        assertEquals("all rain", 63, Conditions.withMix(63, 2.0, 0.0))
        assertEquals("the model doesn't say how much snow", 73, Conditions.withMix(73, 2.0, 0.0))
        assertEquals("freezing rain stays freezing rain", 66, Conditions.withMix(66, 2.0, 0.5))
        assertEquals("almost nothing falls", 71, Conditions.withMix(71, 0.05, 0.01))
    }

    /**
     * A whole forecast: rain from 7 AM, heavy snow from 4 PM to 6 PM and a clear night. The forecast's
     * own code for the day is heavy snow, its worst hour.
     */
    @Test fun aRealForecast() {
        val json = JSONObject(FakeServices.answer(OpenMeteo.url(40.0, -80.0, "best_match")))
        val hours = List(360) { when (it % 24) { in 7..15 -> 63; in 16..17 -> 75; else -> 0 } }
        json.getJSONObject("hourly").put("weather_code", JSONArray(hours)).put("snowfall", JSONArray(hours.map { if (it == 75) 7.0 else 0.0 }))
        json.getJSONObject("daily").put("weather_code", JSONArray(List(15) { 75 }))
        val day = OpenMeteo.read(Place("x", "Oswego", "", "", "US", 40.0, -80.0), 0, json, null, emptyList()).daily[3]
        assertEquals("day", RAIN_SOME_SNOW, day.code)
        assertEquals("night", 0, day.nightCode)
        assertEquals("both", RAIN_SOME_SNOW, day.allDayCode)
    }

    /** Snow only at night is in the icon for the whole day, so places without a night icon don't hide it. */
    @Test fun snowOnlyAtNight() {
        val json = JSONObject(FakeServices.answer(OpenMeteo.url(40.0, -80.0, "best_match")))
        val hours = List(360) { if (it % 24 >= 19) 73 else 3 }
        json.getJSONObject("hourly").put("weather_code", JSONArray(hours)).put("snowfall", JSONArray(hours.map { if (it == 73) 7.0 else 0.0 }))
        val day = OpenMeteo.read(Place("x", "Oswego", "", "", "US", 40.0, -80.0), 0, json, null, emptyList()).daily[3]
        assertEquals(listOf(3, 73, 73), listOf(day.code, day.nightCode, day.allDayCode))
    }

    /** The night's numbers come from the same hours as its icon, so they go on until the next morning. */
    @Test fun aNightEndsInTheMorning() {
        val b = Fixture.bundle(2, true)
        val night = b.nightHours(b.daily[3]).map { Instant.ofEpochSecond(it.time).atZone(b.zone) }
        assertEquals(12, night.size)
        assertEquals("starts", b.daily[3].date.atTime(18, 0), night.first().toLocalDateTime())
        assertEquals("ends", b.daily[4].date.atTime(5, 0), night.last().toLocalDateTime())
    }
}
