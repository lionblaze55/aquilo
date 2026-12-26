/*
 * Compares what a screen looks like now with a saved picture of how it should look.
 *
 * The saved pictures are in app/src/test/screens/. When you change how something looks on purpose:
 *
 *   ./gradlew testDebugUnitTest -PupdateScreens
 *
 * then look through the changed pictures (git shows them) and commit them with your change.
 */
package io.github.lionblaze55.aquilo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.io.File
import kotlin.math.abs

/** Saves, loads and compares pictures of screens. */
object Screens {
    private val saved = File("src/test/screens")
    private val output = File("build/screens")
    private val updating = System.getProperty("updateScreens") == "true"

    /** Side of the squares that are compared, in pixels of the half-size picture. */
    private const val BLOCK = 6
    /** How much a square may differ on average (0..255). JPEG and rounding stay well under this. */
    private const val TOLERANCE = 9

    /**
     * Fails if [now] doesn't look like the saved picture called [name]. The full-size picture goes to
     * app/build/screens/, and after a failure so does one with the differences outlined in red.
     */
    fun check(name: String, now: Bitmap) {
        output.mkdirs()
        File(output, "$name.png").outputStream().use { now.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val small = half(now)
        val file = File(saved, "$name.jpg")
        if (updating) {
            // Leave pictures that still match alone, so only real changes show up in git.
            if (file.exists() && differences(BitmapFactory.decodeFile(file.path), small)?.isEmpty() == true) return
            saved.mkdirs()
            file.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            return
        }
        check(file.exists()) { "There's no saved picture for \"$name\". Make one with: ./gradlew testDebugUnitTest -PupdateScreens" }
        val before = BitmapFactory.decodeFile(file.path)
        val changed = differences(before, small)
        val report = File(output, "$name.CHANGED.png")
        report.delete() // An old one from an earlier run would be misleading.
        if (changed != null && changed.isEmpty()) return
        report.outputStream().use { sideBySide(before, small, changed.orEmpty()).compress(Bitmap.CompressFormat.PNG, 100, it) }
        throw AssertionError("""
            "$name" doesn't look like it used to${if (changed == null) " (its size changed)" else ""}.
            See app/build/screens/${report.name}: before on the left, now on the right, differences in red.
            If the change is on purpose: ./gradlew testDebugUnitTest -PupdateScreens, then commit the new picture.
        """.trimIndent())
    }

    /** Half size keeps the saved pictures small and still shows every word. */
    private fun half(b: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(b.width / 2, b.height / 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.BLACK)
        c.drawBitmap(Bitmap.createScaledBitmap(b, out.width, out.height, true), 0f, 0f, null)
        return out
    }

    /** The squares that differ, as x to y of their corner. Null if the sizes differ. */
    internal fun differences(a: Bitmap, b: Bitmap): List<Pair<Int, Int>>? {
        if (a.width != b.width || a.height != b.height) return null
        val w = a.width; val h = a.height
        val pa = IntArray(w * h).also { a.getPixels(it, 0, w, 0, 0, w, h) }
        val pb = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
        val out = mutableListOf<Pair<Int, Int>>()
        for (y in 0 until h step BLOCK) for (x in 0 until w step BLOCK) {
            var sum = 0; var n = 0
            for (yy in y until minOf(y + BLOCK, h)) for (xx in x until minOf(x + BLOCK, w)) {
                val p = pa[yy * w + xx]; val q = pb[yy * w + xx]
                // Brightness, which JPEG keeps far better than colour, plus a coarser check of colour.
                sum += abs(light(p) - light(q)) + maxOf(0, colour(p, q) - 80) / 3
                n++
            }
            if (sum / n > TOLERANCE) out += x to y
        }
        return out
    }

    /** How bright a colour looks, 0..255. */
    private fun light(c: Int) = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000

    /** The largest difference between two colours in red, green or blue. */
    private fun colour(p: Int, q: Int) =
        maxOf(abs(Color.red(p) - Color.red(q)), abs(Color.green(p) - Color.green(q)), abs(Color.blue(p) - Color.blue(q)))

    /** Before and after next to each other, with the [changed] squares outlined. */
    private fun sideBySide(a: Bitmap, b: Bitmap, changed: List<Pair<Int, Int>>): Bitmap {
        val out = Bitmap.createBitmap(a.width + b.width + 16, maxOf(a.height, b.height), Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawBitmap(a, 0f, 0f, null)
        c.drawBitmap(b, a.width + 16f, 0f, null)
        val p = Paint().apply { color = Color.RED; style = Paint.Style.STROKE; strokeWidth = 1.5f }
        changed.forEach { (x, y) -> val l = a.width + 16f + x; c.drawRect(l, y.toFloat(), l + BLOCK, y + BLOCK.toFloat(), p) }
        return out
    }
}
