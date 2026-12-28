/*
 * Uses the whole app the way a person does: finds a city, then opens every screen and goes back.
 */
package io.github.lionblaze55.aquilo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.platform.app.InstrumentationRegistry
import io.github.lionblaze55.aquilo.data.Place
import android.app.Application
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Motion
import io.github.lionblaze55.aquilo.data.services.Http
import io.github.lionblaze55.aquilo.ui.sky.Landscape
import io.github.lionblaze55.aquilo.ui.tiles.TileKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A walk through the app with pretend weather services. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h860dp-xhdpi")
class AppTest {
    @get:Rule(order = 0) val jobs = BackgroundJobs()
    @get:Rule(order = 1) val rule = createEmptyComposeRule()

    /** Starts the app with pretend services and default settings. */
    @Before fun setUp() {
        Http.fakeNet = { FakeServices.answer(it) }
        Landscape.synchronous = true
        standInApp().onCreate()
        // The other test's places are still there, since both use the same app.
        AquiloApp.places.run { remove(saved.value.map { it.id }.toSet()) }
        AquiloApp.settings.update { Fixture.settings.copy(onboarded = false, checkUpdates = false, motion = Motion.OFF) }
        // Otherwise the question about notifications comes up. It has tests of its own below.
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(NOTIFICATIONS)
    }

    /** Puts the real network back. */
    @After fun tearDown() { Http.fakeNet = null }

    /** Waits until something is on screen. */
    private fun waitFor(what: SemanticsMatcher) = rule.waitUntil(15_000) { rule.onAllNodes(what).fetchSemanticsNodes().isNotEmpty() }

    /** Opens something by tapping [text] on the main screen, checks that [expect] shows, and goes back. */
    private fun visit(text: String, expect: SemanticsMatcher) {
        rule.onAllNodesWithText(text).onFirst().performScrollTo().performClick()
        waitFor(expect)
        rule.onAllNodes(hasContentDescription("Back")).onFirst().performClick()
        waitFor(hasText("Hourly forecast"))
    }

    /** From the welcome screen to every page and back. */
    @Test fun everyScreenOpens() {
        ActivityScenario.launch(MainActivity::class.java).use {
            // Welcome, then search for a city and add it.
            waitFor(hasText("Search for a city instead"))
            rule.onNodeWithText("Search for a city instead").performClick()
            waitFor(hasSetTextAction())
            rule.onNode(hasSetTextAction()).performTextInput("Oswego")
            waitFor(hasText("New York", substring = true))
            rule.onAllNodesWithText("New York", substring = true).onFirst().performClick()
            waitFor(hasText("Hourly forecast"))
            assertEquals(listOf("Oswego"), AquiloApp.places.saved.value.map { it.name })

            // Every tile and card with a page of its own.
            TileKind.entries.forEach { kind -> visit(kind.title, hasText("hrough the day", substring = true) or hasText("No forecast right now")) }
            visit("Tomorrow", hasText("Daily details", substring = true))
            visit("Radar & satellite map", hasText("Weather data by RainViewer", substring = true))
            visit("Moon", hasText("Slide to see the moon", substring = true))

            // The phone is turned: the open page stays open.
            rule.onAllNodesWithText("Wind").onFirst().performScrollTo().performClick()
            waitFor(hasText("Direction and strength"))
            it.recreate()
            waitFor(hasText("Direction and strength"))
            rule.onAllNodes(hasContentDescription("Back")).onFirst().performClick()

            // The menu, the list of places and Settings.
            waitFor(hasContentDescription("Locations and menu"))
            rule.onAllNodes(hasContentDescription("Locations and menu")).onFirst().performClick()
            waitFor(hasText("Manage locations"))
            rule.onNodeWithText("Manage locations").performClick()
            waitFor(hasContentDescription("Add location"))
            rule.onAllNodes(hasContentDescription("Back")).onFirst().performClick()
            rule.onAllNodes(hasContentDescription("Locations and menu")).onFirst().performClick()
            waitFor(hasText("About Aquilo"))
            rule.onNodeWithText("About Aquilo").performClick()
            rule.waitForIdle()
            val app = ApplicationProvider.getApplicationContext<Application>()
            assertEquals(SettingsActivity::class.java.name, shadowOf(app).nextStartedActivity?.component?.className)

        }
    }

    /** Waits until the main screen shows this place. The other pages exist too, just off to the side. */
    private fun waitForPlace(name: String) = rule.waitUntil(15_000) {
        rule.onAllNodes(hasContentDescription("Locations and menu")).fetchSemanticsNodes().isNotEmpty() &&
            rule.onAllNodes(hasText(name)).fetchSemanticsNodes().any { it.boundsInRoot.width > 0 && it.boundsInRoot.left in 0f..799f }
    }

    /** The list of places and a tapped widget both lead to the right city, whatever is open. */
    @Test fun theRightCityOpens() {
        AquiloApp.settings.update { it.copy(onboarded = true, useCurrentLocation = false) }
        listOf("Columbus", "Oswego", "Denver").forEachIndexed { i, name -> AquiloApp.places.add(Place("om_$i", name, "", "United States", "US", 40.0 + i, -80.0 - i)) }
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            waitForPlace("Columbus")
            rule.onAllNodes(hasContentDescription("Locations and menu")).onFirst().performClick()
            waitFor(hasText("Manage locations"))
            rule.onNodeWithText("Manage locations").performClick()
            waitFor(hasText("Denver"))
            rule.onAllNodesWithText("Denver").onFirst().performClick()
            waitForPlace("Denver")
            // Another screen is open when the widget is tapped.
            rule.onAllNodes(hasContentDescription("Search for a city")).onFirst().performClick()
            waitFor(hasSetTextAction())
            app.onActivity { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, Intent().putExtra(MainActivity.EXTRA_PLACE, "om_1")) }
            waitForPlace("Oswego")
        }
    }

    /** Where [text] is on screen, from the top. */
    private fun heightOf(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().first().positionInRoot.y

    /** Starts the app on a scrolled down main screen, and checks that it's still there after every page. */
    private fun checkPlaceIsKept(moonMode: Boolean) {
        AquiloApp.settings.update { it.copy(onboarded = true, useCurrentLocation = false, moonMode = moonMode) }
        listOf("Columbus", "Oswego").forEachIndexed { i, name -> AquiloApp.places.add(Place("om_$i", name, "", "United States", "US", 40.0 + i, -80.0 - i)) }
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            waitForPlace("Columbus")
            waitFor(hasText("Hourly forecast"))
            val top = heightOf("Hourly forecast")
            TileKind.entries.forEach { kind ->
                rule.onAllNodesWithText(kind.title).onFirst().performScrollTo()
                val before = heightOf(kind.title)
                rule.onAllNodesWithText(kind.title).onFirst().performClick()
                waitFor(hasText("hrough the day", substring = true) or hasText("No forecast right now"))
                // Turning the phone in between doesn't lose it either.
                if (kind == TileKind.WIND) app.recreate()
                rule.onAllNodes(hasContentDescription("Back")).onFirst().performClick()
                waitFor(hasText("Hourly forecast"))
                assertEquals("${kind.title} moved", before, heightOf(kind.title), 1f)
            }
            // The menu is closed after coming back from a screen it opened, and the page hasn't moved.
            val before = heightOf("Hourly forecast")
            assertNotEquals(top, before, 1f)
            rule.onAllNodes(hasContentDescription("Locations and menu")).onFirst().performClick()
            waitFor(hasText("Manage locations"))
            rule.onNodeWithText("Manage locations").performClick()
            waitFor(hasContentDescription("Add location"))
            rule.onAllNodes(hasContentDescription("Back")).onFirst().performClick()
            waitFor(hasText("Hourly forecast"))
            assertEquals(before, heightOf("Hourly forecast"), 1f)
            assertTrue("The menu is still open", rule.onAllNodesWithText("Manage locations").fetchSemanticsNodes().all { it.positionInRoot.x < 0 })
            // Picking a city from the list shows it from the top.
            rule.onAllNodes(hasContentDescription("Locations and menu")).onFirst().performClick()
            rule.onNodeWithText("Manage locations").performClick()
            waitFor(hasContentDescription("Add location"))
            rule.onAllNodesWithText("Columbus").onFirst().performClick()
            waitForPlace("Columbus")
            waitFor(hasText("Hourly forecast"))
            assertEquals(top, heightOf("Hourly forecast"), 1f)
            // So does a tapped widget while another page is open.
            rule.onAllNodesWithText("Wind").onFirst().performScrollTo().performClick()
            waitFor(hasText("Direction and strength"))
            app.onActivity { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, Intent().putExtra(MainActivity.EXTRA_PLACE, "om_0")) }
            waitForPlace("Columbus")
            waitFor(hasText("Hourly forecast"))
            assertEquals(top, heightOf("Hourly forecast"), 1f)
        }
    }

    /** Going back to the main screen shows the same part of it as before. */
    @Test fun goingBackKeepsYourPlace() = checkPlaceIsKept(moonMode = false)

    /** The same with the big moon at the top. */
    @Test fun goingBackKeepsYourPlaceInMoonMode() = checkPlaceIsKept(moonMode = true)

    /**
     * Opens the app without permission for notifications, on a place in [country] and with [settings].
     * Gives the answer [allow] if the app asks, and returns whether it did.
     */
    @Suppress("DEPRECATION") // How Android itself still hands over the answer.
    private fun askedForNotifications(country: String, allow: Boolean, settings: (AppSettings) -> AppSettings = { it }): Boolean {
        val app = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        app.denyPermissions(NOTIFICATIONS)
        AquiloApp.settings.update { settings(it.copy(onboarded = true, useCurrentLocation = false)) }
        AquiloApp.places.add(Place("om_1", "Oswego", "", "", country, 43.45, -76.5))
        var asked = false
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor(hasText("Hourly forecast"))
            scenario.onActivity { activity ->
                val question = shadowOf(activity).lastRequestedPermission ?: return@onActivity
                asked = NOTIFICATIONS in question.requestedPermissions
                if (allow) app.grantPermissions(NOTIFICATIONS)
                activity.onRequestPermissionsResult(question.requestCode, question.requestedPermissions,
                    intArrayOf(if (allow) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED))
            }
            rule.waitForIdle()
        }
        return asked
    }

    /** Warnings are on from the start, so the app asks if it may show them. */
    @Test fun asksToShowWarnings() {
        assertTrue(askedForNotifications("US", allow = true))
        assertTrue(AquiloApp.settings.value.alertNotifications)
    }

    /** After a no the switches in Settings are off, so they don't promise something that won't come. */
    @Test fun aNoTurnsTheSwitchesOff() {
        assertTrue(askedForNotifications("US", allow = false) { it.copy(dailyNotification = true, statusBarTemp = true) })
        AquiloApp.settings.value.run { assertEquals(listOf(false, false, false), listOf(alertNotifications, dailyNotification, statusBarTemp)) }
        // It isn't asked again, since there's nothing left to show.
        assertFalse(askedForNotifications("US", allow = false))
    }

    /** There are only warnings for the US, so elsewhere there's nothing to ask for until another notification is on. */
    @Test fun onlyAsksWhenItMatters() {
        assertFalse(askedForNotifications("CA", allow = true))
        assertTrue(AquiloApp.settings.value.alertNotifications)
        assertTrue(askedForNotifications("CA", allow = true) { it.copy(dailyNotification = true) })
    }

    private companion object {
        const val NOTIFICATIONS = Manifest.permission.POST_NOTIFICATIONS
    }
}
