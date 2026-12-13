package io.github.lionblaze55.aquilo

import io.github.lionblaze55.aquilo.data.MoonLore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Moon names against known 2026 full moons (northern hemisphere, Columbus). */
class MoonLoreTest {
    private val zone = ZoneId.of("America/New_York")
    private fun at(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atTime(21, 0).atZone(zone).toInstant().toEpochMilli()
    private fun name(y: Int, m: Int, d: Int) = MoonLore.moonName(at(y, m, d), 40.0, zone)

    @Test fun monthNames() {
        assertEquals("Wolf Moon", name(2026, 1, 3).moon.name)
        assertEquals("Cold Moon", name(2026, 12, 23).moon.name)
    }

    @Test fun harvestAndHunters() {
        assertEquals("Harvest Moon", name(2026, 9, 26).moon.name)
        assertEquals("Hunter's Moon", name(2026, 10, 26).moon.name)
    }

    @Test fun blueMoon() {
        assertTrue(name(2026, 5, 31).blue)
        assertTrue(!name(2026, 5, 1).blue)
    }

    @Test fun southernHemisphereFlips() {
        // A December full moon in the south is named like a northern June one.
        assertEquals("Strawberry Moon", MoonLore.moonName(at(2026, 12, 23), -33.9, zone).moon.name)
    }

    @Test fun wheel() {
        val (s, _, days) = MoonLore.nextSabbat(LocalDate.of(2026, 12, 13), 40.0)
        assertEquals("Yule", s.name); assertEquals(8L, days)
        assertEquals("Litha", MoonLore.nextSabbat(LocalDate.of(2026, 12, 13), -33.9).first.name)
    }
}
