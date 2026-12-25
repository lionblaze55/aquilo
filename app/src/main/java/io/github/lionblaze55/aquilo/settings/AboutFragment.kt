/*
 * The About screen: version, where the data comes from, and licences.
 */
@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")

package io.github.lionblaze55.aquilo.settings

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.preference.Preference
import android.preference.PreferenceCategory
import android.preference.PreferenceFragment
import io.github.lionblaze55.aquilo.data.AppUpdater
import io.github.lionblaze55.aquilo.data.Licenses

/** About: version, data sources, licences and links. */
class AboutFragment : PreferenceFragment() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ctx = activity
        val screen = preferenceManager.createPreferenceScreen(ctx)
        preferenceScreen = screen
        /** Adds a group to the About screen. */
        fun cat(title: String) = PreferenceCategory(ctx).apply { this.title = title }.also { screen.addPreference(it) }
        /** Adds an About row that opens [url] when tapped, if given. */
        fun PreferenceCategory.item(title: String, summary: String, url: String? = null) = addPreference(Preference(ctx).apply {
            this.title = title; this.summary = summary
            url?.let { intent = Intent(Intent.ACTION_VIEW, Uri.parse(it)) }
        })
        cat("Aquilo").apply {
            item("Version ${AppUpdater.installedVersion(ctx)}",
                "Named for Aquilo, the Roman north wind. Free and open-source weather: no ads, no trackers, no accounts.")
        }
        cat("Data sources").apply {
            item("Open-Meteo", "Forecasts, air quality, pollen and city search · CC BY 4.0", "https://open-meteo.com/")
            item("National Weather Service", "Official US weather alerts", "https://www.weather.gov/")
            item("RainViewer", "Precipitation radar · weather data by RainViewer", "https://www.rainviewer.com/")
            item("NASA GIBS", "Live and true-colour satellite imagery, Black Marble base map", "https://earthdata.nasa.gov/gibs")
            item("OpenStreetMap Nominatim", "Place names when the system geocoder isn't available", "https://nominatim.org/")
            item("Solar System Scope", "Moon surface map · CC BY 4.0", "https://www.solarsystemscope.com/textures/")
        }
        cat("Open-source licences").apply {
            /** Adds a row that shows a licence. */
            fun notice(title: String, summary: String, text: String) = addPreference(Preference(ctx).apply {
                this.title = title; this.summary = summary
                setOnPreferenceClickListener {
                    AlertDialog.Builder(ctx).setTitle(title).setMessage(text).setPositiveButton(android.R.string.ok, null).show(); true
                }
            })
            notice("SunCalc", "BSD 2-Clause · sun and moon calculations", Licenses.SUNCALC)
            notice("Jetpack Compose, Glance, WorkManager", "Apache License 2.0", Licenses.APACHE)
        }
    }
}
