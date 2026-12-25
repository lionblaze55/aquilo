package io.github.lionblaze55.aquilo

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.test.core.app.ApplicationProvider
import io.github.lionblaze55.aquilo.widget.*
import io.github.lionblaze55.aquilo.widget.AllWidgets
import io.github.lionblaze55.aquilo.widget.AquiloWidgetReceiver
import io.github.lionblaze55.aquilo.widget.BaseWidget
import io.github.lionblaze55.aquilo.widget.CompactWidget
import io.github.lionblaze55.aquilo.widget.DailyWidget
import io.github.lionblaze55.aquilo.widget.ForecastWidget
import io.github.lionblaze55.aquilo.widget.MiniWidget
import io.github.lionblaze55.aquilo.widget.StripWidget
import io.github.lionblaze55.aquilo.widget.SummaryWidget
import io.github.lionblaze55.aquilo.widget.WideWidget
import io.github.lionblaze55.aquilo.widget.WidgetBg
import io.github.lionblaze55.aquilo.widget.WidgetConfig
import io.github.lionblaze55.aquilo.widget.widgetData
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every widget through the real Glance-to-RemoteViews path and saves PNGs, and checks the
 * widget picker previews inflate (a layout the launcher can't inflate shows "Can't load widget").
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi", application = android.app.Application::class)
class WidgetRenderTest {
    @get:org.junit.Rule val clock = StoppedClock()
    private val ctx get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    /** Renders [widget] at a size with settings and weather, the way a launcher would, to a bitmap. */
    private fun render(widget: BaseWidget, wDp: Int, hDp: Int, cfg: WidgetConfig, code: Int, night: Boolean): Bitmap {
        val b = Fixture.bundle(code, !night)
        val size = DpSize(wDp.dp, hDp.dp)
        val d = widgetData(ctx, b, Fixture.settings, cfg, size)
        val rv = runBlocking {
            GlanceRemoteViews().compose(ctx, size) {
                val base = GlanceModifier.fillMaxSize()
                Box(if (d.bg != null) base.background(ImageProvider(d.bg!!), ContentScale.FillBounds) else base) { widget.Body(d) }
            }.remoteViews
        }
        val parent = FrameLayout(ctx)
        val v = rv.apply(ctx, parent)
        val dens = ctx.resources.displayMetrics.density
        val wPx = (wDp * dens).toInt(); val hPx = (hDp * dens).toInt()
        v.measure(View.MeasureSpec.makeMeasureSpec(wPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hPx, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, wPx, hPx)
        val bmp = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        return bmp
    }

    /** Every widget, in each background, day and night, compared with the saved picture. */
    @Test
    fun widgets() {
        val dens = ctx.resources.displayMetrics.density
        val items = listOf(
            Triple(CompactWidget() as BaseWidget, 170 to 170, WidgetConfig(null, WidgetBg.WEATHER, 100)),
            Triple(SummaryWidget(), 170 to 170, WidgetConfig(null, WidgetBg.WEATHER, 100)),
            Triple(SummaryWidget(), 170 to 170, WidgetConfig(null, WidgetBg.DARK, 100)),
            Triple(CompactWidget(), 170 to 170, WidgetConfig(null, WidgetBg.LIGHT, 100)),
            Triple(StripWidget(), 360 to 80, WidgetConfig(null, WidgetBg.DARK, 75)),
            Triple(MiniWidget(), 76 to 76, WidgetConfig(null, WidgetBg.WEATHER, 100)),
            Triple(MiniWidget(), 76 to 76, WidgetConfig(null, WidgetBg.DARK, 100)),
            Triple(MiniWidget(), 110 to 110, WidgetConfig(null, WidgetBg.LIGHT, 100)),
            Triple(WideWidget(), 360 to 180, WidgetConfig(null, WidgetBg.WEATHER, 100)),
            Triple(DailyWidget(), 360 to 180, WidgetConfig(null, WidgetBg.NONE, 100)),
            Triple(ForecastWidget(), 360 to 380, WidgetConfig(null, WidgetBg.WEATHER, 85)),
        )
        val codes = listOf(2, 2, 0, 2, 63, 0, 63, 2, 2, 3, 2)
        val bmps = items.mapIndexed { i, (w, sz, cfg) -> render(w, sz.first, sz.second, cfg, codes[i], i == 2 || i == 6) }
        val pad = (14 * dens).toInt()
        val width = (400 * dens).toInt()
        // Layout: the 2×2s in pairs, then the rest stacked.
        val rows = listOf(listOf(0, 1), listOf(2, 3), listOf(4), listOf(5, 6, 7), listOf(8), listOf(9), listOf(10))
        val height = rows.sumOf { r -> r.maxOf { bmps[it].height } + pad } + pad
        val sheet = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet)
        val p = android.graphics.Paint().apply {
            shader = android.graphics.LinearGradient(0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(0xFF6D7F9C.toInt(), 0xFFB79486.toInt(), 0xFF3E5470.toInt()), null, android.graphics.Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
        var y = pad
        rows.forEach { r ->
            var x = pad
            r.forEach { c.drawBitmap(bmps[it], x.toFloat(), y.toFloat(), null); x += bmps[it].width + pad }
            y += r.maxOf { bmps[it].height } + pad
        }
        Screens.check("13_widgets", sheet)
    }

    /**
     * The widget picker shows these layouts through RemoteViews, which only allows certain view
     * types (no plain <View>). If one fails here, the picker shows "Can't load widget".
     */
    @Test
    fun pickerPreviewsInflate() {
        val ids = listOf(
            io.github.lionblaze55.aquilo.R.layout.widget_preview_mini, io.github.lionblaze55.aquilo.R.layout.widget_preview_compact, io.github.lionblaze55.aquilo.R.layout.widget_preview_summary,
            io.github.lionblaze55.aquilo.R.layout.widget_preview_strip, io.github.lionblaze55.aquilo.R.layout.widget_preview_wide,
            io.github.lionblaze55.aquilo.R.layout.widget_preview_daily, io.github.lionblaze55.aquilo.R.layout.widget_preview_forecast,
        )
        ids.forEach { id ->
            android.widget.RemoteViews(ctx.packageName, id).apply(ctx, android.widget.FrameLayout(ctx))
        }
    }

    /** Every widget in the manifest is redrawn after a refresh, and the other way round. */
    @Test fun everyWidgetIsListed() {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_RECEIVERS)
        val inManifest = info.receivers.orEmpty().map { Class.forName(it.name) }.filter { AquiloWidgetReceiver::class.java.isAssignableFrom(it) }
            .map { (it.getDeclaredConstructor().newInstance() as AquiloWidgetReceiver).glanceAppWidget.javaClass.simpleName }
        assertEquals("AllWidgets in Widgets.kt and the receivers in AndroidManifest.xml", inManifest.sorted(),
            AllWidgets.map { it.javaClass.simpleName }.sorted())
    }
}
