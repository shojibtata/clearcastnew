package com.novaone.app.ui.screens

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.novaone.app.app
import com.novaone.app.core.DHAKA
import com.novaone.app.core.Fmt
import com.novaone.app.core.pick
import com.novaone.app.data.NotifItem
import com.novaone.app.data.Prefs
import com.novaone.app.notify.Notifier
import com.novaone.app.ui.*
import kotlinx.coroutines.launch
import java.time.Instant

@Composable
fun NotificationsScreen(nav: NavController) {
    val ctx = LocalContext.current
    val s = LocalSettings.current
    val lang = s.lang
    val app = ctx.app
    val dao = remember { app.db.dao() }
    val scope = rememberCoroutineScope()
    val items by dao.notifs().collectAsStateWithLifecycle(initialValue = emptyList<NotifItem>())
    var clearAsk by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }

    ScrollScreen(title = pick(lang, "Notification Centre", "নোটিফিকেশন কেন্দ্র"), onBack = { nav.popBackStack() }) {
        val t = tick
        val notifOk = Build.VERSION.SDK_INT < 33 || utilHas(ctx, Manifest.permission.POST_NOTIFICATIONS)
        val exactOk = if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: false) else true
        GlassCard(Modifier.fillMaxWidth(), accent = if (notifOk && exactOk) NovaColors.green else NovaColors.orange) {
            SectionHeader(pick(lang, "Delivery health", "ডেলিভারির অবস্থা") + if (t < 0) "" else "")
            Row(Modifier.fillMaxWidth()) {
                Text(pick(lang, "Notifications", "নোটিফিকেশন"), Modifier.weight(1f))
                Text(if (notifOk) pick(lang, "Allowed", "অনুমোদিত") else pick(lang, "Blocked", "বন্ধ"), color = if (notifOk) NovaColors.up else NovaColors.orange, fontWeight = FontWeight.Bold)
            }
            if (!notifOk) {
                MutedText(pick(lang, "Without this permission prayer times, reminders and alerts cannot be shown.", "এই অনুমতি ছাড়া নামাজ, রিমাইন্ডার ও সতর্কতা দেখানো যাবে না।"))
                NovaButton(pick(lang, "Allow notifications", "নোটিফিকেশন অনুমতি দিন"), {
                    if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else utilOpenAppSettings(ctx)
                }, Modifier.fillMaxWidth())
            }
            Row(Modifier.fillMaxWidth()) {
                Text(pick(lang, "Exact alarms", "নির্দিষ্ট সময়ের অ্যালার্ম"), Modifier.weight(1f))
                Text(if (exactOk) pick(lang, "Allowed", "অনুমোদিত") else pick(lang, "Off", "বন্ধ"), color = if (exactOk) NovaColors.up else NovaColors.orange, fontWeight = FontWeight.Bold)
            }
            if (!exactOk) {
                MutedText(pick(lang, "Without it, prayer and reminder alerts may arrive a few minutes late.", "এটি না থাকলে নামাজ ও রিমাইন্ডার কয়েক মিনিট দেরিতে আসতে পারে।"))
                NovaButton(pick(lang, "Allow exact alarms", "নির্দিষ্ট সময়ের অ্যালার্মের অনুমতি"), {
                    if (Build.VERSION.SDK_INT >= 31) utilStart(ctx, Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName)))
                }, Modifier.fillMaxWidth(), tonal = true)
            }
            NovaButton(pick(lang, "Battery optimisation list", "ব্যাটারি অপ্টিমাইজেশন তালিকা"), {
                utilStart(ctx, Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }, Modifier.fillMaxWidth(), tonal = true)
            MutedText(pick(lang, "If alerts are late, set NOVA ONE to “Unrestricted” battery use.", "অ্যালার্ট দেরিতে এলে NOVA ONE-কে ব্যাটারিতে “Unrestricted” করে দিন।"))
            NovaButton(pick(lang, "Send a test notification", "পরীক্ষামূলক নোটিফিকেশন পাঠান"), {
                scope.launch { Notifier.post(ctx, s, "reminder", "NOVA ONE", pick(lang, "Notifications are working.", "নোটিফিকেশন কাজ করছে।"), 9001, forceSound = true) }
            }, Modifier.fillMaxWidth())
            NovaButton(pick(lang, "System notification settings", "সিস্টেম নোটিফিকেশন সেটিংস"), {
                utilStart(ctx, Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName))
            }, Modifier.fillMaxWidth(), tonal = true)
        }

        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.violet) {
            SectionHeader(pick(lang, "Categories", "বিভাগ"))
            for (c in Notifier.CATS) {
                SwitchRow(Notifier.catName(c.id, lang), c.id !in s.notifOff, { on ->
                    val set = s.notifOff.toMutableSet()
                    if (on) set.remove(c.id) else set.add(c.id)
                    app.save { putList(Prefs.NOTIF_OFF, set) }
                })
            }
        }

        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.blue) {
            SectionHeader(pick(lang, "Quiet hours", "নীরব সময়"))
            SwitchRow(pick(lang, "Silence notifications during quiet hours", "নীরব সময়ে নোটিফিকেশন শব্দহীন"), s.quietOn, { v -> app.save { put(Prefs.QUIET_ON, v) } })
            if (s.quietOn) {
                TimePickerButton(s.quietStart, { v -> app.save { put(Prefs.QUIET_START, v) } }, pick(lang, "From", "শুরু"), Modifier.fillMaxWidth())
                TimePickerButton(s.quietEnd, { v -> app.save { put(Prefs.QUIET_END, v) } }, pick(lang, "Until", "শেষ"), Modifier.fillMaxWidth())
            }
        }

        SectionHeader(pick(lang, "History", "ইতিহাস"), trailing = {
            if (items.isNotEmpty()) {
                NovaButton(pick(lang, "Mark read", "পঠিত"), { scope.launch { dao.markAllRead() } }, tonal = true)
                Spacer(Modifier.width(6.dp))
                NovaButton(pick(lang, "Clear", "মুছুন"), { clearAsk = true }, tonal = true)
            }
        })
        if (items.isEmpty()) GlassCard(Modifier.fillMaxWidth()) { EmptyNote(pick(lang, "No notifications yet.", "এখনো কোনো নোটিফিকেশন নেই।")) }
        var lastDay: java.time.LocalDate? = null
        for (n in items) {
            val z = Instant.ofEpochMilli(n.time).atZone(DHAKA)
            val d = z.toLocalDate()
            if (d != lastDay) {
                lastDay = d
                SectionHeader(Fmt.dateWithWeekday(d, lang))
            }
            GlassCard(Modifier.fillMaxWidth(), accent = if (!n.read) NovaColors.violet else null, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(n.title, fontWeight = if (n.read) FontWeight.Normal else FontWeight.Bold)
                        if (n.body.isNotBlank()) Text(n.body, style = MaterialTheme.typography.bodySmall)
                        MutedText(Notifier.catName(n.category, lang) + " · " + Fmt.time(z.toLocalTime(), lang))
                    }
                    IconButton(onClick = { scope.launch { dao.deleteNotif(n.id) } }) { Icon(Icons.Filled.Delete, contentDescription = pick(lang, "Delete", "মুছুন")) }
                }
            }
        }
    }

    if (clearAsk) ConfirmDialog(pick(lang, "Clear all history?", "সব ইতিহাস মুছবেন?"), pick(lang, "All saved notifications will be removed from this list.", "এই তালিকার সব সংরক্ষিত নোটিফিকেশন মুছে যাবে।"), pick(lang, "Clear", "মুছুন"),
        onConfirm = { clearAsk = false; scope.launch { dao.clearNotifs() } }, onDismiss = { clearAsk = false })
}
