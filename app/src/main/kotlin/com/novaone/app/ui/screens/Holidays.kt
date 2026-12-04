package com.novaone.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.novaone.app.app
import com.novaone.app.core.Bn
import com.novaone.app.core.Fmt
import com.novaone.app.core.Holiday
import com.novaone.app.core.HolidayLogic
import com.novaone.app.core.pick
import com.novaone.app.core.todayBd
import com.novaone.app.data.HolidayYear
import com.novaone.app.ui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private fun holidayTypeLabel(t: String, lang: String): String = when (t) {
    "general" -> pick(lang, "General holiday", "সাধারণ ছুটি")
    "executive" -> pick(lang, "Executive order", "নির্বাহী আদেশে ছুটি")
    "optional" -> pick(lang, "Optional", "ঐচ্ছিক")
    else -> t
}

@Composable
private fun HolidayRow(h: Holiday, today: LocalDate, lang: String) {
    val left = ChronoUnit.DAYS.between(today, h.date)
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.width(78.dp)) {
            Text(Fmt.dayMonth(h.date, lang), fontWeight = FontWeight.Bold)
            Text(Bn.weekday(h.date), style = MaterialTheme.typography.labelMedium, color = NovaColors.red)
        }
        Column(Modifier.weight(1f)) {
            Text(pick(lang, h.en, h.bn), fontWeight = FontWeight.SemiBold)
            MutedText(
                holidayTypeLabel(h.type, lang) +
                    (if (h.provisional) " · " + pick(lang, "provisional (moon sighting)", "সম্ভাব্য (চাঁদ দেখা সাপেক্ষে)") else "") +
                    (if (h.region != null) " · " + pick(lang, "only ${h.region}", "শুধু ${h.region}") else "")
            )
        }
        if (left >= 0) {
            Text(
                when (left) {
                    0L -> pick(lang, "Today", "আজ")
                    1L -> pick(lang, "Tomorrow", "আগামীকাল")
                    else -> Fmt.num(lang, left.toString()) + pick(lang, " days", " দিন")
                },
                color = NovaColors.orange, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
fun HolidaysScreen(nav: NavController) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val s = LocalSettings.current
    val lang = s.lang
    val app = ctx.app
    val scope = rememberCoroutineScope()
    val today = todayBd()

    var years by remember { mutableStateOf<Map<Int, HolidayYear>?>(null) }
    var year by remember { mutableIntStateOf(today.year) }
    var showPast by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        years = try { app.holidays.load() } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyMap() }
    }

    ScrollScreen(title = pick(lang, "Government Holidays", "সরকারি ছুটি"), onBack = { nav.popBackStack() }) {
        val ys = years
        if (ys == null) {
            GlassCard(Modifier.fillMaxWidth()) { Text(pick(lang, "Loading…", "লোড হচ্ছে…")) }
        } else if (ys.isEmpty()) {
            GlassCard(Modifier.fillMaxWidth()) { EmptyNote(pick(lang, "Holiday data is not available.", "ছুটির তথ্য পাওয়া যায়নি।")) }
        } else {
            val all = ys.values.flatMap { it.holidays }
            val up = HolidayLogic.upcoming(all, today, 5)
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.red) {
                SectionHeader(pick(lang, "Upcoming", "আসন্ন ছুটি"))
                if (up.isEmpty()) EmptyNote(pick(lang, "No upcoming holiday in the loaded lists.", "লোড করা তালিকায় আর কোনো আসন্ন ছুটি নেই।"))
                for (h in up) HolidayRow(h, today, lang)
                MutedText(pick(lang, "Past holidays leave this list automatically; the next one moves up.", "পার হওয়া ছুটি নিজে থেকেই সরে যায়; পরেরটি উপরে আসে।"))
            }

            val yearKeys = ys.keys.sorted()
            if (year !in yearKeys) year = yearKeys.firstOrNull { it >= today.year } ?: yearKeys.last()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (y in yearKeys) Pill(Fmt.num(lang, y), y == year, { year = y })
                Pill(pick(lang, "Show past", "পুরনো দেখুন"), showPast, { showPast = !showPast }, color = NovaColors.blue)
            }

            val hy = ys[year]
            if (hy != null) {
                for (m in 1..12) {
                    val list = HolidayLogic.inMonth(hy.holidays, year, m).filter { showPast || !it.date.isBefore(today) }
                    if (list.isEmpty()) continue
                    GlassCard(Modifier.fillMaxWidth()) {
                        SectionHeader(Fmt.month(lang, m) + " " + Fmt.num(lang, year))
                        for (h in list) HolidayRow(h, today, lang)
                    }
                }
                val days = hy.holidays.map { it.date }.distinct().size
                GlassCard(Modifier.fillMaxWidth()) {
                    MutedText(pick(lang, "${hy.holidays.size} entries on $days dates for ${hy.year}.", "${Fmt.num(lang, hy.year)} সালে ${Fmt.num(lang, hy.holidays.size)}টি ছুটি, ${Fmt.num(lang, days)}টি তারিখে।"))
                    MutedText(pick(lang, "Source: ", "সূত্র: ") + hy.authority)
                    MutedText(pick(lang, "List updated: ", "তালিকা হালনাগাদ: ") + hy.updated)
                    if (hy.note.isNotBlank()) MutedText(hy.note)
                }
            }

            NovaButton(pick(lang, "Check for update", "হালনাগাদ দেখুন"), {
                if (!s.holidayUrl.startsWith("https://")) {
                    ctx.toast(pick(lang, "No online feed is set. Add one in Settings → Government holiday data.", "কোনো অনলাইন ফিড দেওয়া নেই। সেটিংস → সরকারি ছুটির তথ্যে যোগ করুন।"))
                } else scope.launch {
                    busy = true
                    val n = try { app.holidays.refreshRemote(s.holidayUrl, listOf(today.year, today.year + 1, today.year + 2)) } catch (e: CancellationException) { throw e } catch (e: Exception) { -1 }
                    busy = false
                    ctx.toast(when {
                        n < 0 -> pick(lang, "Could not reach the feed.", "ফিডে পৌঁছানো যায়নি।")
                        n == 0 -> pick(lang, "Already up to date.", "ইতিমধ্যে হালনাগাদ আছে।")
                        else -> pick(lang, "Holiday list updated.", "ছুটির তালিকা হালনাগাদ হয়েছে।")
                    })
                    reload++
                }
            }, Modifier.fillMaxWidth(), tonal = true, enabled = !busy)
        }
    }
}
