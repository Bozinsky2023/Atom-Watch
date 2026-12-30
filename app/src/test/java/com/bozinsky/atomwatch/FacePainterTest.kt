package com.bozinsky.atomwatch

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Renders with the real Android graphics stack; images land in app/build/renders for inspection. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33])
class FacePainterTest {
    private val painter = FacePainter()
    private val reference = FaceState.sample(ZonedDateTime.of(2026, 12, 30, 20, 3, 53, 0, ZoneId.of("Europe/Rome")))

    private fun render(name: String, state: FaceState, size: Int = 466, ambient: Boolean = false): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (ambient) painter.drawAmbient(c, size, state) else painter.drawInteractive(c, size, state)
        val out = File("build/renders/$name.png")
        out.parentFile!!.mkdirs()
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    @Test fun rendersReferenceDesign() {
        val bmp = render("reference", reference)
        assertEquals(Color.BLACK, bmp.getPixel(2, 2))
        assertEquals(0xFF181C18.toInt(), bmp.getPixel(70, 297)) // status bar
        render("reference2x", reference, 932)
    }

    @Test fun rendersOtherStates() {
        val t = reference.time
        WeatherKind.entries.forEachIndexed { i, k ->
            render("weather_${k.name.lowercase()}", reference.copy(
                weather = k, moonPhase = i / 9.0, temperature = -12 + i * 5, low = -10 + i, high = i * 4 - 5,
                time = t.withMonth(i + 1).withDayOfMonth(10 + i).withHour(i * 2).withMinute(14 + i * 5).withSecond(6 + i),
                is24Hour = i % 2 == 0, battery = i * 12, steps = 12345 + i * 9999, alarm = LocalTime.of(i * 2 + 1, 48 - i),
            ))
        }
        render("empty", FaceState(time = t.withMonth(11).withDayOfMonth(4), is24Hour = false, battery = 100))
    }

    @Test fun panelFollowsChosenColor() {
        // Same painter throughout, so a stale cached background would be caught.
        for (color in LcdColor.entries) {
            val bmp = render("color_${color.name.lowercase()}", reference.copy(color = color))
            val wanted = color.argb
            val got = bmp.getPixel(240, 150)
            for (shift in listOf(0, 8, 16)) {
                assertEquals(color.name, (wanted shr shift and 255).toDouble(), (got shr shift and 255).toDouble(), 3.0)
            }
            assertTrue("${color.name} contrast", (Color.luminance(wanted) + .05) / .05 > 6)
            val ambient = render("ambient_${color.name.lowercase()}", reference.copy(color = color), ambient = true)
            assertTrue(color.name, (150 until 260).any { y -> (165 until 370).any { x -> ambient.getPixel(x, y) == wanted } })
        }
    }

    @Test fun ambientKeepsMostPixelsOff() {
        val bmp = render("ambient", reference, ambient = true)
        var lit = 0
        for (y in 0 until 466) for (x in 0 until 466) if (bmp.getPixel(x, y) != Color.BLACK) lit++
        val share = lit / (Math.PI * 233 * 233)
        println("ambient lit share: $share")
        assertTrue("lit share $share", share < 0.15)
    }

    @Test fun rendersCitiesInsideTheirWindow() {
        val none = render("city_none", reference.copy(city = null))
        val names = listOf("Roma", "Forlì", "Milano", "L'Aquila", "Castellammare di Stabia", "Reggio nell'Emilia",
            "Francavilla", "San Benedetto del Tronto", "Saint-Étienne", "Llanfairpwllgwyngyllgogerychwyrndrobwllll", "東京")
        names.forEachIndexed { i, name ->
            val bmp = render("city_$i", reference.copy(city = name))
            var changed = 0
            for (y in 0 until 466) for (x in 0 until 466) if (bmp.getPixel(x, y) != none.getPixel(x, y)) {
                changed++
                assertTrue("$name touches $x,$y", x in 176..288 && y in 284..310)
            }
            assertTrue("$name is not drawn", changed > 20)
        }
    }

    @Test fun countersHaveNoLeadingZeros() {
        // With padding zeros these would light the cells to the left of the number.
        val s = reference.copy(battery = 5, bpm = 60, steps = 42, km = 0.4, kcal = 7)
        val small = render("small_numbers", s)
        val ink = 0xFF020302.toInt()
        fun inked(x: IntRange, y: IntRange) = y.any { j -> x.any { i -> small.getPixel(i, j) == ink } }
        assertTrue(!inked(80..122, 164..180))
        assertTrue(inked(126..146, 164..180))
        assertTrue(!inked(320..336, 328..341))
        assertTrue(!inked(140..238, 364..412))
        assertTrue(!inked(197..212, 342..354))
        assertTrue(!inked(84..134, 315..328))
    }

    @Test fun touchZones() {
        fun at(x: Int, y: Int) = FacePainter.zoneAt(x, y, 466)
        assertEquals(FacePainter.Zone.PHONE, at(81, 77))
        assertEquals(FacePainter.Zone.MUSIC, at(388, 79))
        assertEquals(FacePainter.Zone.SHORTCUT_LEFT, at(81, 385))
        assertEquals(FacePainter.Zone.SHORTCUT_RIGHT, at(386, 385))
        assertEquals(FacePainter.Zone.WEATHER, at(296, 90))
        assertEquals(FacePainter.Zone.WEATHER, at(150, 95))
        assertEquals(FacePainter.Zone.ALARM, at(340, 298))
        assertEquals(FacePainter.Zone.BATTERY, at(100, 172))
        assertEquals(FacePainter.Zone.HEART, at(345, 335))
        assertEquals(FacePainter.Zone.STEPS, at(220, 390))
        assertEquals(FacePainter.Zone.CITY, at(232, 297))
        assertEquals(FacePainter.Zone.TIME, at(233, 233))
        assertEquals(FacePainter.Zone.TIME, at(396, 225)) // seconds
        assertNull(at(100, 233)) // date
        assertEquals(FacePainter.Zone.ALARM, FacePainter.zoneAt(340 * 454 / 466, 298 * 454 / 466, 454))
    }

    @Test fun twelveHourClock() {
        assertEquals(12, FacePainter.displayHour(0, false))
        assertEquals(12, FacePainter.displayHour(12, false))
        assertEquals(8, FacePainter.displayHour(20, false))
        assertEquals(0, FacePainter.displayHour(0, true))
    }
}
