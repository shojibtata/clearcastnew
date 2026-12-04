package com.novaone.app.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.novaone.app.core.Fmt
import com.novaone.app.core.pick
import com.novaone.app.ui.*
import java.util.Locale

@Composable
fun BatteryScreen(nav: NavController) {
    val ctx = LocalContext.current
    val lang = LocalSettings.current.lang
    var intent by remember { mutableStateOf<Intent?>(null) }
    DisposableEffect(Unit) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { intent = i }
        }
        val sticky = ContextCompat.registerReceiver(ctx, r, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        if (sticky != null) intent = sticky
        onDispose { try { ctx.unregisterReceiver(r) } catch (e: Exception) { } }
    }
    val i = intent
    val bm = remember { ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager }
    val pm = remember { ctx.getSystemService(Context.POWER_SERVICE) as PowerManager }

    ScrollScreen(title = pick(lang, "Battery", "ব্যাটারি"), onBack = { nav.popBackStack() }) {
        if (i == null) {
            GlassCard(Modifier.fillMaxWidth()) { Text(pick(lang, "Reading battery…", "ব্যাটারি পড়া হচ্ছে…")) }
            return@ScrollScreen
        }
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val pct = if (level >= 0 && scale > 0) level * 100f / scale else -1f
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plug = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val health = i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val volt = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
        val tech = i.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: ""
        val col = when { pct < 0 -> NovaColors.blue; pct <= 15 -> NovaColors.red; pct <= 40 -> NovaColors.orange; else -> NovaColors.green }

        GlassCard(Modifier.fillMaxWidth(), accent = col) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(200.dp)) {
                    val w = 18.dp.toPx()
                    drawArc(col.copy(alpha = 0.18f), 135f, 270f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
                    if (pct > 0) drawArc(col, 135f, 270f * pct / 100f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BigText(if (pct < 0) "—" else Fmt.num(lang, "${pct.toInt()}%"), col, 44)
                    Text(
                        when (status) {
                            BatteryManager.BATTERY_STATUS_CHARGING -> pick(lang, "Charging", "চার্জ হচ্ছে")
                            BatteryManager.BATTERY_STATUS_FULL -> pick(lang, "Full", "পূর্ণ")
                            BatteryManager.BATTERY_STATUS_DISCHARGING -> pick(lang, "Discharging", "ডিসচার্জ হচ্ছে")
                            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> pick(lang, "Not charging", "চার্জ হচ্ছে না")
                            else -> pick(lang, "Unknown", "অজানা")
                        }, style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            val rows = ArrayList<Pair<String, String>>()
            rows.add(pick(lang, "Power source", "পাওয়ার উৎস") to when {
                plug and BatteryManager.BATTERY_PLUGGED_AC != 0 -> "AC"
                plug and BatteryManager.BATTERY_PLUGGED_USB != 0 -> "USB"
                plug and BatteryManager.BATTERY_PLUGGED_WIRELESS != 0 -> pick(lang, "Wireless", "ওয়্যারলেস")
                else -> pick(lang, "Battery", "ব্যাটারি")
            })
            rows.add(pick(lang, "Health", "স্বাস্থ্য") to when (health) {
                BatteryManager.BATTERY_HEALTH_GOOD -> pick(lang, "Good", "ভালো")
                BatteryManager.BATTERY_HEALTH_OVERHEAT -> pick(lang, "Overheat", "অতিরিক্ত গরম")
                BatteryManager.BATTERY_HEALTH_DEAD -> pick(lang, "Dead", "নষ্ট")
                BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> pick(lang, "Over voltage", "অতিরিক্ত ভোল্টেজ")
                BatteryManager.BATTERY_HEALTH_COLD -> pick(lang, "Cold", "ঠান্ডা")
                BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> pick(lang, "Failure", "ত্রুটি")
                else -> pick(lang, "Not reported", "জানানো হয়নি")
            })
            rows.add(pick(lang, "Temperature", "তাপমাত্রা") to if (temp == Int.MIN_VALUE) pick(lang, "Not reported", "জানানো হয়নি") else Fmt.num(lang, String.format(Locale.US, "%.1f °C", temp / 10.0)))
            rows.add(pick(lang, "Voltage", "ভোল্টেজ") to if (volt <= 0) pick(lang, "Not reported", "জানানো হয়নি") else Fmt.num(lang, String.format(Locale.US, "%.2f V", volt / 1000.0)))
            if (tech.isNotBlank()) rows.add(pick(lang, "Technology", "প্রযুক্তি") to tech)
            val cur = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            if (cur != Int.MIN_VALUE && cur != 0) rows.add(pick(lang, "Current", "কারেন্ট") to Fmt.num(lang, String.format(Locale.US, "%d mA", Math.abs(cur) / 1000)))
            val cc = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            if (cc != Int.MIN_VALUE && cc > 0) rows.add(pick(lang, "Charge left", "অবশিষ্ট চার্জ") to Fmt.num(lang, String.format(Locale.US, "%d mAh", cc / 1000)))
            if (Build.VERSION.SDK_INT >= 28) {
                val ms = bm.computeChargeTimeRemaining()
                if (ms > 0) rows.add(pick(lang, "Time to full", "পূর্ণ হতে") to Fmt.num(lang, "${ms / 3_600_000}h ${(ms / 60_000) % 60}m"))
            }
            rows.add(pick(lang, "Battery saver", "ব্যাটারি সেভার") to if (pm.isPowerSaveMode) pick(lang, "On", "চালু") else pick(lang, "Off", "বন্ধ"))
            for ((k, v) in rows) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(k, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(v, fontWeight = FontWeight.Bold)
            }
        }
        NovaButton(pick(lang, "Battery saver settings", "ব্যাটারি সেভার সেটিংস"), { utilStart(ctx, Intent(AndroidSettings.ACTION_BATTERY_SAVER_SETTINGS)) }, Modifier.fillMaxWidth(), tonal = true)
        MutedText(pick(lang, "Values the phone does not report are shown as “Not reported”. No estimates are invented.", "ফোন যে মান জানায় না সেগুলো “জানানো হয়নি” দেখানো হয়। কোনো আন্দাজ বানানো হয় না।"))
    }
}
