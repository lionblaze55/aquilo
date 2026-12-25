/*
 * Checks the updater's version comparison and how it tidies GitHub release notes.
 */
package io.github.lionblaze55.aquilo

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.lionblaze55.aquilo.data.AppUpdater
import io.github.lionblaze55.aquilo.data.UpdateSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Version comparison and release notes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AppUpdaterTest {
    /** Versions compare number by number, so 1.10 is newer than 1.9. */
    @Test fun newer() {
        assertTrue(AppUpdater.isNewer("v1.4.0", "1.3.6"))
        assertTrue(AppUpdater.isNewer("1.10.0", "1.9.9"))
        assertTrue(AppUpdater.isNewer("1.3.6.1", "1.3.6"))
        assertFalse(AppUpdater.isNewer("1.3.6", "1.3.6"))
        assertFalse(AppUpdater.isNewer("v1.3.5", "1.3.6"))
    }

    /** Wrapped changelog lines are joined, bullets tidied and the install footer dropped. */
    @Test fun notes() {
        val body = "- Fixed the app crashing in the background. Since 1.3.1 the widgets' redraw crashed\n" +
            "  each time it ran.\n- **Faster** widgets.\n\n\n**Install:** download `Aquilo.apk` on your phone"
        assertEquals("• Fixed the app crashing in the background. Since 1.3.1 the widgets' redraw crashed each time it ran.\n• Faster widgets.",
            AppUpdater.cleanNotes(body))
    }

    /** A check isn't due again right after the popup is closed, and never when it's turned off. */
    @Test fun closingThePopupStartsTheWait() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val on = Fixture.settings.copy(checkUpdates = true)
        assertTrue(AppUpdater.shouldAutoCheck(ctx, on))
        assertFalse(AppUpdater.shouldAutoCheck(ctx, on.copy(checkUpdates = false)))
        UpdateSession.offer(AppUpdater.Release("9.0.0", "", "", "", 0))
        UpdateSession.dismiss(ctx)
        assertFalse(AppUpdater.shouldAutoCheck(ctx, on))
        assertEquals(null, UpdateSession.state.value.release)
    }
}
