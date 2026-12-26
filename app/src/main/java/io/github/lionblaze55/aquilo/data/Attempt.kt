/*
 * For work that may fail without anyone needing to know, like redrawing a widget.
 */
package io.github.lionblaze55.aquilo.data

import android.util.Log

/**
 * Runs [block] and carries on if it fails. The error goes to the log with [what] was being done, so
 * `adb logcat -s Aquilo` still shows it.
 */
inline fun attempt(what: String, block: () -> Unit) {
    runCatching(block).onFailure { Log.w("Aquilo", "Couldn't $what", it) }
}
