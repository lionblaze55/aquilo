/*
 * Uses the whole app the way a person does: finds a city, then opens every screen and goes back.
 */
package io.github.lionblaze55.aquilo

import android.app.Application
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.lionblaze55.aquilo.data.Motion
import io.github.lionblaze55.aquilo.data.services.Http
import io.github.lionblaze55.aquilo.ui.sky.Landscape
import io.github.lionblaze55.aquilo.ui.tiles.TileKind
import org.junit.After
import org.junit.Assert.assertEquals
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
    @get:Rule val rule = createEmptyComposeRule()

    /** Starts the app with pretend services and default settings. */
    @Before fun setUp() {
        Http.fakeNet = { FakeServices.answer(it) }
        Landscape.synchronous = true
        startAquilo().onCreate()
        AquiloApp.settings.update { Fixture.settings.copy(onboarded = false, checkUpdates = false, motion = Motion.OFF) }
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
}
