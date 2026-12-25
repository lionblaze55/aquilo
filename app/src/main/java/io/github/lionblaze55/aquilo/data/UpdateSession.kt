/*
 * What the update popup is doing. The popup itself is ui/UpdateDialog.kt.
 */
package io.github.lionblaze55.aquilo.data

import android.content.Context
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The update popup's state. It lives outside the screen so rotating the phone or leaving the app
 * doesn't lose the popup or a download that's under way.
 */
object UpdateSession {
    /**
     * What the popup shows. [release] is null when there's no popup. [file] is the finished
     * download and [opened] is true once the installer has been opened for it.
     */
    data class State(
        val release: AppUpdater.Release? = null,
        val downloading: Boolean = false,
        val progress: Float = 0f,
        val file: File? = null,
        val opened: Boolean = false,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var download: Job? = null

    /**
     * Looks for a new version if a check is due and no popup is waiting. A failed check (offline,
     * GitHub busy) is silent and is tried again the next time the app opens. When there is a new
     * version the wait only starts once the popup is closed.
     */
    suspend fun checkIfDue(ctx: Context, settings: AppSettings) {
        if (_state.value.release != null || !AppUpdater.shouldAutoCheck(ctx, settings)) return
        runCatching { AppUpdater.newer(ctx) }.onSuccess { r ->
            if (r == null) AppUpdater.markChecked(ctx) else _state.value = State(release = r)
        }
    }

    /** Shows the popup for [release]. */
    fun offer(release: AppUpdater.Release) { _state.value = State(release = release) }

    /** Downloads the release in the popup. */
    fun startDownload(ctx: Context) {
        val r = _state.value.release ?: return
        if (_state.value.downloading) return
        _state.value = State(release = r, downloading = true)
        val app = ctx.applicationContext
        download = scope.launch {
            val result = runCatching { AppUpdater.download(app, r) { p -> _state.update { it.copy(progress = p) } } }
            if (!isActive) return@launch
            _state.value = result.fold(
                { State(release = r, file = it) },
                { State(release = r, error = "Couldn't download the update. Check your connection and try again.") },
            )
        }
    }

    /** Opens the installer for the finished download, or explains why it can't. */
    fun install(ctx: Context) {
        val s = _state.value
        val f = s.file ?: return
        _state.value = when {
            !f.exists() -> State(release = s.release, error = "The download is gone. Try again.")
            AppUpdater.install(ctx, f) -> s.copy(opened = true)
            else -> State(release = s.release, error = "Couldn't open Android's installer. You can get the update from ${s.release?.pageUrl}")
        }
    }

    /** Closes the popup and waits a while before checking again. */
    fun dismiss(ctx: Context) {
        download?.cancel()
        _state.value = State()
        AppUpdater.markChecked(ctx)
    }
}
