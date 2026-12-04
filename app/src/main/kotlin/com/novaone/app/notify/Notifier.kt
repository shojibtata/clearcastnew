package com.novaone.app.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.novaone.app.MainActivity
import com.novaone.app.NovaApp
import com.novaone.app.R
import com.novaone.app.core.pick
import com.novaone.app.data.NotifItem
import com.novaone.app.data.Settings
import java.time.LocalTime

data class NotifCat(val id: String, val en: String, val bn: String, val route: String)

object Notifier {
    val CATS = listOf(
        NotifCat("weather", "Weather", "আবহাওয়া", "weather"),
        NotifCat("prayer", "Prayer times", "নামাজের সময়", "islamic"),
        NotifCat("ramadan", "Sehri & Iftar", "সেহেরি ও ইফতার", "islamic"),
        NotifCat("stock", "Stock market", "শেয়ার বাজার", "finance"),
        NotifCat("invest", "Investment", "বিনিয়োগ", "finance"),
        NotifCat("news", "Share news", "শেয়ার সংবাদ", "finance"),
        NotifCat("calendar", "Calendar", "ক্যালেন্ডার", "calendar"),
        NotifCat("birthday", "Birthdays", "জন্মদিন", "calendar"),
        NotifCat("holiday", "Government holidays", "সরকারি ছুটি", "holidays"),
        NotifCat("reminder", "Personal reminders", "ব্যক্তিগত রিমাইন্ডার", "todo"),
        NotifCat("bills", "Expense & bills", "ব্যয় ও বিল", "money"),
        NotifCat("storage", "Storage", "স্টোরেজ", "storage"),
        NotifCat("battery", "Battery", "ব্যাটারি", "battery")
    )

    const val ACTION_STOP = "com.novaone.app.STOP_NOTIF"

    fun catName(id: String, lang: String): String =
        CATS.firstOrNull { it.id == id }?.let { pick(lang, it.en, it.bn) } ?: id

    fun inQuiet(s: Settings, now: LocalTime): Boolean {
        if (!s.quietOn) return false
        val m = now.hour * 60 + now.minute
        return if (s.quietStart <= s.quietEnd) m in s.quietStart until s.quietEnd
        else m >= s.quietStart || m < s.quietEnd
    }

    private fun prayerChannelId(s: Settings): String {
        val sound = if (s.azanOn && s.azanUri.isNotEmpty()) "azan${s.azanUri.hashCode()}" else "std"
        return "prayer_${sound}_${if (s.vibrate) "v" else "n"}"
    }

    fun ensureChannels(ctx: Context, s: Settings) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        for (c in CATS) {
            if (c.id == "prayer") continue
            val imp = if (c.id == "ramadan" || c.id == "reminder") NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT
            val ch = NotificationChannel("cat_${c.id}", c.en + " / " + c.bn, imp)
            nm.createNotificationChannel(ch)
        }
        val id = prayerChannelId(s)
        if (nm.getNotificationChannel(id) == null) {
            val ch = NotificationChannel(id, "Prayer times / নামাজের সময়", NotificationManager.IMPORTANCE_HIGH)
            ch.enableVibration(s.vibrate)
            if (s.azanOn && s.azanUri.isNotEmpty()) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                ch.setSound(Uri.parse(s.azanUri), attrs)
            }
            nm.createNotificationChannel(ch)
        }
    }

    /**
     * Posts a notification (unless the category is switched off) and records it in the notification history.
     * Quiet hours post silently. [forceSound] bypasses quiet hours (used for timers the user started).
     */
    suspend fun post(
        ctx: Context, s: Settings, category: String, title: String, body: String,
        notifId: Int, forceSound: Boolean = false, withStop: Boolean = false
    ) {
        if (category in s.notifOff) return
        ensureChannels(ctx, s)
        val route = CATS.firstOrNull { it.id == category }?.route ?: "home"
        val silent = !forceSound && inQuiet(s, LocalTime.now())
        val channel = if (category == "prayer") prayerChannelId(s) else "cat_$category"
        val open = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("route", route)
        }
        val pi = PendingIntent.getActivity(ctx, notifId, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_nova)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(if (category == "prayer" || category == "ramadan") NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setSilent(silent)
        if (withStop) {
            val stop = Intent(ctx, NovaReceiver::class.java).setAction(ACTION_STOP).putExtra("id", notifId)
            val spi = PendingIntent.getBroadcast(ctx, notifId + 70000, stop, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            b.addAction(0, pick(s.lang, "Stop", "বন্ধ করুন"), spi)
        }
        try {
            val nm = NotificationManagerCompat.from(ctx)
            if (nm.areNotificationsEnabled()) nm.notify(notifId, b.build())
        } catch (e: SecurityException) {
        }
        try {
            (ctx.applicationContext as NovaApp).db.dao().insertNotif(NotifItem(category = category, title = title, body = body, time = System.currentTimeMillis()))
        } catch (e: Exception) {
        }
    }
}
