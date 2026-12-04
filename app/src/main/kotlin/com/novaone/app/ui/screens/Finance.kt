package com.novaone.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import com.novaone.app.NovaApp
import com.novaone.app.app
import com.novaone.app.core.Bn
import com.novaone.app.core.DHAKA
import com.novaone.app.core.Fmt
import com.novaone.app.core.Holding
import com.novaone.app.core.Holiday
import com.novaone.app.core.Invest
import com.novaone.app.core.Market
import com.novaone.app.core.NewsFact
import com.novaone.app.core.DividendFact
import com.novaone.app.core.Parsers
import com.novaone.app.core.Quote
import com.novaone.app.core.RssItem
import com.novaone.app.core.ShareAnalysis
import com.novaone.app.core.TradeRec
import com.novaone.app.core.pick
import com.novaone.app.core.todayBd
import com.novaone.app.data.NewsItem
import com.novaone.app.data.Portfolio
import com.novaone.app.data.Prefs
import com.novaone.app.data.QuoteSnapshot
import com.novaone.app.data.Trade
import com.novaone.app.data.WatchItem
import com.novaone.app.data.settingsStore
import com.novaone.app.ui.ConfirmDialog
import com.novaone.app.ui.EmptyNote
import com.novaone.app.ui.FinanceSections
import com.novaone.app.ui.GlassCard
import com.novaone.app.ui.LocalLang
import com.novaone.app.ui.LocalSettings
import com.novaone.app.ui.MutedText
import com.novaone.app.ui.NovaButton
import com.novaone.app.ui.NovaColors
import com.novaone.app.ui.NovaField
import com.novaone.app.ui.Pill
import com.novaone.app.ui.ScrollScreen
import com.novaone.app.ui.StatTile
import com.novaone.app.ui.nn
import com.novaone.app.ui.toast
import com.novaone.app.ui.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.util.Locale

// =====================================================================================================
//  Shared (file-internal to the Finance feature) models
// =====================================================================================================

/** A dividend announcement for the current calendar year, detected from a news headline. */
internal data class FinDiv(
    val code: String,
    val kind: String,
    val detail: String?,
    val epochDay: Long,
    val title: String,
    val link: String,
    val source: String
)

/** Everything the Finance sections need, computed once per recomposition. */
internal class FinData(
    val lang: String,
    val sym: String,
    val commissionPct: Double,
    val quotes: Map<String, Quote>,
    val watch: List<WatchItem>,
    val portfolios: List<Portfolio>,
    val selPid: Long,                      // -1 = all portfolios
    val allTrades: List<Trade>,
    val trades: List<Trade>,               // trades of the selected portfolio(s)
    val positions: Map<String, Holding>,   // by code, selected portfolio(s), including fully sold ones
    val held: List<Holding>,               // qty > 0
    val codes: List<String>,               // held + watchlist, distinct
    val names: Map<String, String>,
    val news: List<NewsItem>,              // last two months only, for [codes]
    val divs: List<FinDiv>,                // current calendar year only
    val year: Int,
    val newsChecked: Boolean
) {
    fun quote(code: String): Quote? = quotes[code]?.takeIf { it.ltp > 0.0 }
}

/** Mutable screen state + the network/DB actions. */
internal class FinState(val app: NovaApp, val scope: CoroutineScope) {
    var snap by mutableStateOf<QuoteSnapshot?>(null)
    var quoteLoading by mutableStateOf(false)
    var quoteFailed by mutableStateOf(false)
    var newsLoading by mutableStateOf(false)
    var newsDone by mutableStateOf(0)
    var newsTotal by mutableStateOf(0)
    var newsFailed by mutableStateOf<List<String>>(emptyList())
    var newsRefreshed by mutableStateOf(false)
    var storedDivs by mutableStateOf<List<FinDiv>>(emptyList())
    var autoNewsTried = false

    fun refreshQuotes() {
        if (quoteLoading) return
        quoteLoading = true
        scope.launch {
            try {
                snap = app.dse.fetchQuotes()
                quoteFailed = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                quoteFailed = true
            } finally {
                quoteLoading = false
            }
        }
    }

    fun refreshNews(codes: List<String>, names: Map<String, String>, newsOn: Boolean) {
        if (newsLoading || !newsOn || codes.isEmpty()) return
        val list = codes.take(25)
        newsLoading = true
        newsDone = 0
        newsTotal = list.size
        newsFailed = emptyList()
        scope.launch {
            val dao = app.db.dao()
            val failed = ArrayList<String>()
            var ok = 0
            try {
                val two = todayBd().minusMonths(2).atStartOfDay(DHAKA).toInstant().toEpochMilli()
                dao.purgeNews(two, System.currentTimeMillis())
                for (code in list) {
                    try {
                        val items = app.dse.news(code, names[code]).map { app.dse.toEntity(code, it) }
                        dao.insertNews(items)
                        ok++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failed.add(code)
                    }
                    newsDone = newsDone + 1
                }
            } finally {
                newsFailed = failed
                if (ok > 0) newsRefreshed = true
                newsLoading = false
            }
        }
    }

    suspend fun syncDivs(derived: List<FinDiv>, year: Int) {
        val key = finDivKey(year)
        val stored = finDecodeDivs(app.prefs.stringOrNull(key) ?: "")
        val merged = finMergeDivs(stored, derived)
        if (merged.size != stored.size) app.prefs.put(key, finEncodeDivs(merged))
        storedDivs = merged
    }
}

private fun finDivKey(year: Int): Preferences.Key<String> = stringPreferencesKey("fin_div_$year")

private const val FIN_SEP = '\u001F'

internal fun finEncodeDivs(list: List<FinDiv>): String = list.joinToString("\n") { f ->
    listOf(f.code, f.kind, f.detail ?: "", f.epochDay.toString(), f.title, f.link, f.source)
        .joinToString(FIN_SEP.toString()) { it.replace("\n", " ").replace(FIN_SEP, ' ') }
}

internal fun finDecodeDivs(text: String): List<FinDiv> {
    if (text.isBlank()) return emptyList()
    val out = ArrayList<FinDiv>()
    for (line in text.split("\n")) {
        val p = line.split(FIN_SEP)
        if (p.size < 7) continue
        val day = p[3].toLongOrNull() ?: continue
        out.add(FinDiv(p[0], p[1], p[2].ifEmpty { null }, day, p[4], p[5], p[6]))
    }
    return out
}

internal fun finMergeDivs(a: List<FinDiv>, b: List<FinDiv>): List<FinDiv> =
    (a + b).distinctBy { it.code + "|" + it.epochDay + "|" + it.title }.sortedByDescending { it.epochDay }

/** Dividend declarations found in this year's news headlines (never invented). */
internal fun finDivsFromNews(news: List<NewsItem>, year: Int): List<FinDiv> {
    val out = ArrayList<FinDiv>()
    for (n in news) {
        val f = Parsers.extractDividend(RssItem(n.title, n.link, n.pubMillis, n.source, n.summary)) ?: continue
        if (f.announced.year != year) continue
        out.add(FinDiv(n.code, f.kind, f.detail, f.announced.toEpochDay(), n.title, n.link, n.source))
    }
    return out
}

// =====================================================================================================
//  Small helpers
// =====================================================================================================

/** Parses a number typed with Latin or Bengali digits; commas ignored. */
internal fun finNum(s: String): Double? {
    val sb = StringBuilder()
    for (ch in s.trim()) {
        when {
            ch in '০'..'৯' -> sb.append('0' + (ch - '০'))
            ch == ',' -> {}
            else -> sb.append(ch)
        }
    }
    return sb.toString().toDoubleOrNull()
}

internal fun finSigned(v: Double, sym: String, lang: String, decimals: Int): String =
    (if (v > 0.0) "+" else "") + Fmt.money(v, sym, lang, decimals)

internal fun finSignedPlain(v: Double, lang: String, decimals: Int): String =
    (if (v > 0.0) "+" else "") + Fmt.dec(v, lang, decimals)

internal fun finOpenLink(ctx: android.content.Context, url: String) {
    try {
        if (!url.startsWith("http")) return
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        ctx.toast(pick(com.novaone.app.core.pick("en", "en", "en"), "Could not open the link", "Could not open the link"))
    }
}

private fun finAge(ms: Long, lang: String): String {
    val min = ((System.currentTimeMillis() - ms) / 60_000L).coerceAtLeast(0L)
    return when {
        min < 1L -> pick(lang, "just now", "এইমাত্র")
        min < 60L -> pick(lang, "${min} min ago", "${Fmt.num(lang, min.toString())} মিনিট আগে")
        min < 2880L -> pick(lang, "${min / 60} h ago", "${Fmt.num(lang, (min / 60).toString())} ঘণ্টা আগে")
        else -> pick(lang, "${min / 1440} days ago", "${Fmt.num(lang, (min / 1440).toString())} দিন আগে")
    }
}

private fun finStamp(ms: Long, lang: String): String {
    val dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), DHAKA)
    return Fmt.dayMonth(dt.toLocalDate(), lang) + " · " + Bn.weekday(dt.toLocalDate()) + " · " + Fmt.time(dt.toLocalTime(), lang)
}

@Composable
internal fun FinKv(label: String, value: String, color: Color = Color.Unspecified, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = color
        )
    }
}

@Composable
private fun FinSectionCard(title: String, open: Boolean, onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
        }
        if (open) {
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

// =====================================================================================================
//  Screen
// =====================================================================================================

@Composable
fun FinanceScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.app
    val s = LocalSettings.current
    val lang = s.lang
    val scope = rememberCoroutineScope()
    val dao = remember { app.db.dao() }
    val st = remember { FinState(app, scope) }
    val today = todayBd()
    val year = today.year
    val sinceMillis = remember(today) { today.minusMonths(2).atStartOfDay(DHAKA).toInstant().toEpochMilli() }

    val watchFlow = remember { dao.watch() }
    val portFlow = remember { dao.portfolios() }
    val tradeFlow = remember { dao.trades() }
    val newsFlow = remember(sinceMillis) { dao.news(sinceMillis) }
    val selFlow = remember { ctx.settingsStore.data.map { p -> p[Prefs.SELECTED_PORTFOLIO] ?: -2 } }

    val watch by watchFlow.collectAsStateWithLifecycle(initialValue = emptyList<WatchItem>())
    val portfolios by portFlow.collectAsStateWithLifecycle(initialValue = emptyList<Portfolio>())
    val allTrades by tradeFlow.collectAsStateWithLifecycle(initialValue = emptyList<Trade>())
    val newsAll by newsFlow.collectAsStateWithLifecycle(initialValue = emptyList<NewsItem>())
    val selRaw by selFlow.collectAsStateWithLifecycle(initialValue = -2)

    var holidays by remember { mutableStateOf(emptyList<Holiday>()) }
    var now by remember { mutableStateOf(LocalDateTime.now(DHAKA)) }
    val open = remember { mutableStateMapOf<String, Boolean>() }

    // first use: make sure a default portfolio exists
    LaunchedEffect(Unit) {
        if (dao.portfolioCount() == 0) dao.insertPortfolio(Portfolio(name = pick(lang, "Main", "প্রধান")))
    }
    LaunchedEffect(Unit) {
        holidays = try {
            app.holidays.load().values.flatMap { it.holidays }
        } catch (e: Exception) {
            emptyList()
        }
    }
    // prices: saved copy first, then live
    LaunchedEffect(Unit) {
        st.snap = app.dse.cachedQuotes()
        st.refreshQuotes()
    }
    // auto-refresh every minute while the screen is visible and the market is open (estimate)
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(60_000L)
                val n = LocalDateTime.now(DHAKA)
                now = n
                if (Market.isOpen(n, holidays)) st.refreshQuotes()
            }
        }
    }

    // ---- derived data
    val selPid: Long = when {
        selRaw == -1 -> -1L
        portfolios.any { it.id == selRaw.toLong() } -> selRaw.toLong()
        else -> portfolios.firstOrNull()?.id ?: -1L
    }
    val trades = remember(allTrades, selPid) {
        if (selPid == -1L) allTrades else allTrades.filter { it.portfolioId == selPid }
    }
    val positions = remember(trades) {
        trades.groupBy { it.code }.mapValues { entry ->
            Invest.position(entry.key, entry.value.map { TradeRec(it.side, it.qty, it.price, it.fees, it.commission, it.other, it.epochDay) })
        }
    }
    val held = remember(positions) { positions.values.filter { it.qty > 0 }.sortedBy { it.code } }
    val names = remember(watch) { watch.filter { it.name.isNotBlank() }.associate { it.code to it.name } }
    val codes = remember(held, watch) { (held.map { it.code } + watch.map { it.code }).distinct() }
    val news = remember(newsAll, codes, sinceMillis) { newsAll.filter { it.pubMillis >= sinceMillis && it.code in codes } }
    val derived = remember(newsAll, year) { finDivsFromNews(newsAll, year) }
    LaunchedEffect(derived, year) { st.syncDivs(derived, year) }
    val divs = remember(derived, st.storedDivs, year) {
        finMergeDivs(st.storedDivs, derived).filter { LocalDateOfEpoch(it.epochDay).year == year }
    }

    val d = FinData(
        lang = lang, sym = s.currency, commissionPct = s.commissionPct,
        quotes = st.snap?.quotes ?: emptyMap(),
        watch = watch, portfolios = portfolios, selPid = selPid,
        allTrades = allTrades, trades = trades, positions = positions, held = held,
        codes = codes, names = names, news = news, divs = divs, year = year,
        newsChecked = st.newsRefreshed || news.isNotEmpty()
    )

    // first run: if no news has ever been stored for these companies, fetch it once automatically
    LaunchedEffect(codes) {
        if (!st.autoNewsTried && s.newsOn && codes.isNotEmpty()) {
            st.autoNewsTried = true
            val any = codes.any { dao.newsIds(it).isNotEmpty() }
            if (!any) st.refreshNews(codes, names, true)
        }
    }

    ScrollScreen(
        title = tr("Finance", "ফাইন্যান্স"),
        onBack = null,
        actions = {
            if (st.quoteLoading || st.newsLoading) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
            IconButton(onClick = {
                st.refreshQuotes()
                st.refreshNews(codes, names, s.newsOn)
            }) { Icon(Icons.Filled.Refresh, contentDescription = tr("Refresh", "রিফ্রেশ")) }
        }
    ) {
        FinStatusCard(st, now, holidays, lang)
        FinPortfolioBar(d)
        val order = s.financeOrder.filter { it !in s.financeHidden }
        for (id in order) {
            val isOpen = open[id] ?: true
            FinSectionCard(FinanceSections.title(id, lang), isOpen, { open[id] = !isOpen }) {
                when (id) {
                    "summary" -> FinSummaryBody(d)
                    "watchlist" -> FinWatchBody(d)
                    "holdings" -> FinHoldingsBody(d)
                    "dividends" -> FinDividendsBody(d)
                    "news" -> FinNewsBody(d, st, s.newsOn)
                    "analysis" -> FinAnalysisBody(d)
                    "month" -> FinMonthBody(d, nav)
                    "export" -> FinExportBody(d)
                }
            }
        }
        if (order.isEmpty()) EmptyNote(tr("All Finance sections are hidden. Re-enable them in Customize.", "ফাইন্যান্সের সব অংশ লুকানো আছে। কাস্টমাইজ থেকে আবার চালু করুন।"))
    }
}

/** Local epoch-day → LocalDate (kept private to avoid a long qualified name at call sites). */
private fun LocalDateOfEpoch(day: Long): java.time.LocalDate = java.time.LocalDate.ofEpochDay(day)

// =====================================================================================================
//  Status card
// =====================================================================================================

@Composable
private fun FinStatusCard(st: FinState, now: LocalDateTime, holidays: List<Holiday>, lang: String) {
    val open = Market.isOpen(now, holidays)
    val snap = st.snap
    GlassCard(Modifier.fillMaxWidth(), accent = if (open) NovaColors.green else NovaColors.orange) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.novaone.app.ui.ColorDot(if (open) NovaColors.green else NovaColors.orange)
            Spacer(Modifier.width(8.dp))
            Text(
                if (open) tr("Market open (est.)", "বাজার খোলা (আনুমানিক)") else tr("Market closed (est.)", "বাজার বন্ধ (আনুমানিক)"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(6.dp))
        when {
            snap == null && st.quoteLoading ->
                MutedText(tr("Loading DSE prices…", "ডিএসই-র দাম লোড হচ্ছে…"))
            snap == null && st.quoteFailed -> {
                Text(
                    tr("Could not load DSE prices. Check your internet connection and try again.", "ডিএসই-র দাম আনা যায়নি। ইন্টারনেট সংযোগ দেখে আবার চেষ্টা করুন।"),
                    color = NovaColors.red, style = MaterialTheme.typography.bodyMedium
                )
                TextButton(onClick = { st.refreshQuotes() }) { Text(tr("Retry", "আবার চেষ্টা")) }
            }
            snap == null -> MutedText(tr("No price data yet.", "এখনও কোনো দামের তথ্য নেই।"))
            else -> {
                val stamp = snap.stamp
                MutedText(tr("Prices: dsebd.org", "দামের উৎস: dsebd.org") + (if (stamp != null) " · $stamp" else ""))
                MutedText(
                    tr("Fetched ", "আনা হয়েছে ") + finStamp(snap.fetchedAt, lang) + " (" + finAge(snap.fetchedAt, lang) + ")"
                )
                if (st.quoteFailed) {
                    Text(
                        tr("Offline — showing the last saved prices.", "অফলাইন — সর্বশেষ সংরক্ষিত দাম দেখানো হচ্ছে।"),
                        color = NovaColors.orange, style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        MutedText(
            tr(
                "DSE data may be delayed. Market hours shown are an estimate (Sun–Thu, 10:00–14:30, excluding holidays).",
                "ডিএসই-র তথ্য বিলম্বিত হতে পারে। বাজারের সময় আনুমানিক (রবি–বৃহস্পতি, সকাল ১০:০০–দুপুর ২:৩০, ছুটি বাদে)।"
            )
        )
    }
}

// =====================================================================================================
//  Summary
// =====================================================================================================

@Composable
private fun FinSummaryBody(d: FinData) {
    val lang = d.lang
    val sym = d.sym
    var value = 0.0
    var costPriced = 0.0
    var day = 0.0
    var invested = 0.0
    val missing = ArrayList<String>()
    for (h in d.held) {
        invested += h.totalCost
        val q = d.quote(h.code)
        if (q == null) {
            missing.add(h.code)
            continue
        }
        value += h.qty * q.ltp
        costPriced += h.totalCost
        if (q.ycp > 0.0) day += h.qty * (q.ltp - q.ycp)
    }
    val unreal = value - costPriced
    val pct: Double? = if (costPriced > 0.0) unreal / costPriced * 100.0 else null
    val realized = d.positions.values.sumOf { it.realizedPL }

    if (d.held.isEmpty()) {
        if (d.positions.isEmpty()) {
            EmptyNote(tr("No holdings yet. Add your first purchase in “Portfolio & holdings”.", "এখনও কোনো হোল্ডিং নেই। “পোর্টফোলিও ও হোল্ডিংস” অংশে প্রথম ক্রয় যোগ করুন।"))
        } else {
            MutedText(tr("All shares in this portfolio have been sold.", "এই পোর্টফোলিওর সব শেয়ার বিক্রি হয়ে গেছে।"))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile(
            tr("Total investment", "মোট বিনিয়োগ"), Fmt.money(invested, sym, lang, 2), NovaColors.blue, Modifier.weight(1f),
            sub = tr("incl. fees & commission", "ফি ও কমিশনসহ")
        )
        StatTile(
            tr("Market value", "বর্তমান বাজারমূল্য"),
            if (d.held.isEmpty() || value > 0.0) Fmt.money(value, sym, lang, 2) else "—",
            NovaColors.violet, Modifier.weight(1f)
        )
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile(
            tr("Unrealized profit/loss", "অনির্ধারিত লাভ/ক্ষতি"),
            if (costPriced > 0.0) finSigned(unreal, sym, lang, 2) else "—",
            NovaColors.change(unreal), Modifier.weight(1f),
            sub = if (pct != null) Fmt.pct(pct, lang) else null
        )
        StatTile(
            tr("Today's change", "আজকের পরিবর্তন"),
            if (costPriced > 0.0) finSigned(day, sym, lang, 2) else "—",
            NovaColors.change(day), Modifier.weight(1f)
        )
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile(
            tr("Realized profit/loss", "বাস্তবায়িত লাভ/ক্ষতি"), finSigned(realized, sym, lang, 2),
            NovaColors.change(realized), Modifier.weight(1f),
            sub = tr("after selling charges", "বিক্রয়ের খরচ বাদে")
        )
        StatTile(tr("Companies held", "হোল্ডিং কোম্পানি"), nn(d.held.size), NovaColors.teal, Modifier.weight(1f))
    }
    if (missing.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Text(
            tr(
                "No current price for ${missing.joinToString(", ")} — excluded from market value and profit/loss.",
                "${missing.joinToString(", ")}-এর বর্তমান দাম পাওয়া যায়নি — বাজারমূল্য ও লাভ/ক্ষতির হিসাবে ধরা হয়নি।"
            ),
            color = NovaColors.orange, style = MaterialTheme.typography.bodySmall
        )
    }
    Spacer(Modifier.height(4.dp))
    MutedText(
        tr(
            "Cost = shares × price + fees + brokerage commission + other charges (weighted-average cost).",
            "খরচ = শেয়ার × দাম + ফি + ব্রোকারেজ কমিশন + অন্যান্য চার্জ (ওজনযুক্ত গড় খরচ)।"
        )
    )
}

// =====================================================================================================
//  Watchlist
// =====================================================================================================

@Composable
private fun FinWatchBody(d: FinData) {
    val ctx = LocalContext.current
    val app = ctx.app
    val scope = rememberCoroutineScope()
    val dao = remember { app.db.dao() }
    val lang = d.lang
    var input by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }

    val q = input.trim().uppercase()
    val suggestions = remember(q, d.quotes, d.watch) {
        if (q.isEmpty()) emptyList()
        else d.quotes.keys.filter { it.contains(q) && d.watch.none { w -> w.code == it } }
            .sortedBy { (if (it.startsWith(q)) "0" else "1") + it }.take(8)
    }

    fun add(raw: String) {
        val code = raw.trim().uppercase()
        if (code.isEmpty()) return
        if (d.watch.any { it.code == code }) {
            ctx.toast(pick(lang, "$code is already in your watchlist", "$code ইতিমধ্যে ওয়াচলিস্টে আছে"))
            return
        }
        if (d.quotes.isNotEmpty() && !d.quotes.containsKey(code)) {
            ctx.toast(pick(lang, "$code was not found in the latest DSE price list", "$code ডিএসই-র সর্বশেষ দামের তালিকায় পাওয়া যায়নি"))
            return
        }
        if (d.quotes.isEmpty()) {
            ctx.toast(pick(lang, "Prices not loaded yet — added without checking the code", "দাম এখনও লোড হয়নি — কোড যাচাই ছাড়াই যোগ করা হলো"))
        }
        val sort = (d.watch.maxOfOrNull { it.sort } ?: -1) + 1
        val item = WatchItem(code = code, name = "", sort = sort)
        input = ""
        scope.launch {
            dao.putWatch(item)
            val nm = app.dse.companyName(code)
            if (!nm.isNullOrBlank() && nm.length in 3..80 && !nm.equals(code, ignoreCase = true)) dao.putWatch(item.copy(name = nm))
        }
    }

    fun move(i: Int, delta: Int) {
        val j = i + delta
        if (j < 0 || j >= d.watch.size) return
        val l = d.watch.toMutableList()
        val a = l[i]
        l[i] = l[j]
        l[j] = a
        scope.launch { l.forEachIndexed { idx, w -> dao.putWatch(w.copy(sort = idx)) } }
    }

    NovaField(
        value = input, onChange = { input = it },
        label = tr("Add by DSE trading code (e.g. GP)", "ডিএসই ট্রেডিং কোড দিয়ে যোগ করুন (যেমন GP)"),
        imeAction = androidx.compose.ui.text.input.ImeAction.Done,
        onDone = { add(input) }
    )
    if (suggestions.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in suggestions) Pill(c, false, { add(c) }, color = NovaColors.teal)
        }
    }
    Spacer(Modifier.height(6.dp))
    NovaButton(tr("Add to watchlist", "ওয়াচলিস্টে যোগ করুন"), onClick = { add(input) }, enabled = input.isNotBlank(), tonal = true)
    MutedText(
        tr(
            "Search is by trading code (the DSE price list has no company names). Add as many as you like.",
            "ট্রেডিং কোড দিয়ে খুঁজুন (ডিএসই-র দামের তালিকায় কোম্পানির নাম থাকে না)। যত খুশি যোগ করতে পারবেন।"
        )
    )
    Spacer(Modifier.height(8.dp))

    if (d.watch.isEmpty()) {
        EmptyNote(tr("Your watchlist is empty.", "আপনার ওয়াচলিস্ট খালি।"))
    }
    d.watch.forEachIndexed { index, w ->
        val quote = d.quote(w.code)
        val isOpen = expanded == w.code
        Column(Modifier.fillMaxWidth().clickable { expanded = if (isOpen) null else w.code }.padding(vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(w.code, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (w.name.isNotBlank()) MutedText(w.name)
                }
                if (quote != null) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Fmt.dec(quote.ltp, lang, 2), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        val arrow = if (quote.change > 0.0) "▲" else if (quote.change < 0.0) "▼" else "•"
                        Text(
                            "$arrow ${finSignedPlain(quote.change, lang, 2)} (${if (quote.ycp > 0.0) Fmt.pct(quote.changePct, lang) else "—"})",
                            color = NovaColors.change(quote.change), style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    MutedText(if (d.quotes.isEmpty()) tr("— no price data", "— দামের তথ্য নেই") else tr("— not in today's list", "— আজকের তালিকায় নেই"))
                }
            }
            if (quote != null) {
                MutedText(
                    tr("Prev close ", "আগের ক্লোজ ") + Fmt.dec(quote.ycp, lang, 2) + "  ·  " +
                        tr("High ", "সর্বোচ্চ ") + Fmt.dec(quote.high, lang, 2) + "  ·  " +
                        tr("Low ", "সর্বনিম্ন ") + Fmt.dec(quote.low, lang, 2)
                )
            }
            if (isOpen) {
                Spacer(Modifier.height(8.dp))
                if (quote != null) {
                    FinKv(tr("Last traded price", "সর্বশেষ লেনদেন মূল্য"), Fmt.money(quote.ltp, d.sym, lang))
                    FinKv(tr("Previous close", "আগের ক্লোজিং"), Fmt.money(quote.ycp, d.sym, lang))
                    FinKv(tr("Day high / low", "দিনের সর্বোচ্চ / সর্বনিম্ন"), Fmt.dec(quote.high, lang, 2) + " / " + Fmt.dec(quote.low, lang, 2))
                    FinKv(tr("Volume", "ভলিউম"), Fmt.num(lang, Fmt.group(quote.volume.toString())))
                    FinKv(tr("Trades", "লেনদেন সংখ্যা"), Fmt.num(lang, Fmt.group(quote.trades.toString())))
                    FinKv(tr("Value (mn)", "মূল্য (মিলিয়ন)"), Fmt.dec(quote.valueMn, lang, 2))
                    Spacer(Modifier.height(6.dp))
                }
                Text(
                    tr("Analysis", "বিশ্লেষণ"),
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold
                )
                for (line in finAnalysisText(d, w.code).split("\n")) {
                    Text(line, style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { move(index, -1) }, enabled = index > 0) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = tr("Move up", "উপরে নিন"))
                    }
                    IconButton(onClick = { move(index, 1) }, enabled = index < d.watch.size - 1) {
                        Icon(Icons.Filled.ArrowDownward, contentDescription = tr("Move down", "নিচে নিন"))
                    }
                    IconButton(onClick = { removing = w.code }) {
                        Icon(Icons.Filled.Delete, contentDescription = tr("Remove", "সরান"), tint = NovaColors.red)
                    }
                }
            }
        }
        if (index < d.watch.size - 1) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    }

    val rm = removing
    if (rm != null) {
        ConfirmDialog(
            title = tr("Remove from watchlist?", "ওয়াচলিস্ট থেকে সরাবেন?"),
            message = tr("$rm will be removed from your watchlist. Your portfolio records are not affected.", "$rm ওয়াচলিস্ট থেকে সরানো হবে। আপনার পোর্টফোলিও রেকর্ডে কোনো পরিবর্তন হবে না।"),
            confirmText = tr("Remove", "সরান"),
            onConfirm = {
                scope.launch { dao.delWatch(rm) }
                if (expanded == rm) expanded = null
                removing = null
            },
            onDismiss = { removing = null }
        )
    }
}

// =====================================================================================================
//  Analysis text (shared by the watchlist rows and the Analysis section)
// =====================================================================================================

/** 2–3 line fact-based text for one company (see ShareAnalysis). */
internal fun finAnalysisText(d: FinData, code: String): String {
    val q = d.quote(code)
    val div = d.divs.filter { it.code == code }.maxByOrNull { it.epochDay }
    val fact = if (div != null) DividendFact(div.kind, div.detail, java.time.LocalDate.ofEpochDay(div.epochDay)) else null
    val latest = d.news.filter { it.code == code }.maxByOrNull { it.pubMillis }
    val newsFact = if (latest != null) NewsFact(
        latest.title,
        Instant.ofEpochMilli(latest.pubMillis).atZone(DHAKA).toLocalDate(),
        latest.source
    ) else null
    return ShareAnalysis.build(
        code = code, ltp = q?.ltp, ycp = q?.ycp, high = q?.high, low = q?.low,
        dividend = fact, dividendChecked = d.newsChecked, latestNews = newsFact,
        sym = d.sym, lang = d.lang
    )
}
