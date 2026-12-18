/*
 * Sun and moon calculations adapted from SunCalc (https://github.com/mourner/suncalc).
 *
 * Copyright (c) 2026, Volodymyr Agafonkin
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without modification, are
 * permitted provided that the following conditions are met:
 *
 *    1. Redistributions of source code must retain the above copyright notice, this list of
 *       conditions and the following disclaimer.
 *
 *    2. Redistributions in binary form must reproduce the above copyright notice, this list
 *       of conditions and the following disclaimer in the documentation and/or other materials
 *       provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY
 * EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF
 * MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE
 * COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL,
 * EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION)
 * HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR
 * TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package io.github.lionblaze55.aquilo.data

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Low-precision sun/moon astronomy, good to a few minutes. */
object Astronomy {
    private const val RAD = PI / 180
    private const val DAY_MS = 86_400_000.0
    private const val J1970 = 2440588.0
    private const val J2000 = 2451545.0
    private const val E = RAD * 23.4397

    /** Days since the J2000 epoch for a time in milliseconds. */
    private fun toDays(ms: Long) = ms / DAY_MS - 0.5 + J1970 - J2000
    /** Right ascension for ecliptic longitude [l] and latitude [b] (radians). */
    private fun ra(l: Double, b: Double) = atan2(sin(l) * cos(E) - tan(b) * sin(E), cos(l))
    /** Declination for ecliptic longitude [l] and latitude [b] (radians). */
    private fun dec(l: Double, b: Double) = asin(sin(b) * cos(E) + cos(b) * sin(E) * sin(l))
    /** Sidereal time at [d] days for west longitude [lw] (radians). */
    private fun sidereal(d: Double, lw: Double) = RAD * (280.16 + 360.9856235 * d) - lw
    /** Altitude above the horizon for hour angle [h], latitude [phi] and declination [dec] (radians). */
    private fun altitude(h: Double, phi: Double, dec: Double) = asin(sin(phi) * sin(dec) + cos(phi) * cos(dec) * cos(h))

    /** Equatorial coordinates (radians) and distance (km for the moon). */
    private class Coords(val ra: Double, val dec: Double, val dist: Double)

    /** The sun's equatorial coordinates at [d] days since J2000. */
    private fun sunCoords(d: Double): Coords {
        val m = RAD * (357.5291 + 0.98560028 * d)
        val c = RAD * (1.9148 * sin(m) + 0.02 * sin(2 * m) + 0.0003 * sin(3 * m))
        val l = m + c + RAD * 102.9372 + PI
        return Coords(ra(l, 0.0), dec(l, 0.0), 149598000.0)
    }

    /** The moon's equatorial coordinates and distance at [d] days since J2000. */
    private fun moonCoords(d: Double): Coords {
        val l0 = RAD * (218.316 + 13.176396 * d)
        val m = RAD * (134.963 + 13.064993 * d)
        val f = RAD * (93.272 + 13.229350 * d)
        val l = l0 + RAD * 6.289 * sin(m)
        val b = RAD * 5.128 * sin(f)
        val dt = 385001 - 20905 * cos(m)
        return Coords(ra(l, b), dec(l, b), dt)
    }

    /** The moon's altitude above the horizon in radians, corrected for parallax and refraction. */
    private fun moonAltitude(ms: Long, lat: Double, lon: Double): Double {
        val d = toDays(ms)
        val c = moonCoords(d)
        val h = sidereal(d, RAD * -lon) - c.ra
        return altitude(h, RAD * lat, c.dec)
    }

    /** Sun altitude above the horizon in degrees (negative below). */
    fun sunAltitude(ms: Long, lat: Double, lon: Double): Double {
        val d = toDays(ms)
        val c = sunCoords(d)
        val h = sidereal(d, RAD * -lon) - c.ra
        return altitude(h, RAD * lat, c.dec) / RAD
    }

    /** Sun direction in degrees clockwise from north (90 = east, 180 = south). */
    fun sunAzimuth(ms: Long, lat: Double, lon: Double): Double {
        val d = toDays(ms)
        val c = sunCoords(d)
        val h = sidereal(d, RAD * -lon) - c.ra
        val phi = RAD * lat
        // Measured from south, westward; turned round to the usual compass bearing.
        val fromSouth = atan2(sin(h), cos(h) * sin(phi) - tan(c.dec) * cos(phi)) / RAD
        return ((fromSouth + 180.0) % 360.0 + 360.0) % 360.0
    }

    /**
     * When the sun crosses [altDeg] during the day starting at [dayStartSec]: going up when
     * [rising], else going down. Null if it doesn't cross that day (polar day or night, or a
     * twilight that never ends in summer at high latitudes). Found by scanning in 10-minute steps
     * and then narrowing down to the second.
     */
    fun sunCrossing(dayStartSec: Long, lat: Double, lon: Double, altDeg: Double, rising: Boolean): Long? {
        /** How far the sun is above [altDeg] at time [t]. */
        fun alt(t: Long) = sunAltitude(t * 1000, lat, lon) - altDeg
        var prev = alt(dayStartSec)
        var t = dayStartSec
        while (t < dayStartSec + 86400) {
            val next = t + 600
            val a = alt(next)
            if (if (rising) prev < 0 && a >= 0 else prev >= 0 && a < 0) {
                var lo = t; var hi = next
                while (hi - lo > 1) {
                    val mid = (lo + hi) / 2
                    val am = alt(mid)
                    if (if (rising) am < 0 else am >= 0) lo = mid else hi = mid
                }
                return hi
            }
            prev = a; t = next
        }
        return null
    }

    /** Solar noon: when the sun is highest during the day starting at [dayStartSec]. */
    fun solarNoon(dayStartSec: Long, lat: Double, lon: Double): Long {
        var best = dayStartSec; var bestAlt = -999.0
        var t = dayStartSec
        while (t <= dayStartSec + 86400) {
            val a = sunAltitude(t * 1000, lat, lon)
            if (a > bestAlt) { bestAlt = a; best = t }
            t += 120
        }
        return best
    }

    /** Earth–Moon distance in km. */
    fun moonDistanceKm(ms: Long): Double = moonCoords(toDays(ms)).dist

    /** The moon's ecliptic longitude in degrees (0 = 0° Aries), good to about a degree. */
    fun moonEclipticLongitude(ms: Long): Double {
        val d = toDays(ms)
        val l0 = 218.316 + 13.176396 * d
        val m = RAD * (134.963 + 13.064993 * d)
        val l = l0 + 6.289 * sin(m)
        return ((l % 360.0) + 360.0) % 360.0
    }

    /** How much of the moon is lit (0–1) and where it is in its cycle (0 new, 0.5 full, back to 1). */
    data class MoonIllumination(val fraction: Double, val phase: Double)

    /** The moon's lit fraction and phase at [ms]. */
    fun moonIllumination(ms: Long): MoonIllumination {
        val d = toDays(ms)
        val s = sunCoords(d)
        val m = moonCoords(d)
        val phi = acos(sin(s.dec) * sin(m.dec) + cos(s.dec) * cos(m.dec) * cos(s.ra - m.ra))
        val inc = atan2(s.dist * sin(phi), m.dist - s.dist * cos(phi))
        val angle = atan2(cos(s.dec) * sin(s.ra - m.ra), sin(s.dec) * cos(m.dec) - cos(s.dec) * sin(m.dec) * cos(s.ra - m.ra))
        return MoonIllumination((1 + cos(inc)) / 2, 0.5 + 0.5 * inc * (if (angle < 0) -1 else 1) / PI)
    }

    /** The everyday name for a phase ("Waxing crescent", "Full moon"). */
    fun phaseName(phase: Double): String = when {
        phase < 0.02 || phase > 0.98 -> "New moon"
        phase < 0.23 -> "Waxing crescent"
        phase < 0.27 -> "First quarter"
        phase < 0.48 -> "Waxing gibbous"
        phase < 0.52 -> "Full moon"
        phase < 0.73 -> "Waning gibbous"
        phase < 0.77 -> "Last quarter"
        else -> "Waning crescent"
    }

    /** Moonrise and moonset (epoch seconds) within [dayStartSec, dayStartSec + 24h), or null. */
    fun moonTimes(dayStartSec: Long, lat: Double, lon: Double): Pair<Long?, Long?> {
        val hc = 0.133 * RAD
        var rise: Long? = null
        var set: Long? = null
        val step = 600L
        var prevT = dayStartSec
        var prev = moonAltitude(prevT * 1000, lat, lon) - hc
        var t = dayStartSec + step
        while (t <= dayStartSec + 86400) {
            val cur = moonAltitude(t * 1000, lat, lon) - hc
            if (prev < 0 && cur >= 0 && rise == null) rise = prevT + ((-prev) / (cur - prev) * step).toLong()
            if (prev >= 0 && cur < 0 && set == null) set = prevT + (prev / (prev - cur) * step).toLong()
            prev = cur; prevT = t; t += step
        }
        return rise to set
    }

    /** Narrow a crossing found in a coarse step down to about 10 seconds (bisection). */
    private fun refine(lo0: Long, hi0: Long, target: Double): Long {
        var lo = lo0; var hi = hi0
        /** Whether the moon has passed the target phase at [t] epoch seconds. */
        fun past(t: Long): Boolean {
            val p = moonIllumination(t * 1000).phase
            return if (target == 0.0) p < 0.5 else p >= target
        }
        while (hi - lo > 10) {
            val mid = (lo + hi) / 2
            if (past(mid)) hi = mid else lo = mid
        }
        return hi
    }

    /** Last time (epoch seconds) at or before [fromSec] the moon phase crossed [target]. */
    fun previousPhase(fromSec: Long, target: Double): Long {
        var t = nextPhase(fromSec - 32L * 86_400, target)
        while (true) {
            val n = nextPhase(t + 3600, target)
            if (n > fromSec) return t
            t = n
        }
    }

    /** Next time (epoch seconds) after [fromSec] the moon phase crosses [target] (0 = new, 0.5 = full). */
    fun nextPhase(fromSec: Long, target: Double): Long {
        var t = fromSec
        var prev = moonIllumination(t * 1000).phase
        val step = 3600L * 3
        repeat(8 * 30) {
            t += step
            val p = moonIllumination(t * 1000).phase
            val crossed = if (target == 0.0) p < prev - 0.5 else prev < target && p >= target
            if (crossed) return refine(t - step, t, target)
            prev = p
        }
        return t
    }
}
