package com.novaone.app.device

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.novaone.app.core.DHAKA
import com.novaone.app.data.PersonDay
import com.novaone.app.data.Settings
import java.time.Instant
import java.time.ZoneOffset

/** Read-only access to birthdays stored on the phone (contacts and calendar). Never modifies anything. */
object DeviceBirthdays {
    private fun granted(ctx: Context, p: String) =
        ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    private val DATE = Regex("^(\\d{4}|-)-(\\d{1,2})-(\\d{1,2})")
    private val KEYWORDS = Regex("(?i)birthday|b'day|bday|জন্মদিন|জন্মবার্ষিকী|বার্থডে")

    fun load(ctx: Context, s: Settings): List<PersonDay> {
        val out = ArrayList<PersonDay>()
        if (s.contactBirthdays && granted(ctx, Manifest.permission.READ_CONTACTS)) out.addAll(contacts(ctx))
        if (s.calendarBirthdays && granted(ctx, Manifest.permission.READ_CALENDAR)) out.addAll(calendar(ctx))
        return out.distinctBy { it.name.lowercase() + it.month + "-" + it.day }
    }

    private fun contacts(ctx: Context): List<PersonDay> {
        val out = ArrayList<PersonDay>()
        try {
            val cursor = ctx.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.DISPLAY_NAME, ContactsContract.CommonDataKinds.Event.START_DATE),
                ContactsContract.Data.MIMETYPE + "=? AND " + ContactsContract.CommonDataKinds.Event.TYPE + "=?",
                arrayOf(
                    ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
                    ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()
                ),
                null
            )
            cursor?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0) ?: continue
                    val raw = c.getString(1) ?: continue
                    val m = DATE.find(raw.trim()) ?: continue
                    val year = m.groupValues[1].toIntOrNull()
                    val mon = m.groupValues[2].toIntOrNull() ?: continue
                    val day = m.groupValues[3].toIntOrNull() ?: continue
                    if (mon !in 1..12 || day !in 1..31) continue
                    out.add(PersonDay(name, mon, day, year, "contacts"))
                }
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun calendar(ctx: Context): List<PersonDay> {
        val out = ArrayList<PersonDay>()
        try {
            val start = System.currentTimeMillis()
            val end = start + 366L * 24 * 3600 * 1000
            val b = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(b, start)
            ContentUris.appendId(b, end)
            val cursor = ctx.contentResolver.query(
                b.build(),
                arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY),
                null, null, CalendarContract.Instances.BEGIN + " ASC"
            )
            cursor?.use { c ->
                while (c.moveToNext()) {
                    val title = c.getString(0) ?: continue
                    if (!KEYWORDS.containsMatchIn(title)) continue
                    val begin = c.getLong(1)
                    val allDay = c.getInt(2) == 1
                    val d = Instant.ofEpochMilli(begin).atZone(if (allDay) ZoneOffset.UTC else DHAKA).toLocalDate()
                    out.add(PersonDay(title.trim(), d.monthValue, d.dayOfMonth, null, "calendar"))
                }
            }
        } catch (e: Exception) {
        }
        return out
    }
}
