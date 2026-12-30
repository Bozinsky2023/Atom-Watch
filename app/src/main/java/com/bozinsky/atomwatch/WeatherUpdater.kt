package com.bozinsky.atomwatch

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class Weather(val temperature: Int, val low: Int, val high: Int, val kind: WeatherKind)

/** Position, city and current weather. Weather comes from Open-Meteo (free, no API key) for the watch's approximate position. */
class WeatherUpdater(private val context: Context) {
    enum class Result { OK, NO_LOCATION, NO_NETWORK }

    private val store = Store.get(context)
    private val cities = CityFinder(context)

    suspend fun update(): Result = mutex.withLock {
        locate()?.let { store.saveLocation(it.latitude, it.longitude) }
        val (lat, lon) = store.location() ?: return@withLock Result.NO_LOCATION
        updateCity(lat, lon)
        try {
            store.saveWeather(parse(withContext(Dispatchers.IO) { Http.get(url(lat, lon)) }))
            Result.OK
        } catch (e: java.io.IOException) {
            Log.w(TAG, "Weather download failed", e)
            Result.NO_NETWORK
        } catch (e: org.json.JSONException) {
            Log.w(TAG, "Unexpected weather response", e)
            Result.NO_NETWORK
        }
    }

    /** Looks the city up again only after moving, so standing still costs no requests. */
    private suspend fun updateCity(lat: Double, lon: Double) {
        val language = Locale.getDefault().language
        val moved = store.cityDistance(lat, lon, language)
        if (moved != null && moved < 500f) return
        val city = cities.find(lat, lon)
        when {
            city != null -> store.saveCity(city, lat, lon, language)
            // Better no name than the name of a place left behind.
            moved == null || moved > 10_000f -> store.forgetCity()
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun locate(): Location? {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = lm.getProviders(true)
        val usable = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { it in providers }
        return try {
            val recent = providers.mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
            if (recent != null && System.currentTimeMillis() - recent.time < RECENT_MS) return recent
            usable.firstNotNullOfOrNull { current(lm, it) } ?: recent
        } catch (e: SecurityException) {
            Log.w(TAG, "Location not permitted right now", e)
            null
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun current(lm: LocationManager, provider: String): Location? = withTimeoutOrNull(30_000L) {
        suspendCancellableCoroutine { cont ->
            val cancel = CancellationSignal()
            cont.invokeOnCancellation { cancel.cancel() }
            lm.getCurrentLocation(provider, cancel, context.mainExecutor) { if (cont.isActive) cont.resume(it) }
        }
    }

    companion object {
        private const val TAG = "AtomWeather"
        /** Short enough for the city to follow a journey. */
        private const val RECENT_MS = 600_000L
        private val mutex = Mutex()

        /** The position is rounded to about 1 km before it leaves the watch. */
        fun url(lat: Double, lon: Double): String = String.format(
            Locale.ROOT,
            "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f" +
                "&current=temperature_2m,weather_code,is_day" +
                "&daily=temperature_2m_min,temperature_2m_max&timezone=auto&forecast_days=1",
            lat, lon,
        )

        fun parse(json: String): Weather {
            val root = JSONObject(json)
            val current = root.getJSONObject("current")
            val daily = root.getJSONObject("daily")
            return Weather(
                temperature = current.getDouble("temperature_2m").roundToInt(),
                low = daily.getJSONArray("temperature_2m_min").getDouble(0).roundToInt(),
                high = daily.getJSONArray("temperature_2m_max").getDouble(0).roundToInt(),
                kind = kind(current.getInt("weather_code"), current.getInt("is_day") == 1),
            )
        }

        /** WMO weather interpretation codes. */
        fun kind(code: Int, day: Boolean): WeatherKind = when (code) {
            0 -> if (day) WeatherKind.CLEAR_DAY else WeatherKind.CLEAR_NIGHT
            1, 2 -> if (day) WeatherKind.PARTLY_DAY else WeatherKind.PARTLY_NIGHT
            45, 48 -> WeatherKind.FOG
            in 51..67, in 80..82 -> WeatherKind.RAIN
            in 71..77, 85, 86 -> WeatherKind.SNOW
            in 95..99 -> WeatherKind.THUNDER
            else -> WeatherKind.CLOUDY
        }
    }
}
