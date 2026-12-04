package com.novaone.app.ui.screens

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import com.novaone.app.core.Fmt
import com.novaone.app.core.pick
import com.novaone.app.ui.*
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Magnetic heading in degrees (0..360, phone-top direction) plus sensor status. */
internal data class CompassReading(val heading: Float, val accuracy: Int, val hasSensor: Boolean, val ready: Boolean)

@Composable
internal fun rememberCompassReading(): State<CompassReading> {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val state = remember { mutableStateOf(CompassReading(0f, SensorManager.SENSOR_STATUS_UNRELIABLE, true, false)) }
    DisposableEffect(owner) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rot = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val mag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val has = rot != null || (acc != null && mag != null)
        if (!has) state.value = CompassReading(0f, SensorManager.SENSOR_STATUS_UNRELIABLE, false, false)

        val listener = object : SensorEventListener {
            val r = FloatArray(9)
            val r2 = FloatArray(9)
            val o = FloatArray(3)
            val grav = FloatArray(3)
            val geo = FloatArray(3)
            var hasG = false
            var hasM = false
            var sinA = 0f
            var cosA = 0f
            var started = false
            var accuracy = SensorManager.SENSOR_STATUS_UNRELIABLE

            override fun onAccuracyChanged(sensor: Sensor?, a: Int) {
                accuracy = a
            }

            override fun onSensorChanged(e: SensorEvent) {
                var ok = false
                when (e.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(r, e.values)
                        ok = true
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        for (i in 0..2) grav[i] = if (hasG) grav[i] + 0.15f * (e.values[i] - grav[i]) else e.values[i]
                        hasG = true
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        for (i in 0..2) geo[i] = if (hasM) geo[i] + 0.15f * (e.values[i] - geo[i]) else e.values[i]
                        hasM = true
                    }
                }
                if (e.sensor.type != Sensor.TYPE_ROTATION_VECTOR && rot == null && hasG && hasM) {
                    ok = SensorManager.getRotationMatrix(r, null, grav, geo)
                }
                if (!ok) return
                // phone held upright (camera pointing at the horizon) → heading of the back camera
                if (abs(r[8]) < 0.6f) SensorManager.remapCoordinateSystem(r, SensorManager.AXIS_X, SensorManager.AXIS_Z, r2)
                else System.arraycopy(r, 0, r2, 0, 9)
                SensorManager.getOrientation(r2, o)
                val az = o[0]
                if (!started) {
                    sinA = sin(az); cosA = cos(az); started = true
                } else {
                    sinA += 0.2f * (sin(az) - sinA)
                    cosA += 0.2f * (cos(az) - cosA)
                }
                val h = ((Math.toDegrees(atan2(sinA, cosA).toDouble()) + 360.0) % 360.0).toFloat()
                state.value = CompassReading(h, accuracy, true, true)
            }
        }

        fun register() {
            if (rot != null) sm.registerListener(listener, rot, SensorManager.SENSOR_DELAY_UI)
            else if (acc != null && mag != null) {
                sm.registerListener(listener, acc, SensorManager.SENSOR_DELAY_UI)
                sm.registerListener(listener, mag, SensorManager.SENSOR_DELAY_UI)
            }
        }

        val obs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_RESUME) register()
            else if (ev == Lifecycle.Event.ON_PAUSE) sm.unregisterListener(listener)
        }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            sm.unregisterListener(listener)
        }
    }
    return state
}

/** Initial great-circle bearing from (lat, lon) to the Kaaba, degrees from true north. */
internal fun compassQibla(lat: Double, lon: Double): Double {
    val p1 = Math.toRadians(lat)
    val p2 = Math.toRadians(21.4225)
    val dl = Math.toRadians(39.8262 - lon)
    val y = sin(dl) * cos(p2)
    val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
    return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
}

internal fun compassDeclination(lat: Double, lon: Double): Float =
    GeomagneticField(lat.toFloat(), lon.toFloat(), 10f, System.currentTimeMillis()).declination

private val DIR_EN = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
private val DIR_BN = arrayOf("উত্তর", "উত্তর-পূর্ব", "পূর্ব", "দক্ষিণ-পূর্ব", "দক্ষিণ", "দক্ষিণ-পশ্চিম", "পশ্চিম", "উত্তর-পশ্চিম")

private fun dirName(deg: Float, lang: String): String {
    val i = (((deg % 360f) + 360f) % 360f / 45f + 0.5f).toInt() % 8
    return if (lang == "bn") DIR_BN[i] else DIR_EN[i]
}

/** Rotating dial; [heading] is the direction the phone points. [marker] draws a gold marker (e.g. Qibla) at that bearing. */
@Composable
internal fun CompassDial(heading: Float, marker: Float?, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val lang = LocalLang.current
    val ink = MaterialTheme.colorScheme.onSurface
    val dim = ink.copy(alpha = 0.55f)
    val labels = if (lang == "bn") listOf("উ", "পূ", "দ", "প") else listOf("N", "E", "S", "W")
    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2f * 0.86f
        drawCircle(NovaColors.teal.copy(alpha = 0.12f), radius = r)
        drawCircle(dim, radius = r, style = Stroke(3.dp.toPx()))
        for (deg in 0 until 360 step 10) {
            val a = Math.toRadians((deg - heading).toDouble())
            val long = deg % 30 == 0
            val r2 = r - (if (long) 16.dp.toPx() else 8.dp.toPx())
            drawLine(
                if (deg == 0) NovaColors.red else dim,
                Offset(c.x + r * sin(a).toFloat(), c.y - r * cos(a).toFloat()),
                Offset(c.x + r2 * sin(a).toFloat(), c.y - r2 * cos(a).toFloat()),
                strokeWidth = if (long) 3.dp.toPx() else 1.5.dp.toPx()
            )
        }
        for (i in 0..3) {
            val a = Math.toRadians((i * 90 - heading).toDouble())
            val rr = r - 38.dp.toPx()
            val style = TextStyle(color = if (i == 0) NovaColors.red else ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            val m = measurer.measure(labels[i], style)
            drawText(
                m,
                topLeft = Offset(c.x + rr * sin(a).toFloat() - m.size.width / 2f, c.y - rr * cos(a).toFloat() - m.size.height / 2f)
            )
        }
        if (marker != null) {
            val a = Math.toRadians((marker - heading).toDouble())
            val rr = r + 2.dp.toPx()
            drawCircle(NovaColors.gold, radius = 9.dp.toPx(), center = Offset(c.x + rr * sin(a).toFloat(), c.y - rr * cos(a).toFloat()))
        }
        // fixed pointer: top of phone
        val p = Path().apply {
            moveTo(c.x, c.y - r - 14.dp.toPx())
            lineTo(c.x - 9.dp.toPx(), c.y - r + 4.dp.toPx())
            lineTo(c.x + 9.dp.toPx(), c.y - r + 4.dp.toPx())
            close()
        }
        drawPath(p, NovaColors.violet)
        drawCircle(dim, radius = 4.dp.toPx(), center = c)
    }
}

@Composable
fun CompassScreen(nav: NavController) {
    val s = LocalSettings.current
    val lang = s.lang
    val reading by rememberCompassReading()
    var trueNorth by remember { mutableStateOf(false) }
    val decl = remember(s.lat, s.lon) { compassDeclination(s.lat, s.lon) }
    val shown = if (trueNorth) ((reading.heading + decl) % 360f + 360f) % 360f else reading.heading
    val qibla = remember(s.lat, s.lon) { compassQibla(s.lat, s.lon).toFloat() }

    ScrollScreen(title = pick(lang, "Compass", "কম্পাস"), onBack = { nav.popBackStack() }) {
        if (!reading.hasSensor) {
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) {
                Text(pick(lang, "This phone has no compass (magnetic) sensor, so the compass cannot work here.", "এই ফোনে কম্পাস (ম্যাগনেটিক) সেন্সর নেই, তাই কম্পাস কাজ করবে না।"))
            }
        } else {
            Segmented(
                listOf(pick(lang, "Magnetic north", "চুম্বকীয় উত্তর"), pick(lang, "True north", "প্রকৃত উত্তর")),
                if (trueNorth) 1 else 0, { i -> trueNorth = i == 1 }
            )
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.teal) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CompassDial(shown, qibla, Modifier.size(300.dp))
                }
                Text(
                    Fmt.num(lang, "${shown.roundToInt() % 360}°") + "  " + dirName(shown, lang),
                    Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                MutedText(
                    if (trueNorth) pick(lang, "True north = magnetic + declination (${Fmt.dec(decl.toDouble(), lang, 1)}°) for ${s.placeName}", "প্রকৃত উত্তর = চুম্বকীয় + ডেক্লিনেশন (${Fmt.dec(decl.toDouble(), lang, 1)}°) — ${s.placeName}")
                    else pick(lang, "Showing magnetic north (what the sensor measures).", "চুম্বকীয় উত্তর দেখানো হচ্ছে (সেন্সর যা মাপে)।")
                )
            }
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.gold) {
                Text("কিবলা: " + Fmt.num(lang, "${compassQibla(s.lat, s.lon).roundToInt()}°") + pick(lang, " from true north", " প্রকৃত উত্তর থেকে"), fontWeight = FontWeight.Bold)
                MutedText(pick(lang, "The gold dot on the dial marks the Qibla direction for ${s.placeName}.", "ডায়ালের সোনালি বিন্দু ${s.placeName} থেকে কিবলার দিক নির্দেশ করে।"))
                if (!trueNorth) MutedText(pick(lang, "For exact Qibla, switch to True north.", "সঠিক কিবলার জন্য প্রকৃত উত্তর বেছে নিন।"))
            }
            val low = reading.accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW
            GlassCard(Modifier.fillMaxWidth(), accent = if (low) NovaColors.orange else NovaColors.green) {
                Text(
                    if (!reading.ready) pick(lang, "Waiting for sensor…", "সেন্সরের অপেক্ষায়…")
                    else if (low) pick(lang, "Low accuracy — move the phone in a figure-8 to calibrate.", "নির্ভুলতা কম — ফোনটি ৮ আকারে ঘুরিয়ে ক্যালিব্রেট করুন।")
                    else pick(lang, "Sensor accuracy is good.", "সেন্সরের নির্ভুলতা ভালো।")
                )
                MutedText(pick(lang, "Hold the phone flat and away from magnets, metal and speakers.", "ফোন সমতলভাবে ধরুন; চুম্বক, ধাতু ও স্পিকার থেকে দূরে রাখুন।"))
            }
        }
    }
}
