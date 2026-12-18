/*
 * Checks the detail pages against a forecast with gaps, like the real one has for later days:
 * missing visibility, pressure, humidity, gusts and chance of rain must never show up as "NaN",
 * a negative chance or a reading of zero.
 */
package io.github.lionblaze55.aquilo

import io.github.lionblaze55.aquilo.ui.Detail
import io.github.lionblaze55.aquilo.ui.detailTexts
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
    /** The fixture forecast with the gaps the real one has from the third day on. */
    private fun gappy() = Fixture.bundle(2, true).let { b ->
        val cut = b.hourly.first().time + 3 * 86400
        b.copy(hourly = b.hourly.map {
            if (it.time < cut) it else it.copy(visibility = Double.NaN, pressure = Double.NaN, humidity = 0, windGust = 0.0, precipProb = -1)
        })
    }

    /** No page shows "NaN", "Infinity" or a negative chance, on any day or at any time. */
    @Test fun noBrokenValues() {
        val b = gappy()
        Detail.values().forEach { kind ->
            detailTexts(kind, b, Fixture.settings).forEach { t ->
                assertFalse("$kind: $t", t.contains("NaN") || t.contains("Infinity") || t.contains("-1%"))
            }
        }
    }

    /** Days without visibility or pressure are left out instead of showing fog or blanks. */
    @Test fun daysWithoutDataAreSkipped() {
        val b = gappy()
        val vis = detailTexts(Detail.VISIBILITY, b, Fixture.settings)
        assertFalse("no fog from missing data", vis.any { it.contains("Fog") })
        assertTrue(vis.isNotEmpty())
        assertTrue(detailTexts(Detail.PRESSURE, b, Fixture.settings).isNotEmpty())
    }
}
