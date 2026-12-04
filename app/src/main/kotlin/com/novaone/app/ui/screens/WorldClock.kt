package com.novaone.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.novaone.app.app
import com.novaone.app.core.Bn
import com.novaone.app.core.DHAKA
import com.novaone.app.core.Fmt
import com.novaone.app.core.pick
import com.novaone.app.data.Defaults
import com.novaone.app.data.Prefs
import com.novaone.app.ui.*
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

private class City(val zone: String, val en: String, val bn: String)

private val CITIES = listOf(
    City("Asia/Dhaka", "Dhaka", "ঢাকা"), City("Asia/Riyadh", "Riyadh / Makkah", "রিয়াদ / মক্কা"), City("Asia/Dubai", "Dubai", "দুবাই"),
    City("Asia/Qatar", "Doha", "দোহা"), City("Asia/Kuwait", "Kuwait City", "কুয়েত সিটি"), City("Asia/Muscat", "Muscat", "মাস্কাট"),
    City("Asia/Karachi", "Karachi", "করাচি"), City("Asia/Kolkata", "Kolkata / Delhi", "কলকাতা / দিল্লি"), City("Asia/Kathmandu", "Kathmandu", "কাঠমান্ডু"),
    City("Asia/Colombo", "Colombo", "কলম্বো"), City("Asia/Kuala_Lumpur", "Kuala Lumpur", "কুয়ালালামপুর"), City("Asia/Singapore", "Singapore", "সিঙ্গাপুর"),
    City("Asia/Bangkok", "Bangkok", "ব্যাংকক"), City("Asia/Hong_Kong", "Hong Kong", "হংকং"), City("Asia/Shanghai", "Shanghai / Beijing", "সাংহাই / বেইজিং"),
    City("Asia/Tokyo", "Tokyo", "টোকিও"), City("Asia/Seoul", "Seoul", "সিউল"), City("Australia/Sydney", "Sydney", "সিডনি"),
    City("Pacific/Auckland", "Auckland", "অকল্যান্ড"), City("Europe/Istanbul", "Istanbul", "ইস্তানবুল"), City("Africa/Cairo", "Cairo", "কায়রো"),
    City("Africa/Johannesburg", "Johannesburg", "জোহানেসবার্গ"), City("Africa/Lagos", "Lagos", "লাগোস"), City("Africa/Nairobi", "Nairobi", "নাইরোবি"),
    City("Europe/Moscow", "Moscow", "মস্কো"), City("Europe/London", "London", "লন্ডন"), City("Europe/Paris", "Paris", "প্যারিস"),
    City("Europe/Berlin", "Berlin", "বার্লিন"), City("Europe/Rome", "Rome", "রোম"), City("Europe/Madrid", "Madrid", "মাদ্রিদ"),
    City("America/New_York", "New York", "নিউ ইয়র্ক"), City("America/Chicago", "Chicago", "শিকাগো"), City("America/Denver", "Denver", "ডেনভার"),
    City("America/Los_Angeles", "Los Angeles", "লস অ্যাঞ্জেলেস"), City("America/Toronto", "Toronto", "টরন্টো"), City("America/Mexico_City", "Mexico City", "মেক্সিকো সিটি"),
    City("America/Sao_Paulo", "São Paulo", "সাও পাওলো"), City("UTC", "UTC", "UTC")
)

private fun cityName(zone: String, lang: String): String {
    val c = CITIES.firstOrNull { it.zone == zone }
    return if (c != null) pick(lang, c.en, c.bn) else zone.substringAfterLast('/').replace('_', ' ')
}

@Composable
fun WorldClockScreen(nav: NavController) {
    val ctx = LocalContext.current
    val s = LocalSettings.current
    val lang = s.lang
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { while (true) { now = Instant.now(); delay(1000) } }
    var adding by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }

    val dhakaOffset = DHAKA.rules.getOffset(now).totalSeconds
    val dhakaDate = now.atZone(DHAKA).toLocalDate()

    fun save(list: List<String>) { ctx.app.save { putList(Prefs.CLOCKS, list) } }

    @Composable
    fun ClockCard(zoneId: String, label: String, removable: Boolean) {
        val zone = try { ZoneId.of(zoneId) } catch (e: Exception) { return }
        val z = now.atZone(zone)
        val off = zone.rules.getOffset(now).totalSeconds
        val diff = (off - dhakaOffset) / 60
        val diffText = when {
            diff == 0 -> pick(lang, "Same time as Dhaka", "ঢাকার সময়ের সমান")
            else -> {
                val a = Math.abs(diff)
                val hm = (if (a / 60 > 0) Fmt.num(lang, a / 60) + pick(lang, " h", " ঘণ্টা") else "") + (if (a % 60 > 0) " " + Fmt.num(lang, a % 60) + pick(lang, " min", " মিনিট") else "")
                (if (diff > 0) pick(lang, "Ahead of Dhaka by ", "ঢাকার ", ) else pick(lang, "Behind Dhaka by ", "ঢাকার ")) + hm.trim() +
                    (if (lang == "bn") (if (diff > 0) " এগিয়ে" else " পিছিয়ে") else "")
            }
        }
        val dayRel = when {
            z.toLocalDate().isAfter(dhakaDate) -> pick(lang, "Tomorrow", "আগামীকাল")
            z.toLocalDate().isBefore(dhakaDate) -> pick(lang, "Yesterday", "গতকাল")
            else -> pick(lang, "Today", "আজ")
        }
        val offId = zone.rules.getOffset(now).id.let { if (it == "Z") "+00:00" else it }
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.cyan, padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label, fontWeight = FontWeight.SemiBold)
                    MutedText(Fmt.date(z.toLocalDate(), lang) + " · " + Bn.weekday(z.toLocalDate()) + " · " + dayRel)
                    MutedText("UTC" + Fmt.num(lang, offId) + " · " + diffText)
                }
                Column(horizontalAlignment = Alignment.End) {
                    BigText(Fmt.time(z.toLocalTime().withNano(0), lang), NovaColors.cyan, 26)
                }
                if (removable) IconButton(onClick = { save(s.clocks.filter { it != zoneId }) }) { Icon(Icons.Filled.Close, contentDescription = null) }
            }
        }
    }

    ScrollScreen(
        title = pick(lang, "World Clock", "বিশ্ব ঘড়ি"), onBack = { nav.popBackStack() },
        fab = { AddFab { adding = true } }
    ) {
        val local = ZoneId.systemDefault().id
        ClockCard(local, pick(lang, "This phone", "এই ফোন") + " · " + cityName(local, lang), false)
        if (s.clocks.isEmpty()) GlassCard(Modifier.fillMaxWidth()) { EmptyNote(pick(lang, "No cities added. Tap + to add one.", "কোনো শহর যোগ নেই। যোগ করতে + চাপুন।")) }
        for (z in s.clocks) ClockCard(z, cityName(z, lang), true)
        NovaButton(pick(lang, "Reset to default cities", "ডিফল্ট শহর ফিরিয়ে আনুন"), { save(Defaults.CLOCKS) }, Modifier.fillMaxWidth(), tonal = true)
        MutedText(pick(lang, "Times follow each city's real time-zone rules, including daylight saving where it applies.", "প্রতিটি শহরের আসল টাইম-জোন নিয়ম (ডে-লাইট সেভিংসহ) অনুযায়ী সময় দেখানো হয়।"))
    }

    if (adding) {
        NovaDialog(pick(lang, "Add city", "শহর যোগ করুন"), { adding = false; q = "" }, pick(lang, "Close", "বন্ধ"), { adding = false; q = "" }) {
            NovaField(q, { q = it }, pick(lang, "Search", "খুঁজুন"))
            val list = CITIES.filter { it.zone !in s.clocks && (q.isBlank() || it.en.contains(q.trim(), true) || it.bn.contains(q.trim())) }
            if (list.isEmpty()) MutedText(pick(lang, "No match.", "কিছু পাওয়া যায়নি।"))
            for (c in list) {
                NovaButton(pick(lang, c.en, c.bn), { save(s.clocks + c.zone); adding = false; q = "" }, Modifier.fillMaxWidth(), tonal = true)
            }
        }
    }
}
