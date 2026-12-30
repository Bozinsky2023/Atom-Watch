package com.bozinsky.atomwatch

import android.content.Context
import android.content.SharedPreferences
import android.location.Location
import java.time.LocalDate

/** Last known values, kept across restarts. Daily totals are only valid on the day they were read. */
class Store private constructor(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("atom_watch", Context.MODE_PRIVATE)

    // ---- activity ----
    fun saveSteps(v: Long, day: LocalDate) = saveDaily("steps", v.toFloat(), day)
    fun saveKcal(v: Double, day: LocalDate) = saveDaily("kcal", v.toFloat(), day)
    fun saveMeters(v: Double, day: LocalDate) = saveDaily("meters", v.toFloat(), day)

    private fun saveDaily(key: String, v: Float, day: LocalDate) =
        prefs.edit().putFloat(key, v).putLong("${key}_day", day.toEpochDay()).apply()

    /** Null if never received; 0 when the last reading belongs to an earlier day. */
    private fun daily(key: String, today: LocalDate): Float? = when {
        !prefs.contains(key) -> null
        prefs.getLong("${key}_day", 0) == today.toEpochDay() -> prefs.getFloat(key, 0f)
        else -> 0f
    }

    fun steps(today: LocalDate): Int? = daily("steps", today)?.toInt()
    fun kcal(today: LocalDate): Int? = daily("kcal", today)?.toInt()

    /** Uses the measured distance, or an average stride when the watch does not report one. */
    fun km(today: LocalDate): Double? =
        daily("meters", today)?.let { it / 1000.0 } ?: steps(today)?.let { it * STRIDE_M / 1000.0 }

    fun saveHeartRate(bpm: Int, atMillis: Long = System.currentTimeMillis()) =
        prefs.edit().putInt("bpm", bpm).putLong("bpm_at", atMillis).apply()

    /** Null when there is no reading from the last hour. */
    fun heartRate(nowMillis: Long): Int? =
        prefs.getInt("bpm", 0).takeIf { it > 0 && nowMillis - prefs.getLong("bpm_at", 0) < HOUR }

    // ---- location and weather ----
    fun saveLocation(lat: Double, lon: Double) =
        prefs.edit().putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).apply()

    fun location(): Pair<Double, Double>? =
        if (prefs.contains("lat")) prefs.getFloat("lat", 0f).toDouble() to prefs.getFloat("lon", 0f).toDouble() else null

    fun saveWeather(w: Weather, atMillis: Long = System.currentTimeMillis()) = prefs.edit()
        .putInt("temp", w.temperature).putInt("low", w.low).putInt("high", w.high)
        .putString("kind", w.kind.name).putLong("weather_at", atMillis).apply()

    /** Remembers the name together with the place and language it belongs to. */
    fun saveCity(city: String, lat: Double, lon: Double, language: String) = prefs.edit()
        .putString("city", city).putFloat("city_lat", lat.toFloat()).putFloat("city_lon", lon.toFloat())
        .putString("city_language", language).apply()

    fun forgetCity() = prefs.edit().remove("city").apply()

    fun city(): String? = prefs.getString("city", null)

    /** Metres between the given place and the one the stored city was looked up for; null if there is none. */
    fun cityDistance(lat: Double, lon: Double, language: String): Float? {
        if (city() == null || prefs.getString("city_language", null) != language) return null
        val out = FloatArray(1)
        Location.distanceBetween(prefs.getFloat("city_lat", 0f).toDouble(), prefs.getFloat("city_lon", 0f).toDouble(), lat, lon, out)
        return out[0]
    }

    fun weatherAt(): Long = prefs.getLong("weather_at", 0)

    /** Null when the last update is more than six hours old. */
    fun weather(nowMillis: Long): Weather? {
        if (nowMillis - weatherAt() > 6 * HOUR) return null
        val kind = WeatherKind.entries.firstOrNull { it.name == prefs.getString("kind", null) } ?: return null
        return Weather(prefs.getInt("temp", 0), prefs.getInt("low", 0), prefs.getInt("high", 0), kind)
    }

    // ---- appearance ----
    fun color(): LcdColor = LcdColor.of(prefs.getString("lcd_color", null))
    fun setColor(color: LcdColor) = prefs.edit().putString("lcd_color", color.name).apply()

    fun hourFormat(): HourFormat = HourFormat.of(prefs.getString("hour_format", null))
    fun setHourFormat(format: HourFormat) = prefs.edit().putString("hour_format", format.name).apply()

    // ---- buttons ----
    /** Flattened component of the app chosen for a button, or null for the default behaviour. */
    fun app(button: String): String? = prefs.getString("app_$button", null)
    fun setApp(button: String, component: String?) = prefs.edit().putString("app_$button", component).apply()

    companion object {
        private const val HOUR = 3_600_000L
        private const val STRIDE_M = 0.75

        const val PHONE = "phone"
        const val MUSIC = "music"
        const val LEFT = "left"
        const val RIGHT = "right"
        const val CLOCK = "clock"

        @Volatile private var instance: Store? = null
        fun get(context: Context): Store =
            instance ?: synchronized(this) { instance ?: Store(context).also { instance = it } }
    }
}
