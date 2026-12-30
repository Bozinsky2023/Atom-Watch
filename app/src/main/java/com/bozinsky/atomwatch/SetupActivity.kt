package com.bozinsky.atomwatch

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Round-screen friendly list of large rows. */
abstract class ListActivityBase : Activity() {
    private lateinit var column: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = resources.displayMetrics
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(d.widthPixels / 11, d.heightPixels / 6, d.widthPixels / 11, d.heightPixels / 4)
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFocusableInTouchMode = true
            addView(column)
            requestFocus() // rotary input
        })
    }

    protected fun clear() = column.removeAllViews()

    protected fun title(text: CharSequence) {
        column.addView(TextView(this).apply {
            this.text = text
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(LCD)
            setPadding(0, 0, 0, dp(8))
        })
    }

    protected fun row(title: CharSequence, subtitle: CharSequence? = null, swatch: LcdColor? = null, onClick: (() -> Unit)? = null): TextView {
        val label = TextView(this).apply { text = title; textSize = 14f; setTextColor(if (swatch == null) Color.WHITE else Color.BLACK) }
        val detail = TextView(this).apply {
            text = subtitle; textSize = 12f; setTextColor(if (swatch == null) LCD else Color.BLACK)
            visibility = if (subtitle == null) View.GONE else View.VISIBLE
        }
        column.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setPadding(dp(16), dp(6), dp(16), dp(6))
            setBackgroundResource(R.drawable.row)
            if (swatch != null) backgroundTintList = ColorStateList.valueOf(swatch.argb)
            addView(label); addView(detail)
            if (onClick != null) setOnClickListener { onClick() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })
        return detail
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private companion object { const val LCD = 0xFFA9BCA9.toInt() }
}

/** Permissions, weather refresh and button assignment. Opened from the app list or the face's edit button. */
class SetupActivity : ListActivityBase() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store by lazy { Store.get(this) }

    override fun onResume() {
        super.onResume()
        build()
    }

    private fun build() {
        clear()
        title(getString(R.string.app_name))

        val color = store.color()
        row(getString(R.string.background_color), getString(color.label), swatch = color) {
            startActivity(Intent(this, ColorPickerActivity::class.java))
        }
        lateinit var format: TextView
        format = row(getString(R.string.hour_format), getString(store.hourFormat().label)) {
            store.setHourFormat(store.hourFormat().next())
            format.setText(store.hourFormat().label)
        }
        permissionRow(R.string.permissions, R.string.permissions_sub, FOREGROUND)
        // Android only grants "all the time" after the basic permission, one request at a time.
        if (Health.granted(this, Manifest.permission.ACCESS_COARSE_LOCATION)) {
            permissionRow(R.string.background_location, R.string.background_location_sub, arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
        }
        if (Health.granted(this, Manifest.permission.BODY_SENSORS)) {
            permissionRow(R.string.background_sensors, R.string.background_sensors_sub, arrayOf(Manifest.permission.BODY_SENSORS_BACKGROUND))
        }

        lateinit var status: TextView
        status = row(getString(R.string.refresh_weather), "Open-Meteo.com") {
            status.setText(R.string.weather_updating)
            scope.launch {
                status.setText(when (WeatherUpdater(applicationContext).update()) {
                    WeatherUpdater.Result.OK -> R.string.weather_ok
                    WeatherUpdater.Result.NO_LOCATION -> R.string.weather_no_location
                    WeatherUpdater.Result.NO_NETWORK -> R.string.weather_no_network
                })
            }
        }
        buttonRow(R.string.button_clock, Store.CLOCK, R.string.default_app)
        buttonRow(R.string.button_phone, Store.PHONE, R.string.default_app)
        buttonRow(R.string.button_music, Store.MUSIC, R.string.default_app)
        buttonRow(R.string.button_left, Store.LEFT, R.string.not_set)
        buttonRow(R.string.button_right, Store.RIGHT, R.string.not_set)
    }

    private fun permissionRow(title: Int, subtitle: Int, permissions: Array<String>) {
        val missing = permissions.filter { !Health.granted(this, it) }
        row(getString(title), getString(if (missing.isEmpty()) R.string.granted else subtitle)) {
            if (missing.isNotEmpty()) requestPermissions(permissions, 1) // precise location must be asked with approximate
        }
    }

    private fun buttonRow(title: Int, button: String, fallback: Int) {
        row(getString(title), appLabel(store.app(button)) ?: getString(fallback)) {
            startActivity(AppPickerActivity.intent(this, button))
        }
    }

    private fun appLabel(component: String?): CharSequence? {
        val name = component?.let(ComponentName::unflattenFromString) ?: return null
        return try {
            packageManager.getActivityInfo(name, PackageManager.ComponentInfoFlags.of(0)).loadLabel(packageManager)
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        Health.subscribe(this)
        if (Manifest.permission.ACCESS_COARSE_LOCATION in permissions && Health.granted(this, Manifest.permission.ACCESS_COARSE_LOCATION)) {
            scope.launch { WeatherUpdater(applicationContext).update() }
        }
        build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        val FOREGROUND = arrayOf(
            Manifest.permission.ACTIVITY_RECOGNITION,
            Manifest.permission.BODY_SENSORS,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
        )
    }
}

/** Chooses the tint of the LCD panel; every row is painted in its own colour. */
class ColorPickerActivity : ListActivityBase() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store.get(this)
        val current = store.color()
        title(getString(R.string.background_color))
        for (color in LcdColor.entries) {
            row(getString(color.label), if (color == current) getString(R.string.selected) else null, swatch = color) {
                store.setColor(color)
                finish()
            }
        }
    }
}

/** Assigns an installed app to the time or to one of the four buttons. */
class AppPickerActivity : ListActivityBase() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val button = intent.getStringExtra(EXTRA_BUTTON) ?: return finish()
        title(getString(when (button) {
            Store.CLOCK -> R.string.button_clock
            Store.PHONE -> R.string.button_phone
            Store.MUSIC -> R.string.button_music
            Store.LEFT -> R.string.button_left
            else -> R.string.button_right
        }))
        if (button in listOf(Store.CLOCK, Store.PHONE, Store.MUSIC)) row(getString(R.string.default_app)) { choose(button, null) }
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        packageManager.queryIntentActivities(query, PackageManager.ResolveInfoFlags.of(0))
            .map { it.loadLabel(packageManager).toString() to ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
            .sortedBy { it.first.lowercase() }
            .forEach { (label, component) -> row(label) { choose(button, component.flattenToString()) } }
    }

    private fun choose(button: String, component: String?) {
        Store.get(this).setApp(button, component)
        finish()
    }

    companion object {
        private const val EXTRA_BUTTON = "button"
        fun intent(context: Context, button: String): Intent =
            Intent(context, AppPickerActivity::class.java).putExtra(EXTRA_BUTTON, button)
    }
}
