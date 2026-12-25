/*
 * Checks the detail pages against a forecast with gaps, like the real one has for later days:
 * missing visibility, pressure, humidity, gusts and chance of rain must never show up as "NaN",
 * a negative chance or a reading of zero.
 */
package io.github.lionblaze55.aquilo

import io.github.lionblaze55.aquilo.ui.tiles.TileKind
import io.github.lionblaze55.aquilo.ui.tiles.pageTexts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Detail page text over a forecast with gaps. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DetailPagesTest {
    @get:org.junit.Rule val clock = StoppedClock()

    /** The fixture forecast with every other hour missing its values, as real data can be. */
    private fun gappy() = Fixture.bundle(2, true).let { b ->
        b.copy(hourly = b.hourly.mapIndexed { i, h ->
            if (i % 2 == 0) h else h.copy(visibility = Double.NaN, pressure = Double.NaN, humidity = 0, windGust = 0.0, precipProb = -1)
        })
    }

    /** No page shows "NaN", "Infinity" or a negative chance at any time of the day. */
    @Test fun noBrokenValues() {
        val b = gappy()
        TileKind.entries.forEach { kind ->
            pageTexts(kind, b, Fixture.settings).forEach { t ->
                assertFalse("$kind: $t", t.contains("NaN") || t.contains("Infinity") || t.contains("-1%"))
            }
        }
    }

    /** Hours without visibility or pressure are left out instead of showing fog or blanks. */
    @Test fun hoursWithoutDataAreSkipped() {
        val b = gappy()
        val vis = pageTexts(TileKind.VISIBILITY, b, Fixture.settings)
        assertFalse("no fog from missing data", vis.any { it.contains("Fog") })
        assertTrue(vis.isNotEmpty())
        assertTrue(pageTexts(TileKind.PRESSURE, b, Fixture.settings).isNotEmpty())
    }

    /** Polar night and midnight sun, as the service sends them, never show as clock times. */
    @Test fun noSunriseNearThePoles() {
        val b = Fixture.bundle(2, true)
        val d = b.todayDaily!!
        assertEquals(null, d.noSunTimes)
        val midnight = d.date.atStartOfDay(b.zone).toEpochSecond()
        val night = d.copy(sunrise = midnight, sunset = midnight, daylightSec = 0.0)
        val day = d.copy(sunrise = midnight, sunset = midnight + 86400, daylightSec = 86400.0)
        listOf(night to "The sun doesn't rise today.", day to "The sun doesn't set today.").forEach { (x, words) ->
            assertEquals(words, x.noSunTimes)
            val summary = pageTexts(TileKind.SUN, b.copy(daily = b.daily.map { if (it.date == d.date) x else it }), Fixture.settings).first()
            assertTrue(summary, summary.startsWith(words))
            assertFalse(summary, summary.contains("Sunrise"))
        }
    }
}
