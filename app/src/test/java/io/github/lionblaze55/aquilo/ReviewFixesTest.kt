/*
 * Checks the fixes in 1.4.1: warnings kept after a failed request, switches that match their
 * default, snow in the chosen unit, days without a sunrise and the update popup's state.
 */
package io.github.lionblaze55.aquilo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.lionblaze55.aquilo.data.AppUpdater
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.PrecipUnit
import io.github.lionblaze55.aquilo.data.SettingsStore
import io.github.lionblaze55.aquilo.data.UpdateSession
import io.github.lionblaze55.aquilo.data.WeatherRepository
import io.github.lionblaze55.aquilo.ui.Detail
import io.github.lionblaze55.aquilo.ui.detailTexts
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** One test per fix. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ReviewFixesTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    /** The last alerts are reused after a failure, but not forever. */
    @Test fun alertsSurviveAFailedRequest() {
        val hour = 3_600_000L
        val before = JSONObject().put("fetchedAt", 100 * hour).put("alerts", JSONObject().put("features", "x"))
        assertNotNull(WeatherRepository.keepPrevious(before, "alerts", 101 * hour, 24 * hour))
        assertNull(WeatherRepository.keepPrevious(before, "alerts", 125 * hour, 24 * hour))
        assertNull(WeatherRepository.keepPrevious(null, "alerts", 101 * hour, 24 * hour))
        // The age counts from when the alerts were downloaded, not from later refreshes.
        before.put("fetchedAt", 124 * hour).put("alertsAt", 100 * hour)
        assertNull(WeatherRepository.keepPrevious(before, "alerts", 125 * hour, 24 * hour))
    }

    /** After an app update a new setting is saved with its default, so its switch looks right. */
    @Test fun newSettingsArePersisted() {
        val prefs = ctx.getSharedPreferences(SettingsStore.PREFS, Context.MODE_PRIVATE)
        val store = SettingsStore(ctx)
        store.update { it }
        assertEquals("KEYS lists every saved setting", prefs.all.keys, SettingsStore.KEYS.toSet())
        prefs.edit().remove("checkUpdates").commit()
        SettingsStore(ctx).ensurePersisted()
        assertTrue(prefs.getBoolean("checkUpdates", false))
    }

    /** Snow follows the precipitation unit. */
    @Test fun snowUnits() {
        assertEquals("2.0 in", Fmt(Fixture.settings.copy(precipUnit = PrecipUnit.IN)).snow(5.08))
        assertEquals("5.1 cm", Fmt(Fixture.settings.copy(precipUnit = PrecipUnit.MM)).snow(5.08))
    }

    /** Polar night and midnight sun, as Open-Meteo reports them, never show as clock times. */
    @Test fun noSunriseNearThePoles() {
        val b = Fixture.bundle(2, true)
        val d = b.todayDaily!!
        assertNull(d.noSunTimes)
        val midnight = d.date.atStartOfDay(b.zone).toEpochSecond()
        val night = d.copy(sunrise = midnight, sunset = midnight, daylightSec = 0.0)
        val day = d.copy(sunrise = midnight, sunset = midnight + 86400, daylightSec = 86400.0)
        listOf(night to "The sun doesn't rise today.", day to "The sun doesn't set today.").forEach { (x, words) ->
            assertEquals(words, x.noSunTimes)
            val summary = detailTexts(Detail.SUN, b.copy(daily = b.daily.map { if (it.date == d.date) x else it }), Fixture.settings).first()
            assertTrue(summary, summary.startsWith(words))
            assertFalse(summary, summary.contains("Sunrise"))
        }
    }

    /** A check isn't due again right after the popup is closed, and never when turned off. */
    @Test fun closingThePopupStartsTheWait() {
        val on = Fixture.settings.copy(checkUpdates = true)
        assertTrue(AppUpdater.shouldAutoCheck(ctx, on))
        assertFalse(AppUpdater.shouldAutoCheck(ctx, on.copy(checkUpdates = false)))
        UpdateSession.dismiss(ctx)
        assertFalse(AppUpdater.shouldAutoCheck(ctx, on))
        assertNull(UpdateSession.state.value.release)
    }
}
