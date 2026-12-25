/*
 * Checks that every setting is saved, read back and on the settings screen. If you added a setting
 * and one of these fails, the message says which step is missing (see data/Settings.kt).
 */
@file:Suppress("DEPRECATION")

package io.github.lionblaze55.aquilo

import android.content.Context
import android.preference.Preference
import android.preference.PreferenceFragment
import android.preference.PreferenceGroup
import androidx.test.core.app.ApplicationProvider
import io.github.lionblaze55.aquilo.data.ALL_SETTINGS
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Motion
import io.github.lionblaze55.aquilo.data.SettingsStore
import io.github.lionblaze55.aquilo.data.TempUnit
import java.lang.reflect.Modifier
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The settings file and the settings screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SettingsTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val file get() = ctx.getSharedPreferences(SettingsStore.FILE, Context.MODE_PRIVATE)

    /** [s] with every single setting changed to something else. */
    private fun everythingChanged(s: AppSettings) = s.copy(
        tempUnit = other(s.tempUnit), windUnit = other(s.windUnit), pressureUnit = other(s.pressureUnit), precipUnit = other(s.precipUnit),
        distUnit = other(s.distUnit), aqiScale = other(s.aqiScale), useCurrentLocation = !s.useCurrentLocation, refreshHours = s.refreshHours + 2,
        statusBarTemp = !s.statusBarTemp, dailyNotification = !s.dailyNotification, dailyNotificationHour = s.dailyNotificationHour + 1,
        alertNotifications = !s.alertNotifications, showAlerts = !s.showAlerts, motion = other(s.motion), model = "gfs_seamless",
        onboarded = !s.onboarded, gadgetbridge = !s.gadgetbridge, moonMode = !s.moonMode, moonLover = !s.moonLover, checkUpdates = !s.checkUpdates,
    )

    /** The next value of an enum. */
    private inline fun <reified E : Enum<E>> other(v: E) = enumValues<E>().let { it[(v.ordinal + 1) % it.size] }

    /** Every field of [AppSettings] with its value. */
    private fun fields(s: AppSettings) = AppSettings::class.java.declaredFields
        .filter { !Modifier.isStatic(it.modifiers) }.associate { it.isAccessible = true; it.name to it.get(s) }

    /** What's changed comes back after the app restarts, for every field. */
    @Test fun everySettingIsSaved() {
        val before = SettingsStore(ctx).value
        val changed = everythingChanged(before)
        fields(changed).forEach { (name, value) ->
            assertNotEquals("Add \"$name\" to everythingChanged() in this test", fields(before)[name], value)
        }
        SettingsStore(ctx).update { changed }
        val after = fields(SettingsStore(ctx).value)
        fields(changed).forEach { (name, value) -> assertEquals("\"$name\" isn't saved. Add it to ALL_SETTINGS in data/Settings.kt", value,
            after[name]) }
    }

    /** No two settings share a key. */
    @Test fun keysAreUnique() = assertEquals(ALL_SETTINGS.size, ALL_SETTINGS.map { it.key }.toSet().size)

    /** Every row on the settings screen belongs to a real setting, and every setting has a row. */
    @Test fun everySettingHasARow() {
        SettingsStore(ctx).saveMissing()
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        val screen = (activity.fragmentManager.findFragmentById(android.R.id.content) as PreferenceFragment).preferenceScreen
        /** A group's rows, including those in groups inside it. */
        fun rows(g: PreferenceGroup): List<Preference> = (0 until g.preferenceCount).map { g.getPreference(it) }.flatMap { if (it is PreferenceGroup) rows(it) else listOf(it) }
        val shown = rows(screen).mapNotNull { it.key }.toSet()
        val known = ALL_SETTINGS.map { it.key }.toSet()
        assertEquals("Rows whose key isn't in ALL_SETTINGS", emptySet<String>(), shown - known)
        assertEquals("Settings without a row in settings/SettingsFragment.kt", setOf("onboarded"), known - shown)
    }

    /** A setting added by an app update is saved with its default, so its switch doesn't look off. */
    @Test fun newSettingsGetTheirDefault() {
        SettingsStore(ctx).update { it }
        file.edit().remove("checkUpdates").commit()
        SettingsStore(ctx).saveMissing()
        assertTrue(file.getBoolean("checkUpdates", false))
    }

    /** Unreadable values fall back to the default, and the old animation switch still counts. */
    @Test fun oldAndBrokenFiles() {
        file.edit().putString("temp", "KELVIN").putString("refreshHours", "often").putBoolean("animated", false).commit()
        val s = SettingsStore(ctx).value
        assertEquals(TempUnit.F, s.tempUnit)
        assertEquals(1, s.refreshHours)
        assertEquals(Motion.REDUCED, s.motion)
    }

    /** Units follow the phone's region. */
    @Test fun defaultsFollowTheRegion() {
        assertEquals(TempUnit.F, AppSettings.defaults(Locale.US).tempUnit)
        assertEquals(TempUnit.C, AppSettings.defaults(Locale.UK).tempUnit)
        assertEquals("mph", AppSettings.defaults(Locale.UK).windUnit.label)
        assertEquals("km/h", AppSettings.defaults(Locale.GERMANY).windUnit.label)
    }
}
