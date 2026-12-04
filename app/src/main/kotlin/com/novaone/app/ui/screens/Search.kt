package com.novaone.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.novaone.app.app
import com.novaone.app.core.Fmt
import com.novaone.app.core.Holiday
import com.novaone.app.core.pick
import com.novaone.app.data.*
import com.novaone.app.ui.*
import kotlinx.coroutines.flow.first
import java.time.LocalDate

private class SearchData(
    val holidays: List<Holiday>,
    val watch: List<WatchItem>,
    val txns: List<MoneyTxn>,
    val events: List<EventItem>,
    val todos: List<TodoItem>,
    val notifs: List<NotifItem>,
    val news: List<NewsItem>
)

private class SearchHit(val group: String, val title: String, val sub: String, val route: String, val color: androidx.compose.ui.graphics.Color)

@Composable
fun SearchScreen(nav: NavController) {
    val ctx = LocalContext.current
    val s = LocalSettings.current
    val lang = s.lang
    val app = ctx.app
    var q by remember { mutableStateOf("") }
    var data by remember { mutableStateOf<SearchData?>(null) }
    val fr = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        val dao = app.db.dao()
        val hol = try { app.holidays.load().values.flatMap { it.holidays } } catch (e: Exception) { emptyList() }
        data = SearchData(hol, dao.watchOnce(), dao.txnsOnce(), dao.eventsOnce(), dao.todosOnce(), dao.notifs().first(), dao.news(0L).first())
        try { fr.requestFocus() } catch (e: Exception) { }
    }

    val key = q.trim()
    val hits = remember(key, data, lang) {
        val out = ArrayList<SearchHit>()
        if (key.length >= 1) {
            fun has(t: String) = t.contains(key, ignoreCase = true)
            for (f in Features.list) if (has(f.en) || has(f.bn)) out.add(SearchHit(pick(lang, "Features", "ফিচার"), f.title(lang), "", f.route, f.color))
            val d = data
            if (d != null) {
                for (h in d.holidays) if (has(h.en) || has(h.bn)) out.add(SearchHit(pick(lang, "Holidays", "ছুটি"), pick(lang, h.en, h.bn), Fmt.dateWithWeekday(h.date, lang), "holidays", NovaColors.red))
                for (w in d.watch) if (has(w.code) || has(w.name)) out.add(SearchHit(pick(lang, "Watchlist", "ওয়াচলিস্ট"), w.code, w.name, "finance", NovaColors.green))
                for (t in d.txns) if (has(t.category) || has(t.note)) out.add(SearchHit(pick(lang, "Money", "অর্থ"), t.category + " · " + Fmt.money(t.amount, s.currency, lang, 0), Fmt.dateWithWeekday(LocalDate.ofEpochDay(t.epochDay), lang), "money", NovaColors.pink))
                for (e in d.events) if (has(e.title) || has(e.note)) out.add(SearchHit(pick(lang, "Events", "ইভেন্ট"), e.title, Fmt.dateWithWeekday(LocalDate.ofEpochDay(e.epochDay), lang), "calendar", NovaColors.violet))
                for (t in d.todos) if (has(t.title)) out.add(SearchHit(pick(lang, "To-Do", "করণীয়"), t.title, if (t.done) pick(lang, "done", "সম্পন্ন") else "", "todo", NovaColors.green))
                for (n in d.notifs) if (has(n.title) || has(n.body)) out.add(SearchHit(pick(lang, "Notifications", "নোটিফিকেশন"), n.title, n.body, "notifications", NovaColors.blue))
                for (n in d.news) if (has(n.title) || has(n.code)) out.add(SearchHit(pick(lang, "Share news", "শেয়ার সংবাদ"), n.title, n.code + " · " + n.source, "finance", NovaColors.cyan))
            }
        }
        out
    }

    ScrollScreen(title = pick(lang, "Search", "অনুসন্ধান"), onBack = { nav.popBackStack() }) {
        NovaField(q, { q = it }, pick(lang, "Search features, holidays, shares, entries…", "ফিচার, ছুটি, শেয়ার, এন্ট্রি খুঁজুন…"), Modifier.fillMaxWidth().focusRequester(fr), imeAction = ImeAction.Search)
        if (key.isEmpty()) MutedText(pick(lang, "Searches only data stored on this phone.", "শুধু এই ফোনে রাখা তথ্যে খোঁজে।"))
        else if (hits.isEmpty()) GlassCard(Modifier.fillMaxWidth()) { EmptyNote(pick(lang, "Nothing found.", "কিছু পাওয়া যায়নি।")) }
        var last = ""
        for (h in hits.take(80)) {
            if (h.group != last) { last = h.group; SectionHeader(h.group) }
            GlassCard(Modifier.fillMaxWidth(), onClick = { if (h.route in s.navOrder) nav.goTab(h.route) else nav.go(h.route) }, accent = h.color, padding = 12.dp) {
                Text(h.title, fontWeight = FontWeight.SemiBold, maxLines = 2)
                if (h.sub.isNotBlank()) MutedText(h.sub)
            }
        }
    }
}
