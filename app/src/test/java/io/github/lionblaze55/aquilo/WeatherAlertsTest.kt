/*
 * Checks how warnings from the National Weather Service are read and kept.
 */
package io.github.lionblaze55.aquilo

import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.SavedAnswer
import io.github.lionblaze55.aquilo.data.services.WeatherAlerts
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Weather warnings. The clock stands at 2 PM on 18 December 2026. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class WeatherAlertsTest {
    @get:Rule val clock = StoppedClock()

    /** A warning as the service sends it. */
    private fun warning(event: String, severity: String, ends: String?, expires: String) = JSONObject().put("properties", JSONObject()
        .put("id", event).put("event", event).put("severity", severity).put("description", "One\nsentence.\n\nAnother\none.")
        .put("instruction", JSONObject.NULL).put("ends", ends ?: JSONObject.NULL).put("expires", expires))

    /** An answer with these warnings. */
    private fun answer(vararg w: JSONObject) = JSONObject().put("features", JSONArray(w.toList()))

    /** Finished warnings are dropped, also when only the message's expiry is known, and the worst comes first. */
    @Test fun endedWarningsAreDropped() {
        val list = WeatherAlerts.read(answer(
            warning("Over", "Severe", "2026-12-18T13:00:00-05:00", "2026-12-18T20:00:00-05:00"),
            warning("Expired without an end", "Severe", null, "2026-12-18T13:00:00-05:00"),
            warning("Minor", "Minor", null, "2026-12-18T20:00:00-05:00"),
            warning("Extreme", "Extreme", "2026-12-19T01:00:00-05:00", "2026-12-18T15:00:00-05:00"),
        ))
        assertEquals(listOf("Extreme", "Minor"), list.map { it.event })
        assertEquals("uses the expiry when there's no end", Clock.nowSec() + 6 * 3600, list[1].expires)
    }

    /** Wrapped lines are joined, paragraphs kept, and a missing field is empty instead of "null". */
    @Test fun textIsTidied() {
        val w = WeatherAlerts.read(answer(warning("A", "Minor", null, "2026-12-18T20:00:00-05:00"))).single()
        assertEquals("One sentence.\n\nAnother one.", w.description)
        assertEquals("", w.instruction)
    }

    /** After a failed request the last answer is used, but not forever. */
    @Test fun lastAnswerIsKeptForAWhile() {
        val hour = 3_600_000L
        val last = SavedAnswer(JSONObject(), at = 100 * hour)
        assertNotNull(last.ifNewerThan(24 * hour, now = 124 * hour))
        assertNull(last.ifNewerThan(24 * hour, now = 125 * hour))
    }
}
