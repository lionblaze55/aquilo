/*
 * Checks that missing visibility is filled in from the GFS request (Visibility.fill), hour by
 * hour, without overwriting values the main forecast already has.
 */
package io.github.lionblaze55.aquilo

import io.github.lionblaze55.aquilo.data.services.Visibility
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Filling visibility gaps from a second request. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class VisibilityFallbackTest {
    /** A response with these hours and visibility values (null for missing). */
    private fun response(times: List<Long>, vis: List<Double?>, current: Double?) = JSONObject()
        .put("hourly", JSONObject().put("time", JSONArray(times)).put("visibility", JSONArray(vis.map { it ?: JSONObject.NULL })))
        .put("current", JSONObject().put("visibility", current ?: JSONObject.NULL))

    /** A forecast with no visibility at all takes every hour and the current value from GFS. */
    @Test fun fillsEverything() {
        val t = listOf(0L, 3600L, 7200L)
        val fc = response(t, listOf(null, null, null), null)
        assertTrue(Visibility.isMissing(fc))
        Visibility.fill(fc, response(t, listOf(24000.0, 18000.0, 900.0), 20000.0))
        assertFalse(Visibility.isMissing(fc))
        val v = fc.getJSONObject("hourly").getJSONArray("visibility")
        assertEquals(18000.0, v.getDouble(1), 0.0)
        assertEquals(20000.0, fc.getJSONObject("current").getDouble("visibility"), 0.0)
    }

    /** Hours the main forecast already has are kept; only the gaps are filled. */
    @Test fun keepsOwnValues() {
        val t = listOf(0L, 3600L)
        val fc = response(t, listOf(5000.0, null), 5000.0)
        Visibility.fill(fc, response(t, listOf(24000.0, 24000.0), 24000.0))
        val v = fc.getJSONObject("hourly").getJSONArray("visibility")
        assertEquals(5000.0, v.getDouble(0), 0.0)
        assertEquals(24000.0, v.getDouble(1), 0.0)
        assertEquals(5000.0, fc.getJSONObject("current").getDouble("visibility"), 0.0)
    }
}
