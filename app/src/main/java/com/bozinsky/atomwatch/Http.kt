package com.bozinsky.atomwatch

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Http {
    /** Blocking GET; call it from an IO thread. */
    fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 15_000
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
