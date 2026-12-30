package com.bozinsky.atomwatch

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume

/** Turns the watch's position into a city name: Android's own geocoder first, BigDataCloud if it has no answer. */
class CityFinder(private val context: Context) {
    suspend fun find(lat: Double, lon: Double): String? = fromSystem(lat, lon) ?: fromWeb(lat, lon)

    private suspend fun fromSystem(lat: Double, lon: Double): String? {
        if (!Geocoder.isPresent()) return null
        return withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine { cont ->
                Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 5, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) { if (cont.isActive) cont.resume(pick(addresses)) }
                    override fun onError(message: String?) {
                        Log.i(TAG, "Geocoder: $message")
                        if (cont.isActive) cont.resume(null)
                    }
                })
            }
        }
    }

    private suspend fun fromWeb(lat: Double, lon: Double): String? = try {
        parse(withContext(Dispatchers.IO) { Http.get(url(lat, lon, Locale.getDefault().language)) })
    } catch (e: IOException) {
        Log.w(TAG, "City lookup failed", e)
        null
    } catch (e: JSONException) {
        Log.w(TAG, "Unexpected city response", e)
        null
    }

    companion object {
        private const val TAG = "AtomCity"

        fun pick(addresses: List<Address>): String? =
            addresses.firstNotNullOfOrNull { it.locality?.ifBlank { null } }
                ?: addresses.firstNotNullOfOrNull { it.subAdminArea?.ifBlank { null } }

        /** Rounded to about 1 km, like the weather request. */
        fun url(lat: Double, lon: Double, language: String): String = String.format(
            Locale.ROOT,
            "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=%.2f&longitude=%.2f&localityLanguage=%s",
            lat, lon, language,
        )

        fun parse(json: String): String? {
            val o = JSONObject(json)
            return listOf("city", "locality").firstNotNullOfOrNull { o.optString(it).ifBlank { null } }
        }
    }
}
