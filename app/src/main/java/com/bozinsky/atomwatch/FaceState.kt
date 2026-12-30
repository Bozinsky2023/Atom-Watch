package com.bozinsky.atomwatch

import java.time.LocalTime
import java.time.ZonedDateTime

enum class WeatherKind { CLEAR_DAY, CLEAR_NIGHT, PARTLY_DAY, PARTLY_NIGHT, CLOUDY, FOG, RAIN, SNOW, THUNDER }

/** Everything the painter needs for one frame. A null means "no data" and is drawn as dashes. */
data class FaceState(
    val time: ZonedDateTime,
    val is24Hour: Boolean,
    val battery: Int,
    val temperature: Int? = null,
    val low: Int? = null,
    val high: Int? = null,
    val weather: WeatherKind? = null,
    val sunrise: LocalTime? = null,
    val sunset: LocalTime? = null,
    val alarm: LocalTime? = null,
    val kcal: Int? = null,
    val km: Double? = null,
    val bpm: Int? = null,
    val steps: Int? = null,
    /** 0 = new moon, 0.5 = full moon, 1 = next new moon. */
    val moonPhase: Double = 0.5,
    val color: LcdColor = LcdColor.GREEN,
    val city: String? = null,
) {
    companion object {
        /** The values of the reference design; used for headless previews and tests. */
        fun sample(time: ZonedDateTime) = FaceState(
            time = time, is24Hour = true, battery = 80,
            temperature = 25, low = 25, high = 25, weather = WeatherKind.RAIN,
            sunrise = LocalTime.of(5, 41), sunset = LocalTime.of(18, 24),
            alarm = LocalTime.of(7, 36), kcal = 321, km = 4.5, bpm = 72, steps = 6789, city = "Roma",
        )
    }
}
