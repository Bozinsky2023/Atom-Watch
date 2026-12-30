package com.bozinsky.atomwatch

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** Sun times and moon phase, computed on the watch so they also work offline. */
object Astro {
    private const val J2000 = 2451545.0
    private const val UNIX_EPOCH_JD = 2440587.5
    private const val SYNODIC_MONTH = 29.530588853

    data class SunTimes(val sunrise: LocalTime, val sunset: LocalTime)

    /** Standard sunrise equation (sun centre at -0.833 degrees). Null during polar day or night. */
    fun sunTimes(date: LocalDate, latitude: Double, longitude: Double, zone: ZoneId): SunTimes? {
        val noonJd = date.atTime(12, 0).toEpochSecond(ZoneOffset.UTC) / 86400.0 + UNIX_EPOCH_JD
        val n = noonJd - J2000 + 0.0008
        val meanNoon = n - longitude / 360.0
        val anomaly = Math.toRadians((357.5291 + 0.98560028 * meanNoon).mod(360.0))
        val center = 1.9148 * sin(anomaly) + 0.02 * sin(2 * anomaly) + 0.0003 * sin(3 * anomaly)
        val lambda = Math.toRadians((Math.toDegrees(anomaly) + center + 180 + 102.9372).mod(360.0))
        val transit = J2000 + meanNoon + 0.0053 * sin(anomaly) - 0.0069 * sin(2 * lambda)
        val declination = asin(sin(lambda) * sin(Math.toRadians(23.4397)))
        val phi = Math.toRadians(latitude)
        val cosHour = (sin(Math.toRadians(-0.833)) - sin(phi) * sin(declination)) / (cos(phi) * cos(declination))
        if (cosHour !in -1.0..1.0) return null
        val half = Math.toDegrees(acos(cosHour)) / 360.0
        return SunTimes(localTime(transit - half, zone), localTime(transit + half, zone))
    }

    private fun localTime(jd: Double, zone: ZoneId): LocalTime {
        val seconds = Math.round((jd - UNIX_EPOCH_JD) * 86400.0)
        return Instant.ofEpochSecond(seconds + 30).atZone(zone).toLocalTime().withSecond(0).withNano(0)
    }

    /** 0 = new moon, 0.25 = first quarter, 0.5 = full moon, 0.75 = last quarter. */
    fun moonPhase(instant: Instant): Double {
        // Reference new moon: 2000-01-06 18:14 UTC.
        val days = (instant.epochSecond - 947182440L) / 86400.0
        val cycles = days / SYNODIC_MONTH
        return cycles - floor(cycles)
    }
}
