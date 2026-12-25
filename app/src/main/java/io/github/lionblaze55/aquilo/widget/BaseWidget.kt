/*
 * What every widget does: load its data, draw its background and open the app when tapped.
 */
package io.github.lionblaze55.aquilo.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.lionblaze55.aquilo.MainActivity
import io.github.lionblaze55.aquilo.settings.action
import io.github.lionblaze55.aquilo.ui.radar.Frame

/**
 * Shared setup for every Aquilo widget: exact sizing, loading the data, the background and the
 * tap-to-open action. Subclasses only draw [Body].
 */
abstract class BaseWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    // If drawing a widget ever fails, say why in the log (adb logcat -s AquiloWidget) before Glance
    // shows its error layout, so a broken widget can be diagnosed instead of guessed at.
    override fun onCompositionError(context: Context, glanceId: GlanceId, appWidgetId: Int, throwable: Throwable) {
        Log.e("AquiloWidget", "Widget $appWidgetId (${javaClass.simpleName}) failed to draw", throwable)
        super.onCompositionError(context, glanceId, appWidgetId, throwable)
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(0)
        provideContent {
            // Reading the revision ties this content to it: when WidgetUpdater bumps it, the
            // widget is recomposed and load() re-reads settings and weather.
            @Suppress("UNUSED_VARIABLE") val revision = currentState(RevisionKey)
            val size = LocalSize.current
            Frame(load(context, appWidgetId, size))
        }
    }

    /**
     * The widget's outer box: background, rounded corners and tap to open the app, or a prompt to
     * open Aquilo when there's nothing to show yet.
     */
    @Composable
    private fun Frame(d: WidgetData?) {
        // Opens the app on this widget's own place. The address is unique per place so Android
        // keeps a separate tap action for each widget instead of reusing the first one.
        val ctx = LocalContext.current
        val open = if (d == null) actionStartActivity<MainActivity>() else androidx.glance.appwidget.action.actionStartActivity(
            Intent(ctx, MainActivity::class.java)
                .setData(Uri.parse("aquilo://place/" + Uri.encode(d.b.place.id)))
                .putExtra(MainActivity.EXTRA_PLACE, d.b.place.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        // appWidgetBackground() tags the root as the widget's background. Launchers read that tag to
        // round the widget with their own radius, so the corners match the launcher's outline.
        // cornerRadius() covers launchers that don't, using the system's widget radius.
        val round = if (Build.VERSION.SDK_INT >= 31)
            GlanceModifier.appWidgetBackground().cornerRadius(android.R.dimen.system_app_widget_background_radius)
        else GlanceModifier
        if (d == null) {
            Box(
                GlanceModifier.fillMaxSize().then(round).background(ColorProvider(Color(0xFF2A62B5))).clickable(open).padding(16.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Open Aquilo to add a location",
                style = TextStyle(color = ColorProvider(Color.White), fontSize = 14.sp, textAlign = TextAlign.Center)) }
            return
        }
        val base = GlanceModifier.fillMaxSize().then(round).clickable(open)
        Box(if (d.bg != null) base.background(ImageProvider(d.bg), ContentScale.FillBounds) else base) { Body(d) }
    }

    /** The widget's own layout, drawn inside [Frame]. */
    @Composable
    internal abstract fun Body(d: WidgetData)
}
