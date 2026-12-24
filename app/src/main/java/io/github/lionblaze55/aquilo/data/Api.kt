/*
 * Network calls and JSON parsing for every data source: Open-Meteo (forecast, air quality,
 * geocoding), the US National Weather Service (alerts) and Nominatim. One function per request;
 * the URLs and requested fields are visible at the top of each function.
 */
package io.github.lionblaze55.aquilo.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.Locale

/** Thin HTTP + JSON layer over the open data sources the app uses. */
object Api {
    const val USER_AGENT = "Aquilo-Weather/1.0 (FOSS Android app; github.com/lionblaze55)"

    private const val CURRENT = "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation," +
        "weather_code,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m,dew_point_2m,visibility,uv_index"
    private const val HOURLY = "temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m," +
        "precipitation_probability,precipitation,snowfall,weather_code,cloud_cover,visibility,wind_speed_10m," +
        "wind_direction_10m,wind_gusts_10m,uv_index,is_day,pressure_msl"
    private const val DAILY = "weather_code,temperature_2m_max,temperature_2m_min,apparent_temperature_max," +
        "apparent_temperature_min,sunrise,sunset,daylight_duration,uv_index_max,precipitation_sum,snowfall_sum," +
        "precipitation_probability_max,wind_speed_10m_max,wind_gusts_10m_max,wind_direction_10m_dominant,sunshine_duration"
    private const val AIR_CURRENT = "us_aqi,european_aqi,pm10,pm2_5,carbon_monoxide,nitrogen_dioxide,sulphur_dioxide," +
        "ozone,alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,olive_pollen,ragweed_pollen"

    /** Replaces the network in tests: takes the address and returns the body. */
    @Volatile internal var fakeNet: (suspend (String) -> String)? = null

    /**
     * Downloads [url] and returns the body as text. Throws on network errors and non-2xx responses.
     * A finished connection is left open for the next request to the same server, which saves
     * setting up a secure connection again. The connect timeout is short because Android tries each
     * of a server's addresses in turn, so one that doesn't answer would add all of it.
     */
    suspend fun get(url: String, accept: String = "application/json"): String = withContext(Dispatchers.IO) {
        fakeNet?.let { return@withContext it(url) }
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 6_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", accept)
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IOException("HTTP $code ${err.take(200)}")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (e: IOException) {
            conn.disconnect()
            throw e
        }
    }

    /**
     * Coordinates rounded to 4 decimals (about 10 m), so cached URLs match and the services see a
     * tidy value.
     */
    private fun coord(d: Double) = String.format(Locale.US, "%.4f", d)

    /** Open-Meteo forecast request for a place: current, 15-minutely, hourly and daily data from [model]. */
    fun forecastUrl(lat: Double, lon: Double, model: String) =
        "https://api.open-meteo.com/v1/forecast?latitude=${coord(lat)}&longitude=${coord(lon)}" +
            "&current=$CURRENT&hourly=$HOURLY&daily=$DAILY&minutely_15=precipitation" +
            "&past_minutely_15=4&forecast_minutely_15=12&timezone=auto&timeformat=unixtime" +
            "&past_days=1&forecast_days=14&models=$model"

    /**
     * Visibility alone from GFS, which covers the whole world. Used when the chosen model leaves
     * visibility out (some do); same days and time zone as [forecastUrl] so the hours line up.
     */
    fun visibilityUrl(lat: Double, lon: Double) =
        "https://api.open-meteo.com/v1/forecast?latitude=${coord(lat)}&longitude=${coord(lon)}" +
            "&current=visibility&hourly=visibility&timezone=auto&timeformat=unixtime&past_days=1&forecast_days=14&models=gfs_seamless"

    /**
     * Fills missing visibility in a forecast response from a [visibilityUrl] response, hour by
     * hour, and the current value too. Does nothing if [vis] has none either.
     */
    fun mergeVisibility(forecast: JSONObject, vis: JSONObject) {
        val vh = vis.optJSONObject("hourly") ?: return
        val vt = vh.optJSONArray("time") ?: return
        val vv = vh.optJSONArray("visibility") ?: return
        val byTime = HashMap<Long, Double>()
        for (i in 0 until vt.length()) if (!vv.isNull(i)) byTime[vt.getLong(i)] = vv.getDouble(i)
        val h = forecast.optJSONObject("hourly") ?: return
        val t = h.optJSONArray("time") ?: return
        val old = h.optJSONArray("visibility")
        val merged = org.json.JSONArray()
        for (i in 0 until t.length()) {
            val mine = if (old != null && i < old.length() && !old.isNull(i)) old.getDouble(i) else null
            val v = mine ?: byTime[t.getLong(i)]
            merged.put(v ?: JSONObject.NULL)
        }
        h.put("visibility", merged)
        val cur = forecast.optJSONObject("current")
        val vc = vis.optJSONObject("current")
        if (cur != null && vc != null && cur.isNull("visibility") && !vc.isNull("visibility")) cur.put("visibility", vc.getDouble("visibility"))
    }

    /** True if a forecast response has no visibility at all (the model doesn't provide it). */
    fun lacksVisibility(forecast: JSONObject): Boolean {
        val v = forecast.optJSONObject("hourly")?.optJSONArray("visibility") ?: return true
        for (i in 0 until v.length()) if (!v.isNull(i)) return false
        return true
    }

    /** Open-Meteo air quality request: current AQI, pollutants and hourly pollen. */
    fun airUrl(lat: Double, lon: Double) =
        "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${coord(lat)}&longitude=${coord(lon)}" +
            "&current=$AIR_CURRENT&hourly=us_aqi,european_aqi&timezone=auto&timeformat=unixtime&forecast_days=4"

    /** US National Weather Service active alerts for a point (US places only). */
    fun alertsUrl(lat: Double, lon: Double) =
        "https://api.weather.gov/alerts/active?point=${coord(lat)},${coord(lon)}"

    /** Whether the NWS has alerts for this place (it covers the US and its territories). */
    fun supportsNwsAlerts(p: Place): Boolean =
        p.countryCode.equals("US", true) || p.countryCode.isBlank() && p.lat in 17.0..72.0 && p.lon in -180.0..-64.0

    // ---------- Geocoding ----------

    /** City search through Open-Meteo's geocoding service. Returns an empty list on errors. */
    suspend fun search(query: String): List<Place> {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val lang = Locale.getDefault().language
        val json = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=20&language=$lang&format=json"))
        val arr = json.optJSONArray("results") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Place(
                id = "om_" + o.optLong("id", (o.getDouble("latitude") * 1e4).toLong()),
                name = o.getString("name"),
                region = o.optString("admin1"),
                country = o.optString("country"),
                countryCode = o.optString("country_code"),
                lat = o.getDouble("latitude"),
                lon = o.getDouble("longitude"),
            )
        }
    }

    /** Reverse geocode with OpenStreetMap Nominatim (fallback when the platform geocoder is unavailable). */
    suspend fun reverseNominatim(lat: Double, lon: Double): Place? = runCatching {
        val o = JSONObject(get("https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${coord(lat)}&lon=${coord(lon)}&zoom=10&accept-language=${Locale.getDefault().language}"))
        val a = o.getJSONObject("address")
        val name = listOf("city", "town", "village", "municipality", "hamlet", "suburb", "county")
            .firstNotNullOfOrNull { a.optString(it).takeIf { s -> s.isNotBlank() } } ?: o.optString("name")
        Place(Place.CURRENT_ID, name, a.optString("state"), a.optString("country"),
            a.optString("country_code").uppercase(), lat, lon, isCurrent = true)
    }.getOrNull()

    // ---------- Parsing ----------

    /** Reads a number, or [def] when the field is missing or null. */
    private fun JSONObject.d(key: String, def: Double = Double.NaN) = if (isNull(key)) def else optDouble(key, def)
    /** Reads an array element as a number, or [def] when it's null. */
    private fun JSONArray.d(i: Int, def: Double = Double.NaN) = if (isNull(i)) def else optDouble(i, def)
    /** Reads an array field, or null if it's missing. */
    private fun JSONObject.arr(key: String): JSONArray? = optJSONArray(key)
    /** This value, or [v] if it's NaN (missing in the response). */
    private fun Double.or(v: Double) = if (isNaN()) v else this

    /** Turns the raw forecast, air quality and alert responses into one [WeatherBundle]. */
    fun parseBundle(place: Place, fetchedAt: Long, forecast: JSONObject, air: JSONObject?, alerts: JSONObject?): WeatherBundle {
        val tz = forecast.optString("timezone", "UTC")
        val offset = forecast.optInt("utc_offset_seconds", 0)

        // Hourly
        val h = forecast.getJSONObject("hourly")
        val ht = h.getJSONArray("time")
        /** An hourly series by name. */
        fun hd(key: String) = h.arr(key)
        val hTemp = hd("temperature_2m"); val hFeel = hd("apparent_temperature"); val hHum = hd("relative_humidity_2m")
        val hDew = hd("dew_point_2m"); val hProb = hd("precipitation_probability"); val hPrec = hd("precipitation")
        val hSnow = hd("snowfall"); val hCode = hd("weather_code"); val hCloud = hd("cloud_cover"); val hVis = hd("visibility")
        val hWind = hd("wind_speed_10m"); val hDir = hd("wind_direction_10m"); val hGust = hd("wind_gusts_10m")
        val hUv = hd("uv_index"); val hDay = hd("is_day"); val hPres = hd("pressure_msl")
        val hourly = ArrayList<HourlyPoint>(ht.length())
        for (i in 0 until ht.length()) {
            val temp = hTemp?.d(i) ?: Double.NaN
            if (temp.isNaN()) continue
            hourly += HourlyPoint(
                time = ht.getLong(i),
                temp = temp,
                feelsLike = hFeel?.d(i)?.or(temp) ?: temp,
                humidity = (hHum?.d(i)?.or(0.0) ?: 0.0).toInt(),
                dewPoint = hDew?.d(i)?.or(temp) ?: temp,
                precipProb = (hProb?.d(i)?.or(-1.0) ?: -1.0).toInt(),
                precip = hPrec?.d(i)?.or(0.0) ?: 0.0,
                snowfall = hSnow?.d(i)?.or(0.0) ?: 0.0,
                code = (hCode?.d(i)?.or(3.0) ?: 3.0).toInt(),
                cloudCover = (hCloud?.d(i)?.or(0.0) ?: 0.0).toInt(),
                visibility = hVis?.d(i)?.or(Double.NaN) ?: Double.NaN,
                windSpeed = hWind?.d(i)?.or(0.0) ?: 0.0,
                windDir = (hDir?.d(i)?.or(0.0) ?: 0.0).toInt(),
                windGust = hGust?.d(i)?.or(0.0) ?: 0.0,
                uv = hUv?.d(i)?.or(0.0) ?: 0.0,
                isDay = (hDay?.d(i)?.or(1.0) ?: 1.0) > 0.5,
                pressure = hPres?.d(i)?.or(Double.NaN) ?: Double.NaN,
            )
        }

        // Daily
        val dj = forecast.getJSONObject("daily")
        val dt = dj.getJSONArray("time")
        /** A daily series by name. */
        fun dd(key: String) = dj.arr(key)
        val dCode = dd("weather_code"); val dMax = dd("temperature_2m_max"); val dMin = dd("temperature_2m_min")
        val dFMax = dd("apparent_temperature_max"); val dFMin = dd("apparent_temperature_min")
        val dRise = dd("sunrise"); val dSet = dd("sunset"); val dLight = dd("daylight_duration"); val dUv = dd("uv_index_max")
        val dPrec = dd("precipitation_sum"); val dSnow = dd("snowfall_sum"); val dProb = dd("precipitation_probability_max")
        val dSun = dd("sunshine_duration"); val dWind = dd("wind_speed_10m_max"); val dGust = dd("wind_gusts_10m_max"); val dDir = dd("wind_direction_10m_dominant")
        val daily = ArrayList<DailyPoint>()
        for (i in 0 until dt.length()) {
            val max = dMax?.d(i) ?: Double.NaN
            val min = dMin?.d(i) ?: Double.NaN
            if (max.isNaN() || min.isNaN()) continue
            val start = dt.getLong(i)
            val date = java.time.Instant.ofEpochSecond(start + 3600).atOffset(java.time.ZoneOffset.ofTotalSeconds(offset)).toLocalDate()
            // Night: 18:00 → 06:00 next morning
            val nightCodes = hourly.filter { it.time >= start + 18 * 3600 && it.time < start + 30 * 3600 }.map { it.code }
            val dayCodes = hourly.filter { it.time >= start + 7 * 3600 && it.time < start + 19 * 3600 }.map { it.code }
            val code = (dCode?.d(i)?.or(Double.NaN) ?: Double.NaN).let { if (it.isNaN()) Conditions.representative(dayCodes) else it.toInt() }
            daily += DailyPoint(
                date = date,
                code = code,
                nightCode = if (nightCodes.isEmpty()) code else Conditions.representative(nightCodes),
                tMax = max, tMin = min,
                feelsMax = dFMax?.d(i)?.or(max) ?: max,
                feelsMin = dFMin?.d(i)?.or(min) ?: min,
                sunrise = (dRise?.d(i)?.or(0.0) ?: 0.0).toLong(),
                sunset = (dSet?.d(i)?.or(0.0) ?: 0.0).toLong(),
                daylightSec = dLight?.d(i)?.or(0.0) ?: 0.0,
                uvMax = dUv?.d(i)?.or(0.0) ?: 0.0,
                precipSum = dPrec?.d(i)?.or(0.0) ?: 0.0,
                snowSum = dSnow?.d(i)?.or(0.0) ?: 0.0,
                precipProbMax = (dProb?.d(i)?.or(-1.0) ?: -1.0).toInt(),
                windMax = dWind?.d(i)?.or(0.0) ?: 0.0,
                gustMax = dGust?.d(i)?.or(0.0) ?: 0.0,
                windDir = (dDir?.d(i)?.or(0.0) ?: 0.0).toInt(),
                sunshineSec = dSun?.d(i)?.or(Double.NaN) ?: Double.NaN,
            )
        }

        // Current (fall back to the matching hourly slot for missing fields)
        val c = forecast.optJSONObject("current") ?: JSONObject()
        val now = c.optLong("time", System.currentTimeMillis() / 1000)
        val hNow = hourly.lastOrNull { it.time <= now } ?: hourly.firstOrNull()
        val cTemp = c.d("temperature_2m").or(hNow?.temp ?: 0.0)
        val current = CurrentWeather(
            time = now,
            temp = cTemp,
            feelsLike = c.d("apparent_temperature").or(hNow?.feelsLike ?: cTemp),
            humidity = c.d("relative_humidity_2m").or(hNow?.humidity?.toDouble() ?: 0.0).toInt(),
            dewPoint = c.d("dew_point_2m").or(hNow?.dewPoint ?: cTemp),
            isDay = c.d("is_day").or(if (hNow?.isDay != false) 1.0 else 0.0) > 0.5,
            code = c.d("weather_code").or(hNow?.code?.toDouble() ?: 3.0).toInt(),
            cloudCover = c.d("cloud_cover").or(hNow?.cloudCover?.toDouble() ?: 0.0).toInt(),
            pressure = c.d("pressure_msl").or(hNow?.pressure ?: 1013.0).or(1013.0),
            windSpeed = c.d("wind_speed_10m").or(hNow?.windSpeed ?: 0.0),
            windDir = c.d("wind_direction_10m").or(hNow?.windDir?.toDouble() ?: 0.0).toInt(),
            windGust = c.d("wind_gusts_10m").or(hNow?.windGust ?: 0.0),
            visibility = c.d("visibility").or(hNow?.visibility ?: Double.NaN),
            precipitation = c.d("precipitation").or(hNow?.precip ?: 0.0),
            uv = c.d("uv_index").or(hNow?.uv ?: 0.0),
        )

        // Minutely (15 min nowcast)
        val minutely = forecast.optJSONObject("minutely_15")?.let { m ->
            val t = m.getJSONArray("time"); val p = m.optJSONArray("precipitation")
            (0 until t.length()).mapNotNull { i ->
                val v = p?.d(i) ?: Double.NaN
                if (v.isNaN()) null else MinutelyPoint(t.getLong(i), v)
            }
        } ?: emptyList()

        return WeatherBundle(
            place = place, fetchedAt = fetchedAt, timezone = tz, utcOffsetSec = offset,
            model = forecast.optString("_model", "best_match"),
            current = current, hourly = hourly, daily = daily, minutely = minutely,
            air = air?.let { runCatching { parseAir(it) }.getOrNull() },
            alerts = alerts?.let { runCatching { parseAlerts(it) }.getOrNull() } ?: emptyList(),
        )
    }

    /** Air quality from Open-Meteo's response, or null if it has no current values. */
    private fun parseAir(o: JSONObject): AirQuality? {
        val c = o.optJSONObject("current") ?: return null
        /** A current pollutant value, or null when missing. */
        fun v(k: String) = c.d(k).takeUnless { it.isNaN() }
        val pollenKeys = linkedMapOf(
            "grass_pollen" to "Grass", "birch_pollen" to "Birch", "alder_pollen" to "Alder",
            "olive_pollen" to "Olive", "mugwort_pollen" to "Mugwort", "ragweed_pollen" to "Ragweed",
        )
        val pollen = LinkedHashMap<String, Double>()
        pollenKeys.forEach { (k, label) -> v(k)?.let { pollen[label] = it } }
        val h = o.optJSONObject("hourly")
        /** An hourly series as (epoch seconds, value) pairs, skipping gaps. */
        fun series(k: String): List<Pair<Long, Int>> {
            val t = h?.optJSONArray("time") ?: return emptyList()
            val a = h.optJSONArray(k) ?: return emptyList()
            return (0 until t.length()).mapNotNull { i -> a.d(i).takeUnless { it.isNaN() }?.let { t.getLong(i) to it.toInt() } }
        }
        return AirQuality(
            usAqi = v("us_aqi")?.toInt(), euAqi = v("european_aqi")?.toInt(),
            pm25 = v("pm2_5"), pm10 = v("pm10"), ozone = v("ozone"), no2 = v("nitrogen_dioxide"),
            so2 = v("sulphur_dioxide"), co = v("carbon_monoxide"), pollen = pollen,
            hourlyUs = series("us_aqi"), hourlyEu = series("european_aqi"),
        )
    }

    /** Epoch seconds from an ISO-8601 timestamp, or 0 if it can't be read. */
    private fun iso(s: String?): Long = runCatching { OffsetDateTime.parse(s).toEpochSecond() }.getOrDefault(0L)

    /** Active NWS alerts from the GeoJSON response, most severe first. */
    private fun parseAlerts(o: JSONObject): List<WeatherAlert> {
        val f = o.optJSONArray("features") ?: return emptyList()
        val now = System.currentTimeMillis() / 1000
        return (0 until f.length()).mapNotNull { i ->
            val p = f.getJSONObject(i).optJSONObject("properties") ?: return@mapNotNull null
            val expires = iso(p.optString("ends").ifBlank { p.optString("expires") })
            if (expires in 1 until now) return@mapNotNull null
            WeatherAlert(
                id = p.optString("id"),
                event = p.optString("event"),
                headline = p.optString("headline"),
                severity = p.optString("severity"),
                description = p.optString("description").replace("\n\n", "\u0000").replace("\n", " ").replace("\u0000", "\n\n"),
                instruction = p.optString("instruction").takeUnless { it == "null" }.orEmpty().replace("\n", " "),
                sender = p.optString("senderName"),
                effective = iso(p.optString("onset").ifBlank { p.optString("effective") }),
                expires = expires,
            )
        }.sortedByDescending { severityRank(it.severity) }
    }

    /** Sort order for NWS severities: extreme first, unknown last. */
    fun severityRank(s: String) = when (s.lowercase()) { "extreme" -> 4; "severe" -> 3; "moderate" -> 2; "minor" -> 1; else -> 0 }

    /** The calendar date of [epoch] at a UTC offset of [offset] seconds. */
    @Suppress("unused")
    fun localDateOf(epoch: Long, offset: Int): LocalDate =
        java.time.Instant.ofEpochSecond(epoch).atOffset(java.time.ZoneOffset.ofTotalSeconds(offset)).toLocalDate()
}
