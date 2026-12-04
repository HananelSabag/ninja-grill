package com.example.mygrill.ui

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * How the phone is being tipped, -1..1 each way, so the grill can turn a few degrees in its place.
 * Whatever way the phone is held becomes "straight" within a couple of seconds: only movement
 * counts. Off with the screen, and when the phone's animations are switched off.
 */
@Composable
fun rememberTilt(): State<Offset> {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val tilt = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(lifecycle) {
        val sensors = context.getSystemService(SensorManager::class.java)
        val gravity = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val still = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        if (sensors == null || gravity == null || still) return@DisposableEffect onDispose { }
        val listener = object : SensorEventListener {
            var base: Offset? = null
            override fun onSensorChanged(e: SensorEvent) {
                val now = Offset(e.values[0], e.values[1])
                val b = base ?: now
                base = b + (now - b) * 0.012f
                val want = Offset(((now.x - b.x) / RANGE).coerceIn(-1f, 1f), ((now.y - b.y) / RANGE).coerceIn(-1f, 1f))
                val next = tilt.value + (want - tilt.value) * 0.18f
                // Hand tremor below this is noise: not worth a frame.
                if ((next - tilt.value).getDistance() > 0.002f) tilt.value = next
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> sensors.registerListener(listener, gravity, SensorManager.SENSOR_DELAY_GAME)
                Lifecycle.Event.ON_PAUSE -> sensors.unregisterListener(listener)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            sensors.unregisterListener(listener)
        }
    }
    return tilt
}

/** Gravity change (m/s²) that turns the grill all the way. */
private const val RANGE = 3.2f
