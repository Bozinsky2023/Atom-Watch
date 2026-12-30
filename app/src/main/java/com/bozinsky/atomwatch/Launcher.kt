package com.bozinsky.atomwatch

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.AlarmClock
import android.util.Log

/** Opens the app behind each control of the face. */
object Launcher {
    fun openButton(context: Context, button: String) {
        val chosen = Store.get(context).app(button)?.let(ComponentName::unflattenFromString)
        val candidates = buildList {
            chosen?.let { add(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(it)) }
            when (button) {
                Store.PHONE -> add(Intent(Intent.ACTION_DIAL))
                Store.CLOCK -> addAll(clockApps(context))
                Store.MUSIC -> add(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))
            }
        }
        // Nothing chosen, or the app is gone: let the user pick one.
        if (candidates.none { start(context, it) }) start(context, AppPickerActivity.intent(context, button))
    }

    /** Wear OS has no standard way to open "the clock", so look for the one that came with the watch. */
    private fun clockApps(context: Context): List<Intent> {
        val pm = context.packageManager
        val alarms = Intent(AlarmClock.ACTION_SHOW_ALARMS)
        val handler = pm.resolveActivity(alarms, PackageManager.ResolveInfoFlags.of(0))?.activityInfo?.packageName
        return (CLOCK_PACKAGES + handler).filterNotNull().distinct().mapNotNull(pm::getLaunchIntentForPackage) + alarms
    }

    /** Google (Pixel Watch and most others), then Samsung, which splits its clock into several apps. */
    private val CLOCK_PACKAGES = listOf("com.google.android.deskclock", "com.samsung.android.watch.worldclock")

    fun openAlarms(context: Context) = start(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))

    fun openBattery(context: Context) = start(context, Intent(Intent.ACTION_POWER_USAGE_SUMMARY))

    fun openSetup(context: Context) = start(context, Intent(context, SetupActivity::class.java))

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        Log.i("AtomLauncher", "No app for $intent")
        false
    } catch (e: SecurityException) {
        Log.w("AtomLauncher", "Not allowed: $intent", e)
        false
    }
}
