package com.bozinsky.atomwatch

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.concurrent.futures.await
import androidx.health.services.client.HealthServices
import androidx.health.services.client.PassiveListenerService
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.IntervalDataPoint
import androidx.health.services.client.data.PassiveListenerConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** Receives daily totals and background heart rate from Wear OS Health Services. */
class HealthListenerService : PassiveListenerService() {
    override fun onNewDataPointsReceived(dataPoints: DataPointContainer) {
        val store = Store.get(this)
        // Readings can arrive late, so file each total under the day it was measured.
        val boot = Instant.ofEpochMilli(System.currentTimeMillis() - SystemClock.elapsedRealtime())
        fun day(p: IntervalDataPoint<*>) = p.getEndInstant(boot).atZone(ZoneId.systemDefault()).toLocalDate()
        dataPoints.getData(DataType.STEPS_DAILY).maxByOrNull { it.endDurationFromBoot }?.let { store.saveSteps(it.value, day(it)) }
        dataPoints.getData(DataType.CALORIES_DAILY).maxByOrNull { it.endDurationFromBoot }?.let { store.saveKcal(it.value, day(it)) }
        dataPoints.getData(DataType.DISTANCE_DAILY).maxByOrNull { it.endDurationFromBoot }?.let { store.saveMeters(it.value, day(it)) }
        dataPoints.getData(DataType.HEART_RATE_BPM).lastOrNull { it.value > 0 }?.let { store.saveHeartRate(it.value.toInt()) }
    }
}

object Health {
    private const val TAG = "AtomHealth"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun granted(context: Context, permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** (Re)subscribes to whatever the watch supports and the user has allowed. */
    fun subscribe(context: Context) {
        val app = context.applicationContext
        val activity = granted(app, Manifest.permission.ACTIVITY_RECOGNITION)
        val heart = granted(app, Manifest.permission.BODY_SENSORS)
        if (!activity && !heart) return
        val wanted = buildSet<DataType<*, *>> {
            if (activity) { add(DataType.STEPS_DAILY); add(DataType.CALORIES_DAILY); add(DataType.DISTANCE_DAILY) }
            if (heart) add(DataType.HEART_RATE_BPM)
        }
        attempt {
            val client = HealthServices.getClient(app).passiveMonitoringClient
            val types = wanted intersect client.getCapabilitiesAsync().await().supportedDataTypesPassiveMonitoring
            if (types.isNotEmpty()) {
                val config = PassiveListenerConfig.builder().setDataTypes(types).build()
                client.setPassiveListenerServiceAsync(HealthListenerService::class.java, config).await()
            }
        }
    }

    /** Asks for data that Health Services is still batching. */
    fun flush(context: Context) {
        val app = context.applicationContext
        if (!granted(app, Manifest.permission.ACTIVITY_RECOGNITION) && !granted(app, Manifest.permission.BODY_SENSORS)) return
        attempt { HealthServices.getClient(app).passiveMonitoringClient.flushAsync().await() }
    }

    /** Health Services lives in another process and may be missing or restarting: never let that crash the face. */
    private fun attempt(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Health Services request failed", e)
            }
        }
    }
}

/** On-demand heart rate reading: stops at the first stable value or after 30 seconds. */
class HeartRateMeter(private val context: Context) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { stop() }
    private var valid = 0
    private var running = false

    @SuppressLint("MissingPermission")
    fun measure(): Boolean {
        if (running) return true
        if (!Health.granted(context, Manifest.permission.BODY_SENSORS)) return false
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_HEART_RATE) ?: return false
        valid = 0
        running = sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        if (running) handler.postDelayed(timeout, 30_000L)
        return running
    }

    fun stop() {
        handler.removeCallbacks(timeout)
        if (running) sensors?.unregisterListener(this)
        running = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        val bpm = event.values[0].toInt()
        if (bpm <= 0 || event.accuracy == SensorManager.SENSOR_STATUS_NO_CONTACT) return
        Store.get(context).saveHeartRate(bpm)
        if (++valid >= 5) stop()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
