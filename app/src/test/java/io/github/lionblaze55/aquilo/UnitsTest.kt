/*
 * Checks unit conversions.
 */
package io.github.lionblaze55.aquilo

import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.PrecipUnit
import io.github.lionblaze55.aquilo.data.PressureUnit
import io.github.lionblaze55.aquilo.data.TempUnit
import io.github.lionblaze55.aquilo.data.WindUnit
import org.junit.Assert.assertEquals
import org.junit.Test

/** The forecast is metric; these are what people see. */
class UnitsTest {
    private val us = Fixture.settings

    /** Degrees are rounded and keep their minus sign. */
    @Test fun temperature() {
        assertEquals("50°", Fmt(us).temp(10.0))
        assertEquals("-40°", Fmt(us).temp(-40.0))
        assertEquals("10°", Fmt(us.copy(tempUnit = TempUnit.C)).temp(10.2))
    }

    /** Wind in each unit. */
    @Test fun wind() {
        assertEquals("10 mph", Fmt(us).wind(16.1))
        assertEquals("16 km/h", Fmt(us.copy(windUnit = WindUnit.KMH)).wind(16.1))
        assertEquals("3 Bft", Fmt(us.copy(windUnit = WindUnit.BFT)).wind(16.1))
    }

    /** Inches get two decimals. */
    @Test fun pressure() {
        assertEquals("29.92", Fmt(us).pressureValue(1013.25))
        assertEquals("1013", Fmt(us.copy(pressureUnit = PressureUnit.HPA)).pressureValue(1013.25))
    }

    /** Snow follows the precipitation unit. */
    @Test fun snow() {
        assertEquals("2.0 in", Fmt(us).snow(5.08))
        assertEquals("5.1 cm", Fmt(us.copy(precipUnit = PrecipUnit.MM)).snow(5.08))
    }
}
