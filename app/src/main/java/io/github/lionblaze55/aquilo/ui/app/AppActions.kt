/*
 * What the main screen can start: other screens, Settings, backups and the questions for permission.
 */
package io.github.lionblaze55.aquilo.ui.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.lionblaze55.aquilo.SettingsActivity
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Backup
import io.github.lionblaze55.aquilo.data.LocationHelper
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.ui.MainViewModel
import io.github.lionblaze55.aquilo.ui.home.HomeActions
import io.github.lionblaze55.aquilo.work.Notifier
import kotlinx.coroutines.launch

/** Everything the main screen and its menu can open. */
@Composable
internal fun rememberHomeActions(vm: MainViewModel, nav: Navigator): HomeActions {
    val ctx = LocalContext.current
    /** Opens Settings, or its About page. */
    fun settings(about: Boolean) = ctx.startActivity(Intent(ctx, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_ABOUT, about))
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { file ->
        if (file != null) Backup.export(ctx, file)
            .onSuccess { ctx.toast("Settings and $it locations exported") }
            .onFailure { ctx.toast("Couldn't export: ${it.message}") }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) Backup.import(ctx, file)
            .onSuccess { ctx.toast("Settings restored" + if (it > 0) " with $it locations" else ""); vm.refreshAll(false) }
            .onFailure { ctx.toast("Couldn't import: ${it.message}") }
    }
    return HomeActions(
        openLocations = { nav.open(Screen.Locations) },
        openSettings = { settings(about = false) },
        openAbout = { settings(about = true) },
        openSearch = { nav.open(Screen.Search) },
        openDay = { id, day -> nav.open(Screen.Day(id, day)) },
        openRadar = { nav.open(Screen.Radar(it)) },
        openAlerts = { nav.open(Screen.Alerts(it)) },
        openMoon = { nav.open(Screen.Moon(it)) },
        openTile = { id, kind -> nav.open(Screen.Tile(id, kind)) },
        importSettings = { import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
        exportSettings = { export.launch("aquilo-settings.json") },
    )
}

/** Shows a short message at the bottom of the screen. */
private fun Context.toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

/**
 * Asks to use the phone's location, if that's not allowed yet, and passes the answer to the view
 * model and to [then]. Use it in AppRoot, so the question outlives the screen that asked it.
 */
@Composable
internal fun rememberLocationRequest(vm: MainViewModel, then: (allowed: Boolean) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    /** What happens after the user's answer. */
    fun answer(allowed: Boolean) { vm.onLocationPermission(allowed); then(allowed) }
    val dialog = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers -> answer(answers.values.any { it }) }
    return {
        if (LocationHelper.hasPermission(ctx)) answer(true)
        else dialog.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
    }
}

/**
 * Asks to show notifications when one is turned on that needs it, once the main screen is there
 * ([onHome]). Weather warnings are on from the start, so without this they'd silently never arrive.
 */
@Composable
internal fun AskForNotifications(vm: MainViewModel, settings: AppSettings, places: List<Place>, onHome: Boolean) {
    val ctx = LocalContext.current
    // Kept when the phone is turned, so the question isn't asked again while it's still open.
    var asked by rememberSaveable { mutableStateOf(false) }
    val dialog = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onNotificationPermission(it) }
    val needed = onHome && !asked && Notifier.isWanted(settings, places) && !Notifier.hasPermission(ctx)
    LaunchedEffect(needed) {
        if (needed) { asked = true; dialog.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
}
