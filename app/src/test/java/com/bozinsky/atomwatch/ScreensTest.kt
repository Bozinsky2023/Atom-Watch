package com.bozinsky.atomwatch

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "it-w233dp-h233dp-round-watch-xhdpi")
class ScreensTest {
    private fun texts(v: View): List<String> = when (v) {
        is TextView -> listOf(v.text.toString())
        is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else -> emptyList()
    }

    @Test fun setupListsPermissionsAndButtons() {
        val a = Robolectric.buildActivity(SetupActivity::class.java).setup().get()
        val all = texts(a.window.decorView)
        listOf("Colore sfondo", "Autorizza sensori e posizione", "Aggiorna città e meteo", "Pulsante PHONE", "Pulsante in basso a destra")
            .forEach { assertTrue("$it missing in $all", it in all) }
    }

    @Test fun pickerOffersAutomaticForPhone() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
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
}
