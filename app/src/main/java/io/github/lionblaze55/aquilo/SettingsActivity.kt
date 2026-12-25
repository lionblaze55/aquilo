/*
 * The window that holds the settings and About screens. The screens are in the settings folder.
 */
@file:Suppress("DEPRECATION")

package io.github.lionblaze55.aquilo

import android.app.Activity
import android.os.Bundle
import android.view.MenuItem
import io.github.lionblaze55.aquilo.settings.AboutFragment
import io.github.lionblaze55.aquilo.settings.SettingsFragment

/**
 * Settings use Android's own preference screens and theme, so they look like the phone's settings.
 * Android calls that part deprecated in favour of a library, but the library brings its own look.
 */
class SettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val about = intent.getBooleanExtra(EXTRA_ABOUT, false)
        title = if (about) "About Aquilo" else "Settings"
        actionBar?.setDisplayHomeAsUpEnabled(true)
        if (savedInstanceState == null) {
            fragmentManager.beginTransaction()
                .replace(android.R.id.content, if (about) AboutFragment() else SettingsFragment())
                .commit()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) { finish(); return true }
        return super.onOptionsItemSelected(item)
    }

    companion object {
        const val EXTRA_ABOUT = "about"
        const val EXTRA_ACTION = "action"
        const val ACTION_IMPORT = "import"
        const val ACTION_EXPORT = "export"
    }
}
