/*
 * Where the map's pictures come from. Base map and satellites: NASA GIBS. Radar: RainViewer.
 * Neither needs a key. To replace one, change its address here.
 */
package io.github.lionblaze55.aquilo.ui.radar

/** A NASA GIBS layer's ready-made tiles. Time "default" is the latest image that's available. */
private fun gibs(layer: String, time: String, level: Int, ext: String = "png"): (Int, Int, Int) -> String = { z, x, y ->
    "https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/$layer/default/$time/GoogleMapsCompatible_Level$level/$z/$y/$x.$ext"
}

/** How long a live satellite tile stays current. New scans arrive every 10 minutes. */
private const val LIVE_TTL_MS = 10 * 60_000L

/** The dark base map: land, water and city lights. */
internal val BaseMap = TileLayer(TileSource("black-marble", 1, 8, url = gibs("VIIRS_Black_Marble", "2016-01-01", 8)))

/** Gap-free ground under the live colour imagery, which only covers the Americas. */
internal val BlueMarble = TileLayer(TileSource("blue-marble", 1, 8, url = gibs("BlueMarble_NextGeneration", "default", 8, "jpeg")))

/** Live colour by day and infrared at night, over the Americas. */
internal val LiveColour = TileLayer(listOf("GOES-East" to -75.2, "GOES-West" to -137.0).map { (sat, lon) ->
    TileSource("$sat-colour", 0, 7, LIVE_TTL_MS, lon, gibs("${sat}_ABI_GeoColor", "default", 7))
})

/** Live infrared over the Americas, the Pacific, Asia and Australia. */
internal val LiveInfrared = TileLayer(
    listOf(Triple("GOES-East", "ABI", -75.2), Triple("GOES-West", "ABI", -137.0), Triple("Himawari", "AHI", 140.7)).map { (sat, camera, lon) ->
        TileSource("$sat-infrared", 0, 6, LIVE_TTL_MS, lon, gibs("${sat}_${camera}_Band13_Clean_Infrared", "default", 6))
    }, alpha = 0.85f)

/** Radar opacity over the map (0..1). */
private const val RADAR_ALPHA = 0.78f

/** One radar frame. RainViewer's free tiles stop at zoom 7. */
internal fun radarLayer(host: String, path: String) =
    TileLayer(TileSource("rv${path.replace('/', '-')}", 0, 7) { z, x, y -> "$host$path/256/$z/$x/$y/2/1_1.png" }, RADAR_ALPHA)

/** The map's buttons. [credits] must stay on screen: the services ask for it. */
internal enum class Layer(val label: String, val credits: String) {
    RADAR("Radar", "Weather data by RainViewer · Map: NASA Black Marble"),
    SATELLITE("Satellite", "Imagery: NASA GIBS · GOES (NOAA), Blue Marble · Map: NASA Black Marble"),
    INFRARED("Infrared", "Imagery: NASA GIBS · GOES (NOAA), Himawari-9 (JMA) · Map: NASA Black Marble"),
}
