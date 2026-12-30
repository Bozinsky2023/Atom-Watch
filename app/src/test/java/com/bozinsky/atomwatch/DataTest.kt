package com.bozinsky.atomwatch

import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DataTest {
    /** The store outlives a test, so put its settings back. */
    @After fun resetSettings() = with(Store.get(ApplicationProvider.getApplicationContext())) {
        setColor(LcdColor.GREEN)
        setHourFormat(HourFormat.SYSTEM)
        setApp(Store.CLOCK, null)
    }

    private fun near(expected: String, actual: LocalTime) = assertTrue(
        "expected $expected, got $actual",
        abs(ChronoUnit.MINUTES.between(LocalTime.parse(expected), actual)) <= 3,
    )

    @Test fun sunTimesMatchAlmanac() {
        val rome = ZoneId.of("Europe/Rome")
        Astro.sunTimes(LocalDate.of(2024, 6, 21), 41.89, 12.48, rome)!!.let { near("05:35", it.sunrise); near("20:49", it.sunset) }
        Astro.sunTimes(LocalDate.of(2024, 12, 21), 41.89, 12.48, rome)!!.let { near("07:34", it.sunrise); near("16:42", it.sunset) }
        Astro.sunTimes(LocalDate.of(2024, 6, 21), 40.71, -74.01, ZoneId.of("America/New_York"))!!.let { near("05:25", it.sunrise); near("20:31", it.sunset) }
        assertNull(Astro.sunTimes(LocalDate.of(2024, 6, 21), 78.2, 15.6, ZoneId.of("Arctic/Longyearbyen")))
    }

    @Test fun moonPhaseMatchesKnownEclipses() {
        // Solar eclipse = new moon, lunar eclipse = full moon.
        val new = Astro.moonPhase(Instant.parse("2024-04-08T18:21:00Z"))
        assertTrue("$new", new < 0.03 || new > 0.97)
        assertEquals(0.5, Astro.moonPhase(Instant.parse("2025-03-14T06:55:00Z")), 0.03)
    }

    @Test fun parsesOpenMeteoResponse() {
        val json = """{"latitude":41.9,"longitude":12.5,"current":{"time":"2026-12-30T20:00","interval":900,
            "temperature_2m":-0.6,"weather_code":61,"is_day":0},
            "daily":{"time":["2026-12-30"],"temperature_2m_min":[-3.4],"temperature_2m_max":[7.5]}}"""
        assertEquals(Weather(-1, -3, 8, WeatherKind.RAIN), WeatherUpdater.parse(json))
        assertEquals(WeatherKind.CLEAR_NIGHT, WeatherUpdater.kind(0, false))
        assertEquals(WeatherKind.CLOUDY, WeatherUpdater.kind(3, true))
        assertEquals(WeatherKind.SNOW, WeatherUpdater.kind(86, true))
        assertTrue(WeatherUpdater.url(41.89193, 12.51133).contains("latitude=41.89&longitude=12.51&"))
    }

    @Test fun dailyTotalsResetAtMidnight() {
        val store = Store.get(ApplicationProvider.getApplicationContext())
        val today = LocalDate.now()
        assertNull(store.steps(today))
        store.saveSteps(6789, today)
        assertEquals(6789, store.steps(today))
        assertEquals(5.09, store.km(today)!!, 0.01) // estimated from steps
        store.saveMeters(4500.0, today)
        assertEquals(4.5, store.km(today)!!, 0.001)
        assertEquals(0, store.steps(today.plusDays(1)))
    }

    @Test fun colorIsRememberedAndDefaultsToGreen() {
        val store = Store.get(ApplicationProvider.getApplicationContext())
        assertEquals(LcdColor.GREEN, store.color())
        store.setColor(LcdColor.AMBER)
        assertEquals(LcdColor.AMBER, store.color())
        assertEquals(LcdColor.GREEN, LcdColor.of("REMOVED"))
    }

    @Test fun hourFormatOverridesTheSystem() {
        val store = Store.get(ApplicationProvider.getApplicationContext())
        assertEquals(HourFormat.SYSTEM, store.hourFormat())
        assertTrue(HourFormat.SYSTEM.is24(system = true) && !HourFormat.SYSTEM.is24(system = false))
        assertTrue(HourFormat.H24.is24(system = false) && !HourFormat.H12.is24(system = true))
        store.setHourFormat(HourFormat.H12)
        assertEquals(HourFormat.H12, store.hourFormat())
        assertEquals(HourFormat.SYSTEM, HourFormat.of("REMOVED"))
    }

    @Test fun cityLabels() {
        assertEquals(listOf("ROMA"), CityLabel.lines("Roma"))
        assertEquals(listOf("FORLI"), CityLabel.lines("Forlì"))
        assertEquals(listOf("REGGIO", "NELL'EMILIA"), CityLabel.lines("Reggio nell’Emilia"))
        assertEquals(listOf("CASTELLAMMARE", "DI STABIA"), CityLabel.lines("Castellammare di Stabia"))
        assertEquals(listOf("SAINT-", "ETIENNE"), CityLabel.lines("Saint-Étienne"))
    }

    @Test fun cityLookup() {
        fun address(city: String?, area: String?) = android.location.Address(java.util.Locale.ITALY).apply { locality = city; subAdminArea = area }
        assertEquals("Tivoli", CityFinder.pick(listOf(address(null, "Roma"), address("Tivoli", "Roma"))))
        assertEquals("Roma", CityFinder.pick(listOf(address(null, "Roma"))))
        assertNull(CityFinder.pick(emptyList()))
        assertEquals("Tivoli", CityFinder.parse("""{"city":"Tivoli","locality":"Villa Adriana"}"""))
        assertEquals("Villa Adriana", CityFinder.parse("""{"city":"","locality":"Villa Adriana"}"""))
        assertNull(CityFinder.parse("{}"))
    }

    @Test fun cityIsKeptPerPlaceAndLanguage() {
        val store = Store.get(ApplicationProvider.getApplicationContext())
        assertNull(store.cityDistance(41.89, 12.51, "it"))
        store.saveCity("Roma", 41.89, 12.51, "it")
        assertEquals("Roma", store.city())
        assertTrue(store.cityDistance(41.891, 12.51, "it")!! < 500)
        assertTrue(store.cityDistance(45.46, 9.19, "it")!! > 400_000)
        assertNull(store.cityDistance(41.89, 12.51, "en"))
        store.forgetCity()
        assertNull(store.city())
    }

    @Test fun oldReadingsExpire() {
        val store = Store.get(ApplicationProvider.getApplicationContext())
        val now = System.currentTimeMillis()
        store.saveHeartRate(72, now)
        assertEquals(72, store.heartRate(now + 60_000))
        assertNull(store.heartRate(now + 2 * 3_600_000))
        store.saveWeather(Weather(25, 20, 30, WeatherKind.RAIN), now)
        assertEquals(25, store.weather(now)!!.temperature)
        assertNull(store.weather(now + 7 * 3_600_000))
    }
}
