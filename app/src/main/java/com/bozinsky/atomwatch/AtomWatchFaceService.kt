package com.bozinsky.atomwatch

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Rect
import android.os.BatteryManager
import android.text.format.DateFormat
import android.view.SurfaceHolder
import android.widget.Toast
import androidx.wear.watchface.CanvasType
import androidx.wear.watchface.ComplicationSlotsManager
import androidx.wear.watchface.DrawMode
import androidx.wear.watchface.Renderer
import androidx.wear.watchface.TapType
import androidx.wear.watchface.WatchFace
import androidx.wear.watchface.WatchFaceService
import androidx.wear.watchface.WatchFaceType
import androidx.wear.watchface.WatchState
import androidx.wear.watchface.style.CurrentUserStyleRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

class AtomWatchFaceService : WatchFaceService() {

    override suspend fun createWatchFace(
        surfaceHolder: SurfaceHolder,
        watchState: WatchState,
        complicationSlotsManager: ComplicationSlotsManager,
        currentUserStyleRepository: CurrentUserStyleRepository,
    ): WatchFace {
        val renderer = AtomRenderer(this, surfaceHolder, watchState, currentUserStyleRepository)
        return WatchFace(WatchFaceType.DIGITAL, renderer).setTapListener(object : WatchFace.TapListener {
            override fun onTapEvent(tapType: Int, tapEvent: androidx.wear.watchface.TapEvent, complicationSlot: androidx.wear.watchface.ComplicationSlot?) {
                if (tapType == TapType.UP) {
                    FacePainter.zoneAt(tapEvent.xPos, tapEvent.yPos, renderer.size)?.let(renderer::onTap)
                }
            }
        })
    }
}

private class AtomRenderer(
    private val context: Context,
    surfaceHolder: SurfaceHolder,
    private val watchState: WatchState,
    styles: CurrentUserStyleRepository,
) : Renderer.CanvasRenderer2<AtomRenderer.Assets>(
    surfaceHolder, styles, watchState, CanvasType.HARDWARE, FRAME_MS, clearWithBackgroundTintBeforeRenderingHighlightLayer = false,
) {
    class Assets : SharedAssets {
        override fun onDestroy() = Unit
    }

    private val store = Store.get(context)
    private val painter = FacePainter()
    private val weather = WeatherUpdater(context)
    private val heart = HeartRateMeter(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile var size = 466
        private set
    @Volatile private var battery = 100
    @Volatile private var alarm: LocalTime? = null
    private var sun: Pair<Any, Astro.SunTimes?>? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) = when (intent.action) {
            Intent.ACTION_BATTERY_CHANGED -> readBattery(intent)
            else -> readAlarm()
        }
    }

    init {
        if (!watchState.isHeadless) {
            // The battery broadcast is sticky, so this also delivers the current level.
            context.registerReceiver(receiver, IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            })?.let { if (it.action == Intent.ACTION_BATTERY_CHANGED) readBattery(it) }
            readAlarm()
            Health.subscribe(context)
            scope.launch {
                watchState.isVisible.collectLatest { visible ->
                    if (visible != true) {
                        heart.stop()
                        return@collectLatest
                    }
                    while (true) {
                        Health.flush(context)
                        refreshWeatherIfStale()
                        delay(CHECK_MS)
                    }
                }
            }
        }
    }

    private var lastAttempt = 0L

    private fun refreshWeatherIfStale() {
        val now = System.currentTimeMillis()
        if (now - store.weatherAt() < WEATHER_MS || now - lastAttempt < CHECK_MS) return
        lastAttempt = now
        scope.launch { weather.update() }
    }

    private fun readBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level >= 0 && scale > 0) battery = level * 100 / scale
    }

    private fun readAlarm() {
        val next = context.getSystemService(AlarmManager::class.java)?.nextAlarmClock
        alarm = next?.let { Instant.ofEpochMilli(it.triggerTime).atZone(java.time.ZoneId.systemDefault()).toLocalTime() }
    }

    fun onTap(zone: FacePainter.Zone) {
        when (zone) {
            FacePainter.Zone.PHONE -> Launcher.openButton(context, Store.PHONE)
            FacePainter.Zone.MUSIC -> Launcher.openButton(context, Store.MUSIC)
            FacePainter.Zone.SHORTCUT_LEFT -> Launcher.openButton(context, Store.LEFT)
            FacePainter.Zone.SHORTCUT_RIGHT -> Launcher.openButton(context, Store.RIGHT)
            FacePainter.Zone.TIME -> Launcher.openButton(context, Store.CLOCK)
            FacePainter.Zone.ALARM -> Launcher.openAlarms(context)
            FacePainter.Zone.BATTERY -> Launcher.openBattery(context)
            FacePainter.Zone.WEATHER, FacePainter.Zone.CITY ->
                if (Health.granted(context, android.Manifest.permission.ACCESS_COARSE_LOCATION)) {
                    toast(R.string.weather_updating)
                    scope.launch {
                        toast(when (weather.update()) {
                            WeatherUpdater.Result.OK -> R.string.weather_ok
                            WeatherUpdater.Result.NO_LOCATION -> R.string.weather_no_location
                            WeatherUpdater.Result.NO_NETWORK -> R.string.weather_no_network
                        })
                    }
                } else Launcher.openSetup(context)
            FacePainter.Zone.HEART -> if (heart.measure()) toast(R.string.measuring) else Launcher.openSetup(context)
            FacePainter.Zone.STEPS ->
                if (!Health.granted(context, android.Manifest.permission.ACTIVITY_RECOGNITION)) Launcher.openSetup(context)
                else Health.flush(context)
        }
    }

    private fun toast(text: Int) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    private fun state(now: ZonedDateTime): FaceState {
        if (watchState.isHeadless) return FaceState.sample(now).copy(color = store.color(), is24Hour = store.hourFormat().is24(system = true))
        val millis = now.toInstant().toEpochMilli()
        val today: LocalDate = now.toLocalDate()
        val w = store.weather(millis)
        val times = sunTimes(now)
        return FaceState(
            time = now,
            is24Hour = store.hourFormat().is24(DateFormat.is24HourFormat(context)),
            battery = battery,
            temperature = w?.temperature, low = w?.low, high = w?.high, weather = w?.kind,
            sunrise = times?.sunrise, sunset = times?.sunset,
            alarm = alarm,
            kcal = store.kcal(today), km = store.km(today), steps = store.steps(today),
            bpm = store.heartRate(millis),
            moonPhase = Astro.moonPhase(now.toInstant()),
            color = store.color(),
            city = store.city(),
        )
    }

    private fun sunTimes(now: ZonedDateTime): Astro.SunTimes? {
        val place = store.location() ?: return null
        val key = Triple(now.toLocalDate(), place, now.zone)
        sun?.let { if (it.first == key) return it.second }
        return Astro.sunTimes(now.toLocalDate(), place.first, place.second, now.zone).also { sun = key to it }
    }

    override suspend fun createSharedAssets() = Assets()

    override fun render(canvas: Canvas, bounds: Rect, zonedDateTime: ZonedDateTime, sharedAssets: Assets) {
        size = minOf(bounds.width(), bounds.height())
        val state = state(zonedDateTime)
        if (renderParameters.drawMode == DrawMode.AMBIENT) painter.drawAmbient(canvas, size, state)
        else painter.drawInteractive(canvas, size, state)
    }

    /** The face has no editable complications to highlight. */
    override fun renderHighlightLayer(canvas: Canvas, bounds: Rect, zonedDateTime: ZonedDateTime, sharedAssets: Assets) = Unit

    override fun onDestroy() {
        if (!watchState.isHeadless) {
            context.unregisterReceiver(receiver)
            heart.stop()
        }
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val FRAME_MS = 1000L
        const val CHECK_MS = 5 * 60_000L
        const val WEATHER_MS = 30 * 60_000L
    }
}
