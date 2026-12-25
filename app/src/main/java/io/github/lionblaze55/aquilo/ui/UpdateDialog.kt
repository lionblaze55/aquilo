/*
 * The update popup. When the app opens and AppUpdater finds a newer release on GitHub, this
 * shows what's new with three choices:
 *   Update             downloads the APK with a progress bar, then opens Android's installer
 *                      (the button turns into Install in case it was closed);
 *   Later              closes it until the next check (at most every 6 hours);
 *   Don't show again   turns off checking on open, until it's turned back on in Settings.
 */
package io.github.lionblaze55.aquilo.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withResumed
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.AppUpdater
import io.github.lionblaze55.aquilo.data.UpdateSession

/** The popup's background: the same deep blue as the moon panels. */
private val DialogFill = Color(0xFF15203B)

/**
 * Checks for an update each time the app comes to the front, if [settings] allow it, and shows the
 * popup when there is one. [disableChecks] turns the setting off ("Don't show again"). The state
 * is in [UpdateSession], so the popup survives a rotation.
 */
@Composable
fun UpdatePrompt(settings: AppSettings, disableChecks: () -> Unit) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by UpdateSession.state.collectAsState()
    LaunchedEffect(lifecycle, settings.onboarded, settings.checkUpdates) {
        if (settings.onboarded) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { UpdateSession.checkIfDue(ctx, settings) }
    }
    // Open the installer once the download is done. Android blocks that from the background, so
    // it waits until the app is on screen.
    LaunchedEffect(lifecycle, state.file) {
        if (state.file != null && !state.opened) lifecycle.withResumed { UpdateSession.install(ctx) }
    }
    val r = state.release ?: return
    /** Closes the popup until the next check. */
    fun close() = UpdateSession.dismiss(ctx)
    Dialog(onDismissRequest = { if (!state.downloading) close() }, properties = DialogProperties(dismissOnClickOutside = !state.downloading)) {
        UpdateCard(
            r, AppUpdater.installedVersion(ctx), showNever = true, state.downloading, state.progress, state.error,
            onDismiss = ::close,
            onNever = {
                disableChecks(); close()
                Toast.makeText(ctx, "You can check for updates in Settings", Toast.LENGTH_LONG).show()
            },
            onUpdate = { if (state.file != null) UpdateSession.install(ctx) else UpdateSession.startDownload(ctx) },
            ready = state.file != null,
        )
    }
}

/** What the popup shows. Kept separate from the dialog window so tests can draw it. */
@Composable
fun UpdateCard(
    r: AppUpdater.Release, installed: String, showNever: Boolean, downloading: Boolean, progress: Float, error: String?,
    onDismiss: () -> Unit, onNever: () -> Unit, onUpdate: () -> Unit, ready: Boolean = false,
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(DialogFill).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Update available", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium)
        Text("Aquilo ${r.version} is ready. You have $installed.", color = TextDim, fontSize = 15.sp)
        if (r.notes.isNotBlank()) {
            Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                Text(r.notes, color = Color.White, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
        when {
            downloading -> {
                LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().padding(top = 4.dp), color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.2f))
                Text("Downloading… ${(progress * 100).toInt()}%", color = TextDim, fontSize = 13.sp)
            }
            ready -> Text("Downloaded and ready to install.", color = TextDim, fontSize = 13.sp)
            error != null -> Text(error, color = Color(0xFFFFB4A8), fontSize = 14.sp)
        }
        if (!downloading) {
            Button(
                onClick = onUpdate,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentBlue, contentColor = Color.White),
            ) { Text(if (ready) "Install" else if (error != null) "Try again" else "Update", fontSize = 16.sp) }
            Row(Modifier.fillMaxWidth()) {
                if (showNever) TextButton(onClick = onNever) { Text("Don't show again", color = TextDim) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Later", color = Color.White) }
            }
        }
    }
}
