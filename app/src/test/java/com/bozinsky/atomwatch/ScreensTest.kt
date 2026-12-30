package com.bozinsky.atomwatch

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "it-w233dp-h233dp-round-watch-xhdpi")
class ScreensTest {
    /** The store outlives a test, so put its settings back. */
    @After fun resetSettings() = with(Store.get(ApplicationProvider.getApplicationContext())) {
        setColor(LcdColor.GREEN)
        setHourFormat(HourFormat.SYSTEM)
        setApp(Store.CLOCK, null)
    }

    private fun texts(v: View): List<String> = when (v) {
        is TextView -> listOf(v.text.toString())
        is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else -> emptyList()
    }

    @Test fun setupListsPermissionsAndButtons() {
        val a = Robolectric.buildActivity(SetupActivity::class.java).setup().get()
        val all = texts(a.window.decorView)
        listOf("Colore sfondo", "Formato ora", "Tocco sull'ora", "Autorizza sensori e posizione", "Aggiorna città e meteo", "Pulsante PHONE", "Pulsante in basso a destra")
            .forEach { assertTrue("$it missing in $all", it in all) }
    }

    @Test fun pickerOffersAutomaticForPhone() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val a = Robolectric.buildActivity(AppPickerActivity::class.java, AppPickerActivity.intent(context, Store.PHONE)).setup().get()
        assertTrue("Automatico" in texts(a.window.decorView))
    }

    @Test fun colorPickerListsAndSavesColors() {
        val a = Robolectric.buildActivity(ColorPickerActivity::class.java).setup().get()
        val all = texts(a.window.decorView)
        assertTrue("$all", all.containsAll(listOf("LCD Verde", "LCD Ghiaccio", "LCD Viola", "Selezionato")))
        fun find(v: View): View? = when {
            v is TextView && v.text == "LCD Ghiaccio" -> v.parent as View
            v is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it)) }
            else -> null
        }
        find(a.window.decorView)!!.performClick()
        assertTrue(a.isFinishing)
        assertTrue(Store.get(a).color() == LcdColor.ICE)
    }

    private fun clickRow(root: View, text: String) {
        fun find(v: View): View? = when {
            v is TextView && v.text.toString() == text -> v.parent as View
            v is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it)) }
            else -> null
        }
        find(root)!!.performClick()
    }

    @Test fun hourFormatRowCyclesThroughFormats() {
        val a = Robolectric.buildActivity(SetupActivity::class.java).setup().get()
        val root = a.window.decorView
        assertTrue("Di sistema" in texts(root))
        for ((label, format) in listOf("24 ore" to HourFormat.H24, "12 ore (AM/PM)" to HourFormat.H12, "Di sistema" to HourFormat.SYSTEM)) {
            clickRow(root, "Formato ora")
            assertTrue(label in texts(root))
            assertTrue(Store.get(a).hourFormat() == format)
        }
    }

    @Test fun tappingTheTimeOpensTheClock() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        fun opened() = org.robolectric.Shadows.shadowOf(app).nextStartedActivity
        Launcher.openButton(app, Store.CLOCK)
        assertTrue(opened().action == android.provider.AlarmClock.ACTION_SHOW_ALARMS) // no clock app known

        val main = android.content.ComponentName("com.google.android.deskclock", "com.google.android.deskclock.Main")
        val pm = org.robolectric.Shadows.shadowOf(app.packageManager)
        pm.addActivityIfNotPresent(main)
        pm.addIntentFilterForActivity(main, android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply {
            addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        })
        Launcher.openButton(app, Store.CLOCK)
        assertTrue(opened().component == main)

        Store.get(app).setApp(Store.CLOCK, "a.b/a.b.C")
        Launcher.openButton(app, Store.CLOCK)
        assertTrue(opened().component == android.content.ComponentName("a.b", "a.b.C"))
    }
}
