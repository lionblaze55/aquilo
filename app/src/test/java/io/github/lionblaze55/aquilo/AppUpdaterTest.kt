/*
 * Checks the updater's version comparison and how it tidies GitHub release notes.
 */
package io.github.lionblaze55.aquilo

import io.github.lionblaze55.aquilo.data.AppUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Version comparison and release notes. */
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
}
