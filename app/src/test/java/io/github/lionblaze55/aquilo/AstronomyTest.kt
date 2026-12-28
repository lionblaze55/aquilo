/*
 * Checks the sun and moon calculations in data/Astronomy.kt against known times.
 */
package io.github.lionblaze55.aquilo

import io.github.lionblaze55.aquilo.data.Astronomy
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the sun direction and crossing times used by the Sunrise & sunset page. */
class AstronomyTest {
    private val zone = ZoneId.of("America/New_York")
    private val lat = 39.96; private val lon = -83.0
    /** Midnight at the start of a date in Columbus, in epoch seconds. */
    private fun dayStart(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay(zone).toEpochSecond()

    /** At solar noon the sun is due south from Ohio, and it rises in the northeast in June. */
    @Test fun azimuth() {
        val start = dayStart(2026, 6, 21)
        val noon = Astronomy.solarNoon(start, lat, lon)
        assertEquals(180.0, Astronomy.sunAzimuth(noon * 1000, lat, lon), 3.0)
        val rise = Astronomy.sunCrossing(start, lat, lon, -0.833, true)!!
        val az = Astronomy.sunAzimuth(rise * 1000, lat, lon)
        assertTrue("sunrise azimuth $az", az in 50.0..66.0)
    }

    /** Sunrise in Columbus on the summer solstice is about 6:04 AM. */
    @Test fun crossing() {
        val start = dayStart(2026, 6, 21)
        val rise = Astronomy.sunCrossing(start, lat, lon, -0.833, true)!!
        val minutes = (rise - start) / 60.0
        assertEquals(6 * 60 + 4.0, minutes, 6.0)
        val set = Astronomy.sunCrossing(start, lat, lon, -0.833, false)
        assertNotNull(set)
        assertTrue(set!! > rise)
    }

    /** Far north in midsummer the sky never gets astronomically dark. */
    @Test fun noDarkness() {
        val start = LocalDate.of(2026, 6, 21).atStartOfDay(ZoneId.of("Europe/Oslo")).toEpochSecond()
        assertNull(Astronomy.sunCrossing(start, 59.9, 10.7, -18.0, false))
    }
}
