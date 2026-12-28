/*
 * Draws every widget in several sizes, and their previews in the widget picker, to catch ones that show
 * "Can't load widget".
 */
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
                Box(if (d.bg != null) base.background(ImageProvider(d.bg), ContentScale.FillBounds) else base) { widget.Body(d) }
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

    /** One widget in the picture: its size in dp, its background, and the weather it shows. */
    private class Sample(val widget: BaseWidget, val width: Int, val height: Int, val bg: WidgetBg, val opacity: Int = 100,
        val code: Int = 2, val night: Boolean = false)

    /** The widgets in the picture, row by row. Add a new one here. [Sample.code] is a weather code from Conditions.kt. */
    private val samples = listOf(
        listOf(Sample(CompactWidget(), 170, 170, WidgetBg.WEATHER), Sample(SummaryWidget(), 170, 170, WidgetBg.WEATHER)),
        listOf(Sample(SummaryWidget(), 170, 170, WidgetBg.DARK, code = 0, night = true), Sample(CompactWidget(), 170, 170, WidgetBg.LIGHT)),
        listOf(Sample(StripWidget(), 360, 80, WidgetBg.DARK, opacity = 75, code = 63)),
        listOf(Sample(MiniWidget(), 76, 76, WidgetBg.WEATHER, code = 0), Sample(MiniWidget(), 76, 76, WidgetBg.DARK, code = 63, night = true),
            Sample(MiniWidget(), 110, 110, WidgetBg.LIGHT)),
        listOf(Sample(WideWidget(), 360, 180, WidgetBg.WEATHER)),
        listOf(Sample(DailyWidget(), 360, 180, WidgetBg.NONE, code = 3)),
        listOf(Sample(ForecastWidget(), 360, 380, WidgetBg.WEATHER, opacity = 85)),
    )

    /** Every widget, on a pretend wallpaper, compared with the saved picture. */
    @Test
    fun widgets() {
        val missing = AllWidgets.map { it.javaClass.simpleName } - samples.flatten().map { it.widget.javaClass.simpleName }.toSet()
        assertEquals("Widgets without a line in the samples above", emptyList<String>(), missing)
        val dens = ctx.resources.displayMetrics.density
        val pad = (14 * dens).toInt()
        val width = (400 * dens).toInt()
        val rows = samples.map { row -> row.map { render(it.widget, it.width, it.height, WidgetConfig(null, it.bg, it.opacity), it.code, it.night) } }
        val height = rows.sumOf { row -> row.maxOf { it.height } + pad } + pad
        val sheet = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet)
        val p = android.graphics.Paint().apply {
            shader = android.graphics.LinearGradient(0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(0xFF6D7F9C.toInt(), 0xFFB79486.toInt(), 0xFF3E5470.toInt()), null, android.graphics.Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
        var y = pad
        rows.forEach { row ->
            var x = pad
            row.forEach { c.drawBitmap(it, x.toFloat(), y.toFloat(), null); x += it.width + pad }
            y += row.maxOf { it.height } + pad
        }
        Screens.check("13_widgets", sheet)
    }

    /**
     * The widget picker shows the widget_preview layouts through RemoteViews, which only allows certain
     * view types (no plain <View>). If one fails here, the picker shows "Can't load widget".
     */
    @Test
    fun pickerPreviewsInflate() {
        val previews = R.layout::class.java.fields.filter { it.name.startsWith("widget_preview_") }
        assertEquals("One widget_preview layout for each widget", AllWidgets.size, previews.size)
        previews.forEach { android.widget.RemoteViews(ctx.packageName, it.getInt(null)).apply(ctx, FrameLayout(ctx)) }
    }

    /** Every widget in the manifest is redrawn after a refresh, and the other way round. */
    @Test fun everyWidgetIsListed() {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_RECEIVERS)
        val inManifest = info.receivers.orEmpty().map { Class.forName(it.name) }.filter { AquiloWidgetReceiver::class.java.isAssignableFrom(it) }
            .map { (it.getDeclaredConstructor().newInstance() as AquiloWidgetReceiver).glanceAppWidget.javaClass.simpleName }
        assertEquals("AllWidgets in Widgets.kt and the receivers in AndroidManifest.xml", inManifest.sorted(),
            AllWidgets.map { it.javaClass.simpleName }.sorted())
        val names = info.receivers.orEmpty().map { it.name.substringAfter("aquilo.") }.filter { it.endsWith("WidgetReceiver") }
        assertEquals("Add these to NamesTest", emptyList<String>(), names - NamesTest.NAMES.toSet())
    }
}
