/*
 * Checks the names of the full moons in data/MoonLore.kt against real dates.
 */
package io.github.lionblaze55.aquilo

import io.github.lionblaze55.aquilo.data.MoonLore
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Moon names against known 2026 full moons (northern hemisphere, Columbus). */
class MoonLoreTest {
    private val zone = ZoneId.of("America/New_York")
    /** 9 PM local time on a date, in epoch milliseconds. */
    private fun at(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atTime(21, 0).atZone(zone).toInstant().toEpochMilli()
    /** The moon name for a date in Columbus (40° N). */
    private fun name(y: Int, m: Int, d: Int) = MoonLore.moonName(at(y, m, d), 40.0, zone)

    /** Ordinary month names around the year. */
    @Test fun monthNames() {
        assertEquals("Wolf Moon", name(2026, 1, 3).moon.name)
        assertEquals("Cold Moon", name(2026, 12, 23).moon.name)
    }

    /** The Harvest Moon is the full moon nearest the September equinox; the Hunter's Moon follows it. */
    @Test fun harvestAndHunters() {
        assertEquals("Harvest Moon", name(2026, 9, 26).moon.name)
        assertEquals("Hunter's Moon", name(2026, 10, 26).moon.name)
    }

    /** A second full moon in one calendar month is marked blue. */
    @Test fun blueMoon() {
        assertTrue(name(2026, 5, 31).blue)
        assertTrue(!name(2026, 5, 1).blue)
    }

    /** South of the equator the names follow the seasons, six months apart. */
    @Test fun southernHemisphereFlips() {
        // A December full moon in the south is named like a northern June one.
        assertEquals("Strawberry Moon", MoonLore.moonName(at(2026, 12, 23), -33.9, zone).moon.name)
    }

    /** The next sabbat and the days until it, in both hemispheres. */
    @Test fun wheel() {
        val (s, _, days) = MoonLore.nextSabbat(LocalDate.of(2026, 12, 13), 40.0)
        assertEquals("Yule", s.name); assertEquals(8L, days)
        assertEquals("Litha", MoonLore.nextSabbat(LocalDate.of(2026, 12, 13), -33.9).first.name)
    }
}
