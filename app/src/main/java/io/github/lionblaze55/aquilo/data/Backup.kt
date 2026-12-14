/*
 * Export/import of settings and saved places as a small JSON file ("aquilo-backup" format).
 */
package io.github.lionblaze55.aquilo.data

import android.content.Context
import android.net.Uri
import io.github.lionblaze55.aquilo.AquiloApp
import org.json.JSONObject

/** Import / export of settings and saved locations as a small JSON file. */
object Backup {
    private const val FORMAT = "aquilo-backup"
    private val SKIP = setOf("onboarded")

    /** Writes settings and saved places to [uri] as JSON. Returns how many places were exported. */
    fun export(ctx: Context, uri: Uri): Result<Int> = runCatching {
        val settings = JSONObject()
        AquiloApp.settings.exportMap().forEach { (k, v) -> if (k !in SKIP && v != null) settings.put(k, v) }
        val places = AquiloApp.places.toJsonArray()
        val root = JSONObject()
            .put("format", FORMAT).put("version", 1)
            .put("exported", System.currentTimeMillis())
            .put("settings", settings)
            .put("places", places)
        ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(root.toString(2).toByteArray()) }
        places.length()
    }

    /** Returns the number of locations restored. */
    fun import(ctx: Context, uri: Uri): Result<Int> = runCatching {
        val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
        val root = JSONObject(text)
        require(root.optString("format") == FORMAT) { "This isn't an Aquilo backup file." }
        root.optJSONObject("settings")?.let { s ->
            val map = HashMap<String, Any?>()
            s.keys().forEach { k -> if (k !in SKIP) map[k] = s.get(k) }
            AquiloApp.settings.importMap(map)
        }
        val places = root.optJSONArray("places")?.let { AquiloApp.places.fromJsonArray(it) } ?: emptyList()
        if (places.isNotEmpty()) AquiloApp.places.replaceAll(places)
        places.size
    }
}
