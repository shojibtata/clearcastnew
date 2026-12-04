package com.novaone.app.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.novaone.app.core.pick
import com.novaone.app.ui.*
import kotlinx.coroutines.delay
import java.util.Locale

/** Kept in memory so the stopwatch keeps counting while you visit other screens (reset only if the app process is closed). */
private object SwState {
    var running by mutableStateOf(false)
    var base by mutableLongStateOf(0L)
    var startedAt by mutableLongStateOf(0L)
    val laps = mutableStateListOf<Long>()

    fun elapsed(now: Long): Long = base + if (running) now - startedAt else 0L
}

private fun swFormat(ms: Long, lang: String): String {
    val cs = (ms / 10) % 100
    val sec = (ms / 1000) % 60
    val min = (ms / 60000) % 60
    val h = ms / 3600000
    val t = if (h > 0) String.format(Locale.US, "%d:%02d:%02d.%02d", h, min, sec, cs) else String.format(Locale.US, "%02d:%02d.%02d", min, sec, cs)
    return com.novaone.app.core.Fmt.num(lang, t)
}

@Composable
fun StopwatchScreen(nav: NavController) {
    val lang = LocalSettings.current.lang
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(SwState.running) {
        while (SwState.running) {
            now = SystemClock.elapsedRealtime()
            delay(30)
        }
        now = SystemClock.elapsedRealtime()
    }
    val view = LocalView.current
    DisposableEffect(SwState.running) {
        view.keepScreenOn = SwState.running
        onDispose { view.keepScreenOn = false }
    }
    val total = SwState.elapsed(now)

    ScrollScreen(title = pick(lang, "Stopwatch", "স্টপওয়াচ"), onBack = { nav.popBackStack() }) {
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) {
            BigText(swFormat(total, lang), NovaColors.orange, 46)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!SwState.running) NovaButton(
                    if (total > 0) pick(lang, "Resume", "চালু রাখুন") else pick(lang, "Start", "শুরু"),
                    { SwState.startedAt = SystemClock.elapsedRealtime(); SwState.running = true },
                    Modifier.weight(1f).height(54.dp), color = NovaColors.green
                ) else NovaButton(
                    pick(lang, "Pause", "বিরতি"),
                    { SwState.base = SwState.elapsed(SystemClock.elapsedRealtime()); SwState.running = false },
                    Modifier.weight(1f).height(54.dp), color = NovaColors.red
                )
                NovaButton(pick(lang, "Lap", "ল্যাপ"), { SwState.laps.add(SwState.elapsed(SystemClock.elapsedRealtime())) }, Modifier.weight(1f).height(54.dp), tonal = true, enabled = SwState.running)
                NovaButton(pick(lang, "Reset", "রিসেট"), { SwState.running = false; SwState.base = 0L; SwState.laps.clear() }, Modifier.weight(1f).height(54.dp), tonal = true, enabled = total > 0)
            }
        }
        val laps = SwState.laps.toList()
        if (laps.isNotEmpty()) {
            val splits = laps.mapIndexed { i, t -> t - (if (i == 0) 0L else laps[i - 1]) }
            val best = if (splits.size >= 3) splits.min() else -1L
            val worst = if (splits.size >= 3) splits.max() else -1L
            SectionHeader(pick(lang, "Laps", "ল্যাপ"))
            for (i in laps.indices.reversed()) {
                val color = when (splits[i]) { best -> NovaColors.green; worst -> NovaColors.red; else -> null }
                GlassCard(Modifier.fillMaxWidth(), accent = color, padding = 12.dp) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(pick(lang, "Lap ", "ল্যাপ ") + nn(i + 1), fontWeight = FontWeight.SemiBold)
                        Text(swFormat(splits[i], lang), fontWeight = FontWeight.Bold)
                        MutedText(swFormat(laps[i], lang))
                    }
                }
            }
        }
    }
}
