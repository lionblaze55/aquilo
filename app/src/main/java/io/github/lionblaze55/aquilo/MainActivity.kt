/*
 * The app's window. The screens inside it start at ui/app/AppRoot.kt.
 */
package io.github.lionblaze55.aquilo

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.github.lionblaze55.aquilo.ui.AquiloTheme
import io.github.lionblaze55.aquilo.ui.MainViewModel
import io.github.lionblaze55.aquilo.ui.app.AppRoot
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The app's only activity. Holds the screen stack, system bar styling and permission requests;
 * the screens are Compose (settings are a separate activity, see SettingsActivity).
 */
class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val openPlace = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        // Only on a real launch. After a rotation Android hands over the same intent again, which
        // would jump back to the widget's place.
        if (savedInstanceState == null) handleIntent(intent)
        setContent { AquiloTheme { AppRoot(vm, openPlace) { lightContent -> setBars(lightContent) } } }
        // Hold the first frame until cached weather and its skies are ready (at most ~0.8 s), so the
        // app appears complete instead of assembling itself on screen.
        val content = findViewById<View>(android.R.id.content)
        val start = SystemClock.uptimeMillis()
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val go = vm.ready.value || SystemClock.uptimeMillis() - start > 800
                if (go) content.viewTreeObserver.removeOnPreDrawListener(this)
                else content.postDelayed({ content.invalidate() }, 16)
                return go
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Opens the place a notification or widget pointed at. */
    private fun handleIntent(i: Intent?) {
        i?.getStringExtra(EXTRA_PLACE)?.let { openPlace.value = it }
    }

    /** White status and navigation bar icons over the sky, or automatic ones on list screens. */
    private fun setBars(onWeather: Boolean) {
        if (onWeather) enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        else enableEdgeToEdge(
            SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
    }

    companion object {
        const val EXTRA_PLACE = "place_id"
    }
}
