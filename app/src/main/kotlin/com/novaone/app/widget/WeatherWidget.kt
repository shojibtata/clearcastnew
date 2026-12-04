package com.novaone.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.widget.RemoteViews
import com.novaone.app.MainActivity
import com.novaone.app.NovaApp
import com.novaone.app.R
import com.novaone.app.core.Bn
import com.novaone.app.core.DHAKA
import com.novaone.app.core.Fmt
import com.novaone.app.core.Sky
import com.novaone.app.core.SkyPalette
import com.novaone.app.core.Wx
import com.novaone.app.core.WxMap
import com.novaone.app.core.pick
import com.novaone.app.data.Settings
import com.novaone.app.notify.Workers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Random
import kotlin.math.roundToInt

class WeatherWidgetSmall : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refresh(context)
    }

    override fun onEnabled(context: Context) {
        Workers.ensure(context)
        Workers.weatherNow(context)
    }
}

class WeatherWidgetWide : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refresh(context)
    }

    override fun onEnabled(context: Context) {
        Workers.ensure(context)
        Workers.weatherNow(context)
    }
}

private fun AppWidgetProvider.refresh(context: Context) {
    val app = context.applicationContext
    CoroutineScope(Dispatchers.Default).launch { WidgetRenderer.updateAll(app) }
}

/**
 * Home-screen weather widget. Launchers cannot play continuous animation inside a widget, so the widget shows a
 * translucent, weather-matched artwork frame (sun, clouds, rain, fog, lightning) refreshed from real data.
 */
object WidgetRenderer {
    suspend fun updateAll(ctx: Context) {
        withContext(Dispatchers.Default) {
            val app = ctx.applicationContext as NovaApp
            val s = app.prefs.snapshot()
            val wx = app.weather.cached()
            val mgr = AppWidgetManager.getInstance(ctx)
            val targets = listOf(WeatherWidgetSmall::class.java to false, WeatherWidgetWide::class.java to true)
            for ((cls, wide) in targets) {
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, cls))
                for (id in ids) {
                    try {
                        mgr.updateAppWidget(id, build(ctx, s, wx, wide))
                    } catch (e: Exception) {
                    }
                }
            }
        }
    }

    fun build(ctx: Context, s: Settings, wx: Wx?, wide: Boolean): RemoteViews {
        val rv = RemoteViews(ctx.packageName, if (wide) R.layout.widget_wide else R.layout.widget_small)
        val lang = s.lang
        val today = LocalDate.now(DHAKA)
        rv.setTextViewText(R.id.w_date, Fmt.date(today, lang))
        rv.setTextViewText(R.id.w_wday, Bn.weekday(today)) // Bengali weekday directly below the date — always
        var sky = Sky.CLEAR
        var night = false
        var twilight = 0f
        if (wx == null) {
            rv.setTextViewText(R.id.w_temp, "--°")
            rv.setTextViewText(R.id.w_cond, pick(lang, "Open NOVA ONE to load weather", "আবহাওয়া দেখতে NOVA ONE খুলুন"))
            rv.setTextViewText(R.id.w_place, s.placeName)
            rv.setTextViewText(R.id.w_fc, "")
            if (wide) rv.setTextViewText(R.id.w_extra, "")
        } else {
            sky = WxMap.sky(wx.code, wx.visibilityM)
            night = !wx.isDay
            twilight = WxMap.twilight(wx.localNow, wx.daily.firstOrNull())
            rv.setTextViewText(R.id.w_temp, Fmt.num(lang, "${wx.temp.roundToInt()}°"))
            rv.setTextViewText(R.id.w_cond, WxMap.label(wx.code, lang, sky == Sky.HAZE))
            rv.setTextViewText(R.id.w_place, wx.place)
            val d0 = wx.daily.firstOrNull()
            if (!wide) {
                rv.setTextViewText(R.id.w_fc, if (d0 != null) Fmt.num(lang, "↑${d0.max.roundToInt()}°  ↓${d0.min.roundToInt()}°") else "")
            } else {
                val next = wx.hourly.drop(1).filterIndexed { i, _ -> i % 2 == 1 }.take(3)
                val line = next.joinToString("   ") { Fmt.time(it.time.toLocalTime(), lang) + " " + Fmt.num(lang, "${it.temp.roundToInt()}°") }
                rv.setTextViewText(R.id.w_fc, line)
                val tomorrow = wx.daily.getOrNull(1)
                val tm = if (tomorrow != null) pick(lang, "Tomorrow ", "আগামীকাল ") + Fmt.num(lang, "${tomorrow.max.roundToInt()}°/${tomorrow.min.roundToInt()}°") + " · " else ""
                rv.setTextViewText(R.id.w_extra, tm + pick(lang, "Humidity ", "আর্দ্রতা ") + Fmt.num(lang, "${wx.humidity}%") +
                    pick(lang, " · Wind ", " · বাতাস ") + Fmt.num(lang, "${wx.windKmh.roundToInt()}") + pick(lang, " km/h", " কিমি/ঘ"))
            }
        }
        val bmp = WidgetArt.render(sky, night, twilight, if (wide) 560 else 300, 300, wx?.code ?: 0)
        rv.setImageViewBitmap(R.id.w_bg, bmp)
        rv.setInt(R.id.w_bg, "setImageAlpha", (s.widgetAlpha.coerceIn(10, 100) * 255 / 100))
        val open = Intent(ctx, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP; putExtra("route", "weather") }
        rv.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(ctx, 77, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        return rv
    }
}

/** Static weather-matched artwork for the widget background. */
object WidgetArt {
    fun render(sky: Sky, night: Boolean, twilight: Float, w: Int, h: Int, code: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val clip = Path().apply { addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 44f, 44f, Path.Direction.CW) }
        c.clipPath(clip)
        val cols = SkyPalette.colors(sky, night, twilight)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), cols[0], cols[1], Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        val rnd = Random(11)
        val stormy = sky == Sky.STORM
        val rainy = sky == Sky.DRIZZLE || sky == Sky.RAIN || sky == Sky.HEAVY_RAIN || stormy

        // stars + moon at night when the sky is open
        if (night && (sky == Sky.CLEAR || sky == Sky.PARTLY || sky == Sky.HAZE)) {
            p.color = Color.WHITE
            for (i in 0 until 28) {
                p.alpha = 90 + rnd.nextInt(140)
                c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h * 0.7f, 1.2f + rnd.nextFloat() * 1.8f, p)
            }
            p.alpha = 255
            p.color = Color.parseColor("#FFF6D6")
            c.drawCircle(w * 0.8f, h * 0.24f, 26f, p)
            p.color = cols[0]
            c.drawCircle(w * 0.8f + 12f, h * 0.24f - 6f, 24f, p)
        }
        // sun glow by day
        if (!night && (sky == Sky.CLEAR || sky == Sky.PARTLY || sky == Sky.HAZE)) {
            val cx = w * 0.82f
            val cy = h * 0.22f
            p.shader = RadialGradient(cx, cy, 140f, intArrayOf(Color.parseColor("#FFFFF2B0"), Color.parseColor("#55FFD66B"), Color.TRANSPARENT), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, 140f, p)
            p.shader = null
            p.color = Color.parseColor("#FFFFF7CC")
            c.drawCircle(cx, cy, 30f, p)
        }
        // clouds
        val cloudy = sky == Sky.PARTLY || sky == Sky.CLOUDY || rainy || sky == Sky.SNOW
        if (cloudy) {
            val n = if (sky == Sky.PARTLY) 2 else 4
            val tone = when {
                stormy -> Color.parseColor("#FF39424F")
                rainy -> Color.parseColor("#FF566272")
                night -> Color.parseColor("#FF4A5568")
                else -> Color.WHITE
            }
            for (i in 0 until n) {
                p.color = tone
                p.alpha = if (night || rainy) 210 else 235
                val cx = w * (0.15f + 0.7f * i / n) + rnd.nextInt(30)
                val cy = h * (0.18f + 0.1f * (i % 2))
                val r = 34f + rnd.nextInt(14)
                c.drawCircle(cx, cy, r, p); c.drawCircle(cx + r, cy + 8f, r * 0.8f, p)
                c.drawCircle(cx - r, cy + 10f, r * 0.7f, p); c.drawCircle(cx + r * 1.8f, cy + 14f, r * 0.55f, p)
                c.drawRoundRect(RectF(cx - r * 1.6f, cy + 6f, cx + r * 2.3f, cy + r * 0.95f), 20f, 20f, p)
            }
            p.alpha = 255
        }
        // rain
        if (rainy) {
            val n = when (sky) { Sky.DRIZZLE -> 22; Sky.RAIN -> 40; else -> 70 }
            p.color = Color.parseColor("#CCDDEEFF")
            p.strokeWidth = 2.2f
            for (i in 0 until n) {
                val x = rnd.nextFloat() * w
                val y = h * 0.3f + rnd.nextFloat() * h * 0.7f
                c.drawLine(x, y, x - 6f, y + 22f, p)
            }
        }
        // lightning only for thunderstorm codes
        if (stormy) {
            p.color = Color.parseColor("#FFFFF1A8")
            p.style = Paint.Style.FILL
            val bx = w * 0.62f
            val path = Path().apply {
                moveTo(bx, h * 0.30f); lineTo(bx - 22f, h * 0.56f); lineTo(bx - 4f, h * 0.56f)
                lineTo(bx - 20f, h * 0.84f); lineTo(bx + 26f, h * 0.48f); lineTo(bx + 6f, h * 0.48f); close()
            }
            c.drawPath(path, p)
        }
        // fog bands
        if (sky == Sky.FOG || sky == Sky.HAZE) {
            for (i in 0 until 3) {
                p.color = if (sky == Sky.FOG) Color.argb(70, 255, 255, 255) else Color.argb(50, 255, 214, 140)
                c.drawRoundRect(RectF(-20f, h * (0.35f + 0.2f * i), w + 20f, h * (0.35f + 0.2f * i) + 46f), 40f, 40f, p)
            }
        }
        // soft top highlight (glass reflection)
        p.shader = LinearGradient(0f, 0f, 0f, h * 0.45f, Color.argb(50, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h * 0.45f, p)
        return bmp
    }
}
