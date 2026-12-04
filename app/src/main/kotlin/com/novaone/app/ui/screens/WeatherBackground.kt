package com.novaone.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.novaone.app.BackdropInfo
import com.novaone.app.core.Sky
import com.novaone.app.core.SkyPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random

private const val WB_STARS = 90
private const val WB_RAIN = 300
private const val WB_SNOW = 100
private const val WB_CLOUDS = 10
private const val WB_RIPPLES = 16

/** Pre-generated (seeded) particle data: positions are derived from time, so frames allocate nothing. */
private class WeatherSceneData {
    private val r = Random(20260)
    val starX = FloatArray(WB_STARS) { r.nextFloat() }
    val starY = FloatArray(WB_STARS) { r.nextFloat() * 0.62f }
    val starPh = FloatArray(WB_STARS) { r.nextFloat() * 6.2832f }
    val starSp = FloatArray(WB_STARS) { 0.6f + r.nextFloat() * 1.8f }
    val starSz = FloatArray(WB_STARS) { 0.7f + r.nextFloat() * 1.5f }

    val rainX = FloatArray(WB_RAIN) { r.nextFloat() }
    val rainY = FloatArray(WB_RAIN) { r.nextFloat() }
    val rainD = FloatArray(WB_RAIN) { 0.4f + r.nextFloat() * 0.6f }

    val snowX = FloatArray(WB_SNOW) { r.nextFloat() }
    val snowY = FloatArray(WB_SNOW) { r.nextFloat() }
    val snowSp = FloatArray(WB_SNOW) { 0.5f + r.nextFloat() * 0.9f }
    val snowSz = FloatArray(WB_SNOW) { 1.5f + r.nextFloat() * 2.8f }
    val snowPh = FloatArray(WB_SNOW) { r.nextFloat() * 6.2832f }

    // clouds are ordered far -> near (index grows with depth)
    val cloudX = FloatArray(WB_CLOUDS) { r.nextFloat() * 1.5f }
    val cloudY = FloatArray(WB_CLOUDS) { 0.03f + r.nextFloat() * 0.34f }
    val cloudScale = FloatArray(WB_CLOUDS) { 0.55f + 0.9f * (it / (WB_CLOUDS - 1f)) }
    val cloudSpeed = FloatArray(WB_CLOUDS) { 0.004f + 0.012f * (it / (WB_CLOUDS - 1f)) }

    val ripX = FloatArray(WB_RIPPLES) { r.nextFloat() }
    val ripY = FloatArray(WB_RIPPLES) { 0.90f + r.nextFloat() * 0.09f }
    val ripPh = FloatArray(WB_RIPPLES) { r.nextFloat() }
}

private fun wbFrac(v: Float): Float = v - floor(v)

private fun wbHash(n: Int): Float {
    var x = n * 374761393 + 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return (x and 0xFFFFFF) / 16777216f
}

/** Sharp attack, quick decay: 1 at x = 0, 0 at x = dur (and outside). */
private fun wbEnv(x: Float, dur: Float): Float {
    if (x < 0f || x > dur) return 0f
    val k = 1f - x / dur
    return k * k
}

private fun wbCloudCount(sky: Sky): Int = when (sky) {
    Sky.CLEAR -> 2
    Sky.PARTLY -> 5
    Sky.CLOUDY -> 9
    Sky.DRIZZLE -> 8
    Sky.RAIN -> 9
    Sky.HEAVY_RAIN -> 10
    Sky.STORM -> 10
    Sky.FOG -> 3
    Sky.HAZE -> 2
    Sky.SNOW -> 7
}

private fun wbCloudAlpha(sky: Sky): Float = when (sky) {
    Sky.CLEAR -> 0.30f
    Sky.HAZE -> 0.30f
    Sky.FOG -> 0.45f
    Sky.PARTLY -> 0.55f
    else -> 0.62f
}

private fun wbCloudTone(sky: Sky, night: Boolean, twilight: Float): Color {
    val base = when (sky) {
        Sky.CLEAR, Sky.PARTLY -> Color(0xFFFFFFFF)
        Sky.CLOUDY -> Color(0xFFE3E9F0)
        Sky.DRIZZLE -> Color(0xFFC3CCD6)
        Sky.RAIN -> Color(0xFFA3AFBC)
        Sky.HEAVY_RAIN -> Color(0xFF7D8896)
        Sky.STORM -> Color(0xFF4C5563)
        Sky.FOG -> Color(0xFFE9EDF1)
        Sky.HAZE -> Color(0xFFF0E2C4)
        Sky.SNOW -> Color(0xFFE6ECF3)
    }
    val dayOrNight = if (night) lerp(base, Color(0xFF1B2335), 0.72f) else base
    return if (sky == Sky.STORM || twilight <= 0f) dayOrNight else lerp(dayOrNight, Color(0xFFFFC9A0), 0.35f * twilight)
}

private fun wbRainCount(sky: Sky, intensity: Float, k: Float): Int {
    val max = when (sky) {
        Sky.DRIZZLE -> 90
        Sky.RAIN -> 170
        Sky.HEAVY_RAIN -> 280
        Sky.STORM -> 300
        else -> 0
    }
    val n = (max * (0.5f + 0.5f * intensity.coerceIn(0f, 1f)) * k).toInt()
    return min(n, WB_RAIN)
}

/**
 * Full-screen animated weather scene. The scene is chosen only from the reported sky class (never invented):
 * rain only for drizzle/rain/storm codes, lightning only for thunderstorm codes.
 * anim: "full" ≈ every frame, "reduced" ≈ 20 fps with ~40 % particles, "off" = one static frame, no loop.
 */
@Composable
fun WeatherBackground(info: BackdropInfo, anim: String, modifier: Modifier = Modifier) {
    val scene = remember { WeatherSceneData() }
    var time by remember { mutableFloatStateOf(0f) }
    val owner = LocalLifecycleOwner.current

    LaunchedEffect(anim, owner) {
        if (anim == "off") {
            time = 0f
            return@LaunchedEffect
        }
        // runs only while the app is visible (STARTED); suspended in the background
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = 0L
            while (true) {
                val now = withFrameNanos { it }
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.1f)
                    var nt = time + dt
                    if (nt > 7200f) nt -= 7200f
                    time = nt
                }
                last = now
                if (anim == "reduced") delay(33)
            }
        }
    }

    val reduced = anim == "reduced"
    val animated = anim != "off"

    Box(
        modifier.fillMaxSize().drawWithCache {
            val w = size.width
            val h = size.height
            val cols = SkyPalette.colors(info.sky, info.night, info.twilight)
            val skyBrush = Brush.verticalGradient(listOf(Color(cols[0]), Color(cols[1])))
            val tw = info.twilight.coerceIn(0f, 1f)
            val horizonBrush: Brush? = if (tw > 0.02f) {
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFF9A52).copy(alpha = 0.60f * tw),
                        Color(0xFFFF5C93).copy(alpha = 0.22f * tw),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.80f),
                    radius = w * 1.25f
                )
            } else null
            val sunC = Offset(w * 0.78f, h * (0.15f + 0.22f * tw))
            val sunR = 26.dp.toPx()
            val sunGlow = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFF1B0).copy(alpha = 0.75f),
                    Color(0xFFFFD27A).copy(alpha = 0.25f),
                    Color.Transparent
                ),
                center = sunC,
                radius = w * 0.65f
            )
            val moonC = Offset(w * 0.78f, h * 0.14f)
            val moonR = 22.dp.toPx()
            val moonGlow = Brush.radialGradient(
                colors = listOf(Color(0xFFDDE6FF).copy(alpha = 0.35f), Color.Transparent),
                center = moonC,
                radius = moonR * 5f
            )
            val sky = info.sky
            val night = info.night
            val openSky = sky == Sky.CLEAR || sky == Sky.PARTLY || sky == Sky.HAZE
            val k = if (reduced) 0.4f else 1f

            onDrawBehind {
                val t = time
                val d = density

                // 1. sky + dawn/dusk horizon glow
                drawRect(skyBrush)
                if (horizonBrush != null) drawRect(horizonBrush)

                // 2. stars (night, open sky only)
                if (night && openSky) {
                    val n = (WB_STARS * k).toInt()
                    val fade = 1f - 0.7f * tw
                    for (i in 0 until n) {
                        val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * scene.starSp[i] + scene.starPh[i]))
                        drawCircle(
                            Color.White.copy(alpha = twinkle * fade),
                            radius = scene.starSz[i] * d,
                            center = Offset(scene.starX[i] * w, scene.starY[i] * h)
                        )
                    }
                }

                // 3. sun / moon
                if (!night && openSky) {
                    val hazy = sky == Sky.HAZE
                    drawCircle(sunGlow, radius = w * 0.65f, center = sunC, alpha = if (hazy) 0.55f else 1f)
                    if (!hazy) {
                        val rayAlpha = if (sky == Sky.PARTLY) 0.15f else 0.22f
                        val rays = 14
                        for (i in 0 until rays) {
                            val a = t * 0.06f + i * (2f * PI.toFloat() / rays)
                            val r1 = sunR * 1.5f
                            val r2 = sunR * (2.4f + 0.5f * sin(t * 0.9f + i))
                            drawLine(
                                Color(0xFFFFF1B0).copy(alpha = rayAlpha),
                                Offset(sunC.x + cos(a) * r1, sunC.y + sin(a) * r1),
                                Offset(sunC.x + cos(a) * r2, sunC.y + sin(a) * r2),
                                strokeWidth = 3.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    drawCircle(Color(0xFFFFF6C8).copy(alpha = if (hazy) 0.60f else 1f), radius = sunR, center = sunC)
                } else if (night && openSky) {
                    drawCircle(moonGlow, radius = moonR * 5f, center = moonC)
                    drawCircle(Color(0xFFF4F0DA), radius = moonR, center = moonC)
                    drawCircle(Color(0x22808090), radius = moonR * 0.22f, center = Offset(moonC.x - moonR * 0.35f, moonC.y - moonR * 0.20f))
                    drawCircle(Color(0x1E808090), radius = moonR * 0.16f, center = Offset(moonC.x + moonR * 0.30f, moonC.y + moonR * 0.30f))
                    drawCircle(Color(0x1A808090), radius = moonR * 0.12f, center = Offset(moonC.x + moonR * 0.10f, moonC.y - moonR * 0.45f))
                }

                // 4. haze veil (warm, diffused light)
                if (sky == Sky.HAZE) {
                    drawRect(Color(0xFFE8C98A).copy(alpha = if (night) 0.08f else 0.16f))
                }

                // 5. drifting clouds, far -> near, speed scaled by wind
                val nc = wbCloudCount(sky)
                val tone = wbCloudTone(sky, night, tw)
                val shapeAlpha = wbCloudAlpha(sky)
                val wf = 1f + (info.windKmh.toFloat() / 30f).coerceIn(0f, 2.5f)
                for (j in 0 until nc) {
                    val idx = if (nc == 1) 0 else (j * (WB_CLOUDS - 1)) / (nc - 1)
                    val px = (scene.cloudX[idx] + t * scene.cloudSpeed[idx] * wf) % 1.5f
                    val cx = (px - 0.25f) * w
                    val cy = h * scene.cloudY[idx]
                    val cr = w * 0.09f * scene.cloudScale[idx]
                    wbCloud(cx, cy, cr, tone.copy(alpha = shapeAlpha))
                }

                // 6. fog layers
                if (sky == Sky.FOG) {
                    val fogC = if (night) Color(0xFF8A94A6) else Color(0xFFF2F5F8)
                    drawRect(fogC.copy(alpha = 0.14f))
                    for (i in 0 until 5) {
                        val ox = sin(t * (0.06f + 0.02f * i) + i * 1.7f) * w * 0.12f - w * 0.3f
                        drawOval(
                            fogC.copy(alpha = 0.16f),
                            topLeft = Offset(ox, h * (0.22f + 0.14f * i)),
                            size = Size(w * 1.6f, h * 0.12f)
                        )
                    }
                }

                // 7. rain (drizzle / rain / heavy rain / thunderstorm only)
                val rn = wbRainCount(sky, info.intensity, k)
                if (rn > 0) {
                    val sl = tan((6f + min(info.windKmh.toFloat(), 60f) / 60f * 20f) * PI.toFloat() / 180f)
                    val fall = 0.75f + 0.9f * info.intensity
                    val rainColor = if (night) Color(0xFFB8C6E0) else Color(0xFFE4EEF9)
                    for (i in 0 until rn) {
                        val dep = scene.rainD[i]
                        val y = wbFrac(scene.rainY[i] + t * fall * (0.55f + 0.7f * dep)) * h
                        var x = (scene.rainX[i] * w - y * sl) % w
                        if (x < 0f) x += w
                        val len = (14f + 26f * dep) * d * (0.6f + 0.6f * info.intensity)
                        drawLine(
                            rainColor.copy(alpha = 0.18f + 0.34f * dep),
                            Offset(x, y),
                            Offset(x - len * sl, y + len),
                            strokeWidth = (if (dep > 0.75f) 1.6f else 1.0f) * d
                        )
                    }
                    if (sky == Sky.HEAVY_RAIN || sky == Sky.STORM) {
                        val rc = (WB_RIPPLES * k).toInt()
                        for (i in 0 until rc) {
                            val p = wbFrac(t * 0.9f + scene.ripPh[i])
                            val rad = p * 18f * d
                            drawOval(
                                rainColor.copy(alpha = (1f - p) * 0.35f),
                                topLeft = Offset(scene.ripX[i] * w - rad, scene.ripY[i] * h - rad * 0.2f),
                                size = Size(rad * 2f, rad * 0.4f),
                                style = Stroke(width = 1.5f * d)
                            )
                        }
                    }
                }

                // 8. snow
                if (sky == Sky.SNOW) {
                    val sn = (WB_SNOW * k).toInt()
                    for (i in 0 until sn) {
                        val y = wbFrac(scene.snowY[i] + t * scene.snowSp[i] * 0.12f) * h
                        val x = scene.snowX[i] * w + sin(t * 0.8f + scene.snowPh[i]) * 20f * d
                        drawCircle(Color.White.copy(alpha = 0.85f), radius = scene.snowSz[i] * d, center = Offset(x, y))
                    }
                }

                // 9. lightning — thunderstorm codes only
                if (sky == Sky.STORM && animated) {
                    val period = 6.5f
                    val kk = floor(t / period).toInt()
                    val u = t - kk * period
                    val s0 = 1.2f + wbHash(kk) * 3.6f
                    val a = wbEnv(u - s0, 0.30f)
                    val b = 0.65f * wbEnv(u - s0 - 0.28f, 0.22f)
                    val f = max(a, b) * (if (reduced) 0.7f else 1f)
                    if (f > 0.01f) {
                        drawRect(Color.White.copy(alpha = f * 0.50f))
                        if (a > 0.02f) {
                            var px = w * (0.18f + 0.64f * wbHash(kk * 7 + 3))
                            var py = 0f
                            val endY = h * (0.42f + 0.22f * wbHash(kk * 11 + 5))
                            val segs = 8
                            for (j in 1..segs) {
                                val nx = px + (wbHash(kk * 13 + j) - 0.5f) * w * 0.16f
                                val ny = endY * j / segs
                                drawLine(Color(0xFFDDE6FF).copy(alpha = f * 0.45f), Offset(px, py), Offset(nx, ny), strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
                                drawLine(Color.White.copy(alpha = f), Offset(px, py), Offset(nx, ny), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                                px = nx
                                py = ny
                            }
                        }
                    }
                }

                // 10. readability scrim for the glass cards above
                drawRect(Color.Black.copy(alpha = if (night) 0.10f else 0.18f))
            }
        }
    )
}

/** One soft cloud: a flat base plus three overlapping puffs. */
private fun DrawScope.wbCloud(cx: Float, cy: Float, r: Float, color: Color) {
    drawOval(color, topLeft = Offset(cx - r * 1.6f, cy - r * 0.35f), size = Size(r * 3.2f, r * 0.8f))
    drawCircle(color, radius = r * 0.7f, center = Offset(cx - r * 0.7f, cy - r * 0.15f))
    drawCircle(color, radius = r * 0.95f, center = Offset(cx, cy - r * 0.40f))
    drawCircle(color, radius = r * 0.65f, center = Offset(cx + r * 0.8f, cy - r * 0.10f))
}
