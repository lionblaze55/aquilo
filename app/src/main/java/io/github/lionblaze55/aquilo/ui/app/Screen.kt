/*
 * The screens in the app, and which ones are open.
 */
package io.github.lionblaze55.aquilo.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import io.github.lionblaze55.aquilo.ui.tiles.TileKind

/** The screens the app can show. To add one: a line here, in save() and restoreScreen(), and in ScreenContent() in AppRoot.kt. */
sealed interface Screen {
    /** The weather pages. */
    data object Home : Screen
    /** The saved places list. */
    data object Locations : Screen
    /** City search. */
    data object Search : Screen
    /** The first-run welcome screen. */
    data object Welcome : Screen
    /** Day details for one place, starting on day [index]. */
    data class Day(val placeId: String, val index: Int) : Screen
    /** The radar map, centred on a place. */
    data class Radar(val placeId: String) : Screen
    /** The full text of a place's weather alerts. */
    data class Alerts(val placeId: String) : Screen
    /** The moon view for a place (opened from the Moon card). */
    data class Moon(val placeId: String) : Screen
    /** A tile's page for a place. */
    data class Tile(val placeId: String, val kind: TileKind) : Screen
}

/** Writes a screen as text, so the open screens can be restored after the phone is turned. */
internal fun Screen.save(): String = when (this) {
    Screen.Home -> "home"
    Screen.Locations -> "locations"
    Screen.Search -> "search"
    Screen.Welcome -> "welcome"
    is Screen.Day -> "day|$index|$placeId"
    is Screen.Radar -> "radar||$placeId"
    is Screen.Alerts -> "alerts||$placeId"
    is Screen.Moon -> "moon||$placeId"
    is Screen.Tile -> "detail|${kind.name}|$placeId"
}

/** Reads a screen written by [save]. Anything unknown is the home screen. */
internal fun restoreScreen(s: String): Screen {
    val p = s.split("|", limit = 3)
    val id = p.getOrElse(2) { "" }
    return when (p[0]) {
        "locations" -> Screen.Locations
        "search" -> Screen.Search
        "welcome" -> Screen.Welcome
        "day" -> Screen.Day(id, p[1].toIntOrNull() ?: 0)
        "radar" -> Screen.Radar(id)
        "alerts" -> Screen.Alerts(id)
        "moon" -> Screen.Moon(id)
        "detail" -> TileKind.entries.firstOrNull { it.name == p[1] }?.let { Screen.Tile(id, it) } ?: Screen.Home
        else -> Screen.Home
    }
}

/** The open screens, the visible one last. Kept when the phone is turned. */
internal class Navigator(open: List<Screen>) {
    private val stack = open.toMutableStateList()
    /** Which way the last change went, for the animation. */
    var forward by mutableStateOf(true); private set
    val current: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    /** Opens a screen on top. A quick double tap only opens it once. */
    fun open(s: Screen) { if (current != s) { forward = true; stack.add(s) } }

    /** Goes back one screen. */
    fun back() { if (canGoBack) { forward = false; stack.removeAt(stack.lastIndex) } }

    /** Closes [s] if it's the one on top. */
    fun close(s: Screen) { if (current == s) back() }

    /** Goes back to the weather. */
    fun home() { forward = false; while (stack.size > 1) stack.removeAt(stack.lastIndex) }

    /** Leaves the welcome screen for the weather, with [then] on top of it. */
    fun leaveWelcome(then: Screen? = null) { forward = true; stack.clear(); stack.add(Screen.Home); if (then != null) stack.add(then) }

    companion object {
        /** Saves the open screens as text. */
        val Saver = listSaver<Navigator, String>({ nav -> nav.stack.map { it.save() } }, { saved -> Navigator(saved.map(::restoreScreen)) })
    }
}
