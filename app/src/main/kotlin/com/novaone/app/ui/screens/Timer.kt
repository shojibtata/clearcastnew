package com.novaone.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.navigation.NavController
import com.novaone.app.app
import com.novaone.app.core.pick
import com.novaone.app.notify.Scheduler
import com.novaone.app.ui.*
import kotlinx.coroutines.delay
import java.util.Locale

private val T_END = stringPreferencesKey("timer_end")
private val T_TOTAL = stringPreferencesKey("timer_total")
private val T_LEFT = stringPreferencesKey("timer_left")

private fun tmFormat(ms: Long, lang: String): String {
    val s = ((ms + 999) / 1000).coerceAtLeast(0)
    return com.novaone.app.core.Fmt.num(lang, String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60))
}

@Composable
private fun TmStepper(label: String, value: Int, max: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        MutedText(label)
        NovaButton("+", { onChange(if (value >= max) 0 else value + 1) }, Modifier.fillMaxWidth(), tonal = true)
        BigText(nn(String.format(Locale.US, "%02d", value)), size = 32)
        NovaButton("−", { onChange(if (value <= 0) max else value - 1) }, Modifier.fillMaxWidth(), tonal = true)
    }
}

@Composable
fun TimerScreen(nav: NavController) {
    val ctx = LocalContext.current
    val lang = LocalSettings.current.lang
    val app = ctx.app
    var loaded by remember { mutableStateOf(false) }
    var end by remember { mutableLongStateOf(0L) }
    var total by remember { mutableLongStateOf(0L) }
    var left by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var h by remember { mutableIntStateOf(0) }
    var m by remember { mutableIntStateOf(5) }
    var sec by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        end = app.prefs.stringOrNull(T_END)?.toLongOrNull() ?: 0L
        total = app.prefs.stringOrNull(T_TOTAL)?.toLongOrNull() ?: 0L
        left = app.prefs.stringOrNull(T_LEFT)?.toLongOrNull() ?: 0L
        loaded = true
    }
    LaunchedEffect(end) {
        while (true) {
            now = System.currentTimeMillis()
            delay(200)
        }
    }

    fun persist() {
        val e = end; val t = total; val l = left
        app.save { put(T_END, e.toString()); put(T_TOTAL, t.toString()); put(T_LEFT, l.toString()) }
    }

    val running = end > now
    val finished = end != 0L && end <= now
    val paused = end == 0L && left > 0L
    val remaining = if (running) end - now else if (paused) left else 0L

    ScrollScreen(title = pick(lang, "Timer", "টাইমার"), onBack = { nav.popBackStack() }) {
        if (Build.VERSION.SDK_INT >= 33 && !utilHas(ctx, Manifest.permission.POST_NOTIFICATIONS)) {
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) {
                MutedText(pick(lang, "Notifications are off, so the timer cannot alert you when it ends. Turn them on in App info.", "নোটিফিকেশন বন্ধ, তাই টাইমার শেষে সতর্ক করতে পারবে না। App info থেকে চালু করুন।"))
                NovaButton(pick(lang, "Open App info", "App info খুলুন"), { utilOpenAppSettings(ctx) }, Modifier.fillMaxWidth(), tonal = true)
            }
        }
        if (!loaded) return@ScrollScreen
        if (running || paused || finished) {
            GlassCard(Modifier.fillMaxWidth(), accent = if (finished) NovaColors.red else NovaColors.teal) {
                val frac = if (finished) 0f else if (total > 0) (remaining.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                val tint = if (finished) NovaColors.red else NovaColors.teal
                Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(220.dp)) {
                        val stroke = Stroke(width = 18.dp.toPx(), cap = StrokeCap.Round)
                        val pad = 9.dp.toPx()
                        val sz = Size(size.width - pad * 2, size.height - pad * 2)
                        drawArc(track, 0f, 360f, false, Offset(pad, pad), sz, style = stroke)
                        drawArc(tint, -90f, 360f * frac, false, Offset(pad, pad), sz, style = stroke)
                    }
                    if (finished) BigText(pick(lang, "Time's up", "সময় শেষ"), NovaColors.red, 32) else BigText(tmFormat(remaining, lang), tint, 38)
                }
                if (paused) MutedText(pick(lang, "Paused", "বিরতিতে আছে"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (running) NovaButton(pick(lang, "Pause", "বিরতি"), {
                        left = end - System.currentTimeMillis(); end = 0L
                        Scheduler.cancelTimer(ctx); persist()
                    }, Modifier.weight(1f).height(52.dp), color = NovaColors.orange)
                    if (paused) NovaButton(pick(lang, "Resume", "চালু"), {
                        end = System.currentTimeMillis() + left; left = 0L
                        Scheduler.setTimer(ctx, end); persist()
                    }, Modifier.weight(1f).height(52.dp), color = NovaColors.green)
                    NovaButton(if (finished) pick(lang, "Dismiss", "বন্ধ করুন") else pick(lang, "Cancel", "বাতিল"), {
                        end = 0L; left = 0L; total = 0L
                        Scheduler.cancelTimer(ctx); persist()
                    }, Modifier.weight(1f).height(52.dp), tonal = true)
                }
            }
        } else {
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.teal) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TmStepper(pick(lang, "Hours", "ঘণ্টা"), h, 23, { h = it }, Modifier.weight(1f))
                    TmStepper(pick(lang, "Minutes", "মিনিট"), m, 59, { m = it }, Modifier.weight(1f))
                    TmStepper(pick(lang, "Seconds", "সেকেন্ড"), sec, 59, { sec = it }, Modifier.weight(1f))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (p in listOf(1, 5, 10, 15, 30, 60)) {
                        Pill(if (p == 60) pick(lang, "1 hr", "১ ঘণ্টা") else nn(p) + pick(lang, " min", " মিনিট"), false, { h = p / 60; m = p % 60; sec = 0 })
                    }
                }
                val ms = (h * 3600L + m * 60L + sec) * 1000L
                NovaButton(pick(lang, "Start", "শুরু"), {
                    val t = System.currentTimeMillis()
                    end = t + ms; total = ms; left = 0L
                    Scheduler.setTimer(ctx, end); persist()
                }, Modifier.fillMaxWidth().height(54.dp), enabled = ms > 0, color = NovaColors.green)
            }
            MutedText(pick(lang, "The timer keeps running if you leave this screen or close the app, and alerts you with a notification.", "এই স্ক্রিন বা অ্যাপ বন্ধ করলেও টাইমার চলতে থাকে এবং নোটিফিকেশনে সতর্ক করে।"))
        }
    }
}
