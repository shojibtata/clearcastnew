package com.novaone.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.novaone.app.app
import com.novaone.app.core.Bn
import com.novaone.app.core.DHAKA
import com.novaone.app.core.Fmt
import com.novaone.app.core.Invest
import com.novaone.app.core.MoneyAnalysis
import com.novaone.app.core.Txn
import com.novaone.app.core.pick
import com.novaone.app.core.todayBd
import com.novaone.app.data.MoneyTxn
import com.novaone.app.data.Prefs
import com.novaone.app.data.Portfolio
import com.novaone.app.data.Trade
import com.novaone.app.ui.*
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

// =====================================================================================================
//  helpers (file-local)
// =====================================================================================================

private fun fpStamp(ms: Long, lang: String): String {
    val dt = Instant.ofEpochMilli(ms).atZone(DHAKA)
    return Fmt.dayMonth(dt.toLocalDate(), lang) + " · " + Bn.weekday(dt.toLocalDate()) + " · " + Fmt.time(dt.toLocalTime(), lang)
}

private fun fpDay(epochDay: Long, lang: String): String {
    val d = LocalDate.ofEpochDay(epochDay)
    return Fmt.date(d, lang) + " · " + Bn.weekday(d)
}

private fun fpCsv(s: String): String = "\"" + s.replace("\"", "\"\"") + "\""

private fun fpPlain(v: Double): String = String.format(Locale.US, "%.2f", v)

// =====================================================================================================
//  Portfolio selector
// =====================================================================================================

@Composable
internal fun FinPortfolioBar(d: FinData) {
    val ctx = LocalContext.current
    val app = ctx.app
    val scope = rememberCoroutineScope()
    val dao = remember { app.db.dao() }
    val lang = d.lang
    var dialog by remember { mutableStateOf("") } // add | rename | delete | ""
    var name by remember { mutableStateOf("") }
    val sel: Portfolio? = d.portfolios.firstOrNull { it.id == d.selPid }

    GlassCard(Modifier.fillMaxWidth(), padding = 12.dp) {
        Text(tr("Portfolio", "পোর্টফোলিও"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(tr("All", "সব"), d.selPid == -1L, { app.save { put(Prefs.SELECTED_PORTFOLIO, -1) } }, color = NovaColors.teal)
            for (p in d.portfolios) {
                Pill(p.name, d.selPid == p.id, { app.save { put(Prefs.SELECTED_PORTFOLIO, p.id.toInt()) } })
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NovaButton(tr("New", "নতুন"), { name = ""; dialog = "add" }, tonal = true)
            if (sel != null) NovaButton(tr("Rename", "নাম বদল"), { name = sel.name; dialog = "rename" }, tonal = true)
            if (sel != null && d.portfolios.size > 1) NovaButton(tr("Delete", "মুছুন"), { dialog = "delete" }, tonal = true)
        }
    }

    if (dialog == "add" || dialog == "rename") {
        NovaDialog(
            title = if (dialog == "add") tr("New portfolio", "নতুন পোর্টফোলিও") else tr("Rename portfolio", "পোর্টফোলিওর নাম বদল"),
            onDismiss = { dialog = "" },
            confirmText = tr("Save", "সংরক্ষণ"),
            confirmEnabled = name.isNotBlank(),
            onConfirm = {
                val n = name.trim()
                val mode = dialog
                dialog = ""
                scope.launch {
                    if (mode == "add") {
                        val id = dao.insertPortfolio(Portfolio(name = n))
                        app.prefs.put(Prefs.SELECTED_PORTFOLIO, id.toInt())
                    } else if (sel != null) dao.renamePortfolio(sel.id, n)
                }
            }
        ) { NovaField(name, { name = it }, tr("Portfolio name", "পোর্টফোলিওর নাম")) }
    }
    if (dialog == "delete" && sel != null) {
        val n = d.allTrades.count { it.portfolioId == sel.id }
        ConfirmDialog(
            title = tr("Delete portfolio?", "পোর্টফোলিও মুছবেন?"),
            message = tr("“${sel.name}” and its $n purchase/sale records will be deleted. This cannot be undone.", "“${sel.name}” এবং এর ${Fmt.num(lang, n)}টি ক্রয়/বিক্রয় রেকর্ড মুছে যাবে। এটি ফেরানো যাবে না।"),
            confirmText = tr("Delete", "মুছুন"),
            onConfirm = {
                dialog = ""
                scope.launch {
                    dao.deleteTradesOf(sel.id)
                    dao.deletePortfolio(sel.id)
                    app.prefs.put(Prefs.SELECTED_PORTFOLIO, -1)
                }
            },
            onDismiss = { dialog = "" }
        )
    }
}

// =====================================================================================================
//  Holdings (buy / sell with all-inclusive cost)
// =====================================================================================================

@Composable
internal fun FinHoldingsBody(d: FinData) {
    val ctx = LocalContext.current
    val app = ctx.app
    val scope = rememberCoroutineScope()
    val dao = remember { app.db.dao() }
    val lang = d.lang
    val sym = d.sym

    var form by remember { mutableStateOf(false) }
    var side by remember { mutableStateOf("BUY") }
    var code by remember { mutableStateOf("") }
    var qtyText by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var feesText by remember { mutableStateOf("") }
    var commText by remember { mutableStateOf<String?>(null) }
    var otherText by remember { mutableStateOf("") }
    var day by remember { mutableStateOf(todayBd().toEpochDay()) }
    var expanded by remember { mutableStateOf<String?>(null) }
    var recordsFor by remember { mutableStateOf<String?>(null) }
    var delTrade by remember { mutableStateOf<Trade?>(null) }

    fun openForm(s: String, c: String) {
        side = s; code = c; qtyText = ""; priceText = ""; feesText = ""; commText = null; otherText = ""
        day = todayBd().toEpochDay()
        form = true
    }

    if (d.portfolios.isNotEmpty() && d.selPid == -1L) {
        MutedText(tr("Showing all portfolios together. Pick one portfolio above to add or sell shares.", "সব পোর্টফোলিও একসাথে দেখানো হচ্ছে। শেয়ার কিনতে বা বেচতে উপরে একটি পোর্টফোলিও বাছুন।"))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NovaButton(tr("Add purchase", "ক্রয় যোগ করুন"), { openForm("BUY", "") }, enabled = d.selPid != -1L)
        NovaButton(tr("Record sale", "বিক্রয় লিখুন"), { openForm("SELL", d.held.firstOrNull()?.code ?: "") }, enabled = d.selPid != -1L && d.held.isNotEmpty(), tonal = true)
    }
    Spacer(Modifier.height(8.dp))

    if (d.held.isEmpty()) EmptyNote(tr("No shares held.", "কোনো শেয়ার হাতে নেই।"))
    d.held.forEachIndexed { index, h ->
        val q = d.quote(h.code)
        val unreal = Invest.unrealized(h, q?.ltp)
        val ret = Invest.returnPct(h, q?.ltp)
        val isOpen = expanded == h.code
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(h.code, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    val nm = d.names[h.code]
                    if (!nm.isNullOrBlank()) MutedText(nm)
                    MutedText(nn(h.qty) + tr(" shares", " টি শেয়ার"))
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(if (unreal != null) finSigned(unreal, sym, lang, 2) else "—", color = NovaColors.change(unreal ?: 0.0), fontWeight = FontWeight.Bold)
                    MutedText(if (ret != null) Fmt.pct(ret, lang) else tr("no current price", "বর্তমান দাম নেই"))
                }
            }
            FinKv(tr("Original avg. price / share", "মূল গড় ক্রয়মূল্য / শেয়ার"), Fmt.money(h.avgMarketPrice, sym, lang, 2))
            FinKv(tr("Actual all-inclusive cost / share", "ফি-কমিশনসহ প্রকৃত খরচ / শেয়ার"), Fmt.money(h.avgCost, sym, lang, 2), bold = true)
            if (isOpen) {
                FinKv(tr("Total acquisition cost", "মোট ক্রয় খরচ"), Fmt.money(h.totalCost, sym, lang, 2))
                FinKv(tr("Latest price", "সর্বশেষ দাম"), if (q != null) Fmt.money(q.ltp, sym, lang, 2) else "—")
                FinKv(tr("Market value", "বাজারমূল্য"), if (q != null) Fmt.money(h.qty * q.ltp, sym, lang, 2) else "—")
                val pos = d.positions[h.code]
                if (pos != null && pos.totalSoldQty > 0) {
                    FinKv(tr("Realized profit/loss", "বাস্তবায়িত লাভ/ক্ষতি"), finSigned(pos.realizedPL, sym, lang, 2), NovaColors.change(pos.realizedPL))
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NovaButton(tr("Buy more", "আরও কিনুন"), { openForm("BUY", h.code) }, enabled = d.selPid != -1L, tonal = true)
                    NovaButton(tr("Sell", "বিক্রি"), { openForm("SELL", h.code) }, enabled = d.selPid != -1L, tonal = true)
                    NovaButton(tr("Records", "রেকর্ড"), { recordsFor = h.code }, tonal = true)
                }
            }
            NovaButton(if (isOpen) tr("Hide details", "বিবরণ লুকান") else tr("Details", "বিবরণ"), { expanded = if (isOpen) null else h.code }, tonal = true)
        }
        if (index < d.held.size - 1) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    }

    val sold = d.positions.values.filter { it.qty == 0 && it.totalSoldQty > 0 }
    if (sold.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Text(tr("Fully sold", "সম্পূর্ণ বিক্রি"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        for (p in sold) FinKv(p.code + " · " + tr("realized", "বাস্তবায়িত"), finSigned(p.realizedPL, sym, lang, 2), NovaColors.change(p.realizedPL))
    }
    Spacer(Modifier.height(6.dp))
    MutedText(tr(
        "Share Purchase Value = shares × price. Total Acquisition Cost = purchase value + transaction fees + brokerage commission + other charges. Actual cost/share = total ÷ shares. Sales deduct their charges; realized profit uses weighted-average cost.",
        "শেয়ার ক্রয়মূল্য = শেয়ার × দাম। মোট ক্রয় খরচ = ক্রয়মূল্য + লেনদেন ফি + ব্রোকারেজ কমিশন + অন্যান্য চার্জ। প্রকৃত খরচ/শেয়ার = মোট ÷ শেয়ার। বিক্রয়ে চার্জ বাদ যায়; বাস্তবায়িত লাভ ওজনযুক্ত গড় খরচে হিসাব হয়।"
    ))

    // ---------------------------------------------------------------- add / sell form
    if (form) {
        val qty = qtyText.trim().toIntOrNull() ?: 0
        val price = finNum(priceText) ?: 0.0
        val fees = finNum(feesText) ?: 0.0
        val other = finNum(otherText) ?: 0.0
        val autoComm = qty * price * d.commissionPct / 100.0
        val comm = if (commText != null) (finNum(commText ?: "") ?: 0.0) else autoComm
        val c = code.trim().uppercase()
        val heldQty = d.held.firstOrNull { it.code == c }?.qty ?: 0
        val valid = c.isNotEmpty() && qty > 0 && price > 0.0 && fees >= 0.0 && comm >= 0.0 && other >= 0.0 && d.selPid != -1L
        NovaDialog(
            title = if (side == "BUY") tr("Add purchase", "ক্রয় যোগ করুন") else tr("Record sale", "বিক্রয় লিখুন"),
            onDismiss = { form = false },
            confirmText = tr("Save", "সংরক্ষণ"),
            confirmEnabled = valid,
            onConfirm = {
                if (side == "BUY" && d.quotes.isNotEmpty() && !d.quotes.containsKey(c)) {
                    ctx.toast(pick(lang, "$c was not found in the latest DSE price list", "$c ডিএসই-র সর্বশেষ দামের তালিকায় পাওয়া যায়নি"))
                } else if (side == "SELL" && qty > heldQty) {
                    ctx.toast(pick(lang, "You hold only $heldQty shares of $c in this portfolio", "এই পোর্টফোলিওতে $c-এর মাত্র $heldQty টি শেয়ার আছে"))
                } else {
                    val t = Trade(portfolioId = d.selPid, code = c, side = side, qty = qty, price = price, fees = fees, commission = comm, other = other, epochDay = day)
                    form = false
                    scope.launch { dao.insertTrade(t) }
                }
            }
        ) {
            Segmented(listOf(tr("Buy", "ক্রয়"), tr("Sell", "বিক্রয়")), if (side == "BUY") 0 else 1, { side = if (it == 0) "BUY" else "SELL" })
            NovaField(code, { code = it.uppercase() }, tr("DSE trading code", "ডিএসই ট্রেডিং কোড"))
            NovaField(qtyText, { qtyText = it }, tr("Number of shares", "শেয়ারের সংখ্যা"), keyboard = KeyboardType.Number)
            NovaField(priceText, { priceText = it }, tr("Price per share", "শেয়ার প্রতি দাম"), keyboard = KeyboardType.Decimal)
            DatePickerButton(day, { day = it }, tr("Date", "তারিখ"), Modifier.fillMaxWidth())
            NovaField(feesText, { feesText = it }, tr("Transaction fees", "লেনদেন ফি"), keyboard = KeyboardType.Decimal)
            NovaField(
                commText ?: (if (autoComm > 0.0) fpPlain(autoComm) else ""), { commText = it },
                tr("Brokerage commission (auto ${Fmt.dec(d.commissionPct, lang, 2)}%, editable)", "ব্রোকারেজ কমিশন (স্বয়ংক্রিয় ${Fmt.dec(d.commissionPct, lang, 2)}%, বদলানো যাবে)"),
                keyboard = KeyboardType.Decimal
            )
            NovaField(otherText, { otherText = it }, tr("Other charges", "অন্যান্য চার্জ"), keyboard = KeyboardType.Decimal)
            if (qty > 0 && price > 0.0) {
                HorizontalDivider()
                val pv = Invest.purchaseValue(qty, price)
                if (side == "BUY") {
                    FinKv(tr("Share purchase value", "শেয়ার ক্রয়মূল্য"), Fmt.money(pv, sym, lang, 2))
                    FinKv(tr("Total acquisition cost", "মোট ক্রয় খরচ"), Fmt.money(Invest.acquisitionCost(qty, price, fees, comm, other), sym, lang, 2), bold = true)
                    FinKv(tr("Original price / share", "মূল দাম / শেয়ার"), Fmt.money(price, sym, lang, 2))
                    FinKv(tr("Actual cost / share", "প্রকৃত খরচ / শেয়ার"), Fmt.money(Invest.actualCostPerShare(qty, price, fees, comm, other), sym, lang, 4), bold = true)
                } else {
                    FinKv(tr("Gross sale value", "মোট বিক্রয়মূল্য"), Fmt.money(pv, sym, lang, 2))
                    FinKv(tr("Net sale proceeds", "নিট বিক্রয়লব্ধ অর্থ"), Fmt.money(Invest.netProceeds(qty, price, fees, comm, other), sym, lang, 2), bold = true)
                    if (qty > heldQty) Text(tr("You hold only $heldQty shares of this company.", "এই কোম্পানির মাত্র $heldQty টি শেয়ার আপনার আছে।"), color = NovaColors.red, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    // ---------------------------------------------------------------- records for one company (to correct mistakes)
    val rf = recordsFor
    if (rf != null) {
        val list = d.trades.filter { it.code == rf }.sortedByDescending { it.epochDay * 1_000_000L + it.id }
        NovaDialog(
            title = tr("Records · ", "রেকর্ড · ") + rf,
            onDismiss = { recordsFor = null },
            confirmText = tr("Close", "বন্ধ"),
            onConfirm = { recordsFor = null }
        ) {
            if (list.isEmpty()) MutedText(tr("No records.", "কোনো রেকর্ড নেই।"))
            for (t in list) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text((if (t.side == "BUY") tr("Bought ", "ক্রয় ") else tr("Sold ", "বিক্রয় ")) + nn(t.qty) + " × " + Fmt.dec(t.price, lang, 2), fontWeight = FontWeight.SemiBold)
                        MutedText(fpDay(t.epochDay, lang) + " · " + tr("charges ", "চার্জ ") + Fmt.dec(t.fees + t.commission + t.other, lang, 2))
                    }
                    IconButton(onClick = { delTrade = t }) { Icon(Icons.Filled.Delete, contentDescription = tr("Delete", "মুছুন"), tint = NovaColors.red) }
                }
            }
            MutedText(tr("Use this only to correct a wrong entry.", "ভুল এন্ট্রি ঠিক করতেই শুধু এটি ব্যবহার করুন।"))
        }
    }
    val dt = delTrade
    if (dt != null) {
        ConfirmDialog(
            title = tr("Delete this record?", "রেকর্ডটি মুছবেন?"),
            message = tr("Holdings and profit/loss will be recalculated without it.", "এটি বাদ দিয়ে হোল্ডিং ও লাভ/ক্ষতি নতুন করে হিসাব হবে।"),
            confirmText = tr("Delete", "মুছুন"),
            onConfirm = { delTrade = null; scope.launch { dao.deleteTrade(dt.id) } },
            onDismiss = { delTrade = null }
        )
    }
}

// =====================================================================================================
//  Current-year dividends
// =====================================================================================================

@Composable
internal fun FinDividendsBody(d: FinData) {
    val ctx = LocalContext.current
    val lang = d.lang
    MutedText(tr("Dividends announced in ${d.year} only. Taken from company news headlines; open the source to read the full announcement.",
        "শুধু ${Fmt.num(lang, d.year)} সালে ঘোষিত লভ্যাংশ। কোম্পানির সংবাদ শিরোনাম থেকে নেওয়া; পূর্ণ ঘোষণা পড়তে সোর্স খুলুন।"))
    if (d.codes.isEmpty()) {
        EmptyNote(tr("Add shares to your watchlist or portfolio to see dividend information.", "লভ্যাংশের তথ্য দেখতে ওয়াচলিস্ট বা পোর্টফোলিওতে শেয়ার যোগ করুন।"))
        return
    }
    d.codes.forEachIndexed { index, code ->
        val list = d.divs.filter { it.code == code }.sortedByDescending { it.epochDay }
        val name = d.names[code]
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text(code + (if (!name.isNullOrBlank()) " · $name" else ""), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (list.isEmpty()) {
                if (d.newsChecked) {
                    Text("DIVIDEND NOT ANNOUNCED", color = NovaColors.orange, fontWeight = FontWeight.Bold)
                } else {
                    MutedText(tr("Not checked yet — tap refresh to load this year's announcements.", "এখনও যাচাই হয়নি — এ বছরের ঘোষণা আনতে রিফ্রেশ চাপুন।"))
                }
            }
            for (f in list) {
                FinKv(tr("Type", "ধরন"), f.kind)
                FinKv(tr("Dividend", "লভ্যাংশ"), f.detail ?: tr("see announcement", "ঘোষণা দেখুন"))
                FinKv(tr("Announced", "ঘোষণার তারিখ"), fpDay(f.epochDay, lang))
                FinKv(tr("Record date / payment", "রেকর্ড ডেট / পরিশোধ"), tr("see original announcement", "মূল ঘোষণা দেখুন"))
                FinKv(tr("Source", "সোর্স"), f.source)
                Text(f.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                NovaButton(tr("Open source", "সোর্স খুলুন"), { finOpenLink(ctx, f.link) }, tonal = true)
            }
            val updated = d.news.filter { it.code == code }.maxOfOrNull { it.fetchedAt }
            if (updated != null) MutedText(tr("Last updated: ", "সর্বশেষ হালনাগাদ: ") + fpStamp(updated, lang))
        }
        if (index < d.codes.size - 1) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    }
}

// =====================================================================================================
//  Latest share news
// =====================================================================================================

@Composable
internal fun FinNewsBody(d: FinData, st: FinState, newsOn: Boolean) {
    val ctx = LocalContext.current
    val lang = d.lang
    var filter by remember { mutableStateOf("") }
    val items = remember(d.news, filter) {
        d.news.filter { filter.isEmpty() || it.code == filter }
            .distinctBy { it.title.trim().lowercase() }
            .sortedByDescending { it.pubMillis }
            .take(40)
    }
    if (!newsOn) {
        EmptyNote(tr("Share news is turned off. Turn it on in Settings → Finance.", "শেয়ার সংবাদ বন্ধ আছে। সেটিংস → ফাইন্যান্স থেকে চালু করুন।"))
        return
    }
    if (d.codes.isEmpty()) {
        EmptyNote(tr("Add shares to your watchlist or portfolio to see their news.", "সংবাদ দেখতে ওয়াচলিস্ট বা পোর্টফোলিওতে শেয়ার যোগ করুন।"))
        return
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(tr("All", "সব"), filter.isEmpty(), { filter = "" }, color = NovaColors.teal)
        for (c in d.codes) Pill(c, filter == c, { filter = c }, color = NovaColors.teal)
    }
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NovaButton(tr("Refresh news", "সংবাদ রিফ্রেশ"), { st.refreshNews(d.codes, d.names, newsOn) }, enabled = !st.newsLoading, tonal = true)
        if (st.newsLoading) MutedText(nn(st.newsDone) + " / " + nn(st.newsTotal))
    }
    if (st.newsLoading && st.newsTotal > 0) {
        LinearProgressIndicator(progress = { st.newsDone.toFloat() / st.newsTotal.toFloat() }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
    }
    if (st.newsFailed.isNotEmpty()) {
        Text(tr("Could not load news for: ", "এগুলোর সংবাদ আনা যায়নি: ") + st.newsFailed.joinToString(", "), color = NovaColors.orange, style = MaterialTheme.typography.bodySmall)
    }
    MutedText(tr("Only news from the last two months is kept; older items are removed automatically. Your investment records are not affected.",
        "শুধু গত দুই মাসের সংবাদ রাখা হয়; পুরনো সংবাদ নিজে থেকে সরে যায়। আপনার বিনিয়োগ রেকর্ডে কোনো প্রভাব পড়ে না।"))
    Spacer(Modifier.height(6.dp))
    if (items.isEmpty()) {
        EmptyNote(tr("No news found for these shares in the last two months.", "এই শেয়ারগুলোর জন্য গত দুই মাসে কোনো সংবাদ পাওয়া যায়নি।"))
    }
    items.forEachIndexed { index, n ->
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text(n.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            val nm = d.names[n.code]
            MutedText(n.code + (if (!nm.isNullOrBlank()) " · $nm" else "") + " · " + fpStamp(n.pubMillis, lang))
            if (n.summary.isNotBlank()) Text(n.summary.take(240), style = MaterialTheme.typography.bodySmall)
            MutedText(tr("Source: ", "সোর্স: ") + n.source)
            NovaButton(tr("Open original", "মূল সংবাদ খুলুন"), { finOpenLink(ctx, n.link) }, tonal = true)
        }
        if (index < items.size - 1) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    }
}

// =====================================================================================================
//  Short share analysis
// =====================================================================================================

@Composable
internal fun FinAnalysisBody(d: FinData) {
    if (d.codes.isEmpty()) {
        EmptyNote(tr("Add shares to your watchlist or portfolio to see a short analysis.", "সংক্ষিপ্ত বিশ্লেষণ দেখতে ওয়াচলিস্ট বা পোর্টফোলিওতে শেয়ার যোগ করুন।"))
        return
    }
    MutedText(tr("Each line starting with “Fact” comes from price data or published news; other lines are cautious readings, not predictions.",
        "“তথ্য” দিয়ে শুরু লাইনগুলো দামের তথ্য বা প্রকাশিত সংবাদ থেকে নেওয়া; বাকিগুলো সতর্ক ব্যাখ্যা, ভবিষ্যদ্বাণী নয়।"))
    d.codes.take(25).forEachIndexed { index, code ->
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            val nm = d.names[code]
            Text(code + (if (!nm.isNullOrBlank()) " · $nm" else ""), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            for (line in finAnalysisText(d, code).split("\n")) Text(line, style = MaterialTheme.typography.bodySmall)
        }
        if (index < minOf(d.codes.size, 25) - 1) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    }
}

// =====================================================================================================
//  Last 30 days of recorded money transactions
// =====================================================================================================

@Composable
internal fun FinMonthBody(d: FinData, nav: NavController) {
    val ctx = LocalContext.current
    val dao = remember { ctx.app.db.dao() }
    val lang = d.lang
    val sym = d.sym
    val txns by dao.txns().collectAsStateWithLifecycle(initialValue = emptyList<MoneyTxn>())
    val a = remember(txns) { MoneyAnalysis.last30(txns.map { Txn(it.type, it.amount, it.category, it.epochDay) }, todayBd()) }

    if (a.count == 0) {
        EmptyNote(tr("No transactions recorded in the last 30 days.", "গত ৩০ দিনে কোনো লেনদেন রেকর্ড করা হয়নি।"))
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(tr("Income", "আয়"), Fmt.money(a.income, sym, lang, 0), NovaColors.green, Modifier.weight(1f))
            StatTile(tr("Expenses", "ব্যয়"), Fmt.money(a.expense, sym, lang, 0), NovaColors.red, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(tr("Net cash flow", "নিট নগদ প্রবাহ"), finSigned(a.net, sym, lang, 0), NovaColors.change(a.net), Modifier.weight(1f))
            StatTile(tr("Transactions", "লেনদেন সংখ্যা"), nn(a.count), NovaColors.violet, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        if (a.topCategory != null) FinKv(tr("Largest expense category", "সবচেয়ে বড় ব্যয়ের খাত"), a.topCategory + " (" + Fmt.money(a.topCategoryAmount, sym, lang, 0) + ")")
        if (a.maxExpense > 0.0) FinKv(tr("Highest single expense", "সর্বোচ্চ একক ব্যয়"), Fmt.money(a.maxExpense, sym, lang, 0) + (if (a.maxExpenseCategory != null) " · " + a.maxExpenseCategory else ""))
        val pe = a.prevExpense
        val pi = a.prevIncome
        if (a.hasPrevData && pe != null && pi != null) {
            FinKv(tr("Previous 30 days · expenses", "আগের ৩০ দিন · ব্যয়"), Fmt.money(pe, sym, lang, 0))
            FinKv(tr("Previous 30 days · income", "আগের ৩০ দিন · আয়"), Fmt.money(pi, sym, lang, 0))
        } else {
            MutedText(tr("Not enough earlier data to compare with the previous 30 days.", "আগের ৩০ দিনের সাথে তুলনার মতো যথেষ্ট তথ্য নেই।"))
        }
        Spacer(Modifier.height(6.dp))
        Text(MoneyAnalysis.summary(a, sym, lang), style = MaterialTheme.typography.bodyMedium)
    }
    Spacer(Modifier.height(8.dp))
    NovaButton(tr("Open Money Manager", "মানি ম্যানেজার খুলুন"), { nav.go("money") }, tonal = true)
    MutedText(tr("Based only on transactions you recorded.", "শুধু আপনার রেকর্ড করা লেনদেনের ভিত্তিতে।"))
}

// =====================================================================================================
//  Export
// =====================================================================================================

@Composable
internal fun FinExportBody(d: FinData) {
    val ctx = LocalContext.current
    val lang = d.lang
    var msg by remember { mutableStateOf<String?>(null) }

    fun share(name: String, text: String) {
        try {
            val f = File(ctx.cacheDir, name)
            f.writeText("﻿" + text, Charsets.UTF_8)
            if (!utilShareFile(ctx, f, "text/csv", "NOVA ONE")) msg = pick(lang, "Could not share the file.", "ফাইল শেয়ার করা যায়নি।")
        } catch (e: Exception) {
            msg = pick(lang, "Could not create the file.", "ফাইল তৈরি করা যায়নি।")
        }
    }

    MutedText(tr("CSV files open in Excel and Google Sheets. Amounts use plain numbers.", "CSV ফাইল Excel ও Google Sheets-এ খোলে। অঙ্কগুলো সাধারণ সংখ্যায় থাকে।"))
    NovaButton(tr("Export holdings (CSV)", "হোল্ডিংস এক্সপোর্ট (CSV)"), {
        val sb = StringBuilder()
        sb.append("Code,Company,Shares,Original avg price,All-inclusive cost per share,Total acquisition cost,Latest price,Market value,Unrealized P/L,Return %,Realized P/L\n")
        for (h in d.held) {
            val q = d.quote(h.code)
            val u = Invest.unrealized(h, q?.ltp)
            val r = Invest.returnPct(h, q?.ltp)
            val pos = d.positions[h.code]
            sb.append(listOf(
                fpCsv(h.code), fpCsv(d.names[h.code] ?: ""), h.qty.toString(), fpPlain(h.avgMarketPrice), String.format(Locale.US, "%.4f", h.avgCost), fpPlain(h.totalCost),
                if (q != null) fpPlain(q.ltp) else "", if (q != null) fpPlain(h.qty * q.ltp) else "", if (u != null) fpPlain(u) else "",
                if (r != null) fpPlain(r) else "", fpPlain(pos?.realizedPL ?: 0.0)
            ).joinToString(",")).append('\n')
        }
        share("NOVA-ONE-holdings.csv", sb.toString())
    }, Modifier.fillMaxWidth(), tonal = true)
    Spacer(Modifier.height(6.dp))
    NovaButton(tr("Export investment records (CSV)", "বিনিয়োগ রেকর্ড এক্সপোর্ট (CSV)"), {
        val pname = d.portfolios.associate { it.id to it.name }
        val sb = StringBuilder()
        sb.append("Date,Portfolio,Code,Side,Shares,Price,Fees,Commission,Other charges,Total acquisition cost / Net proceeds\n")
        for (t in d.trades.sortedBy { it.epochDay }) {
            val total = if (t.side == "BUY") Invest.acquisitionCost(t.qty, t.price, t.fees, t.commission, t.other) else Invest.netProceeds(t.qty, t.price, t.fees, t.commission, t.other)
            sb.append(listOf(
                LocalDate.ofEpochDay(t.epochDay).toString(), fpCsv(pname[t.portfolioId] ?: ""), fpCsv(t.code), t.side, t.qty.toString(),
                fpPlain(t.price), fpPlain(t.fees), fpPlain(t.commission), fpPlain(t.other), fpPlain(total)
            ).joinToString(",")).append('\n')
        }
        share("NOVA-ONE-investment-records.csv", sb.toString())
    }, Modifier.fillMaxWidth(), tonal = true)
    Spacer(Modifier.height(6.dp))
    NovaButton(tr("Export ${d.year} dividends (CSV)", "${Fmt.num(lang, d.year)} সালের লভ্যাংশ (CSV)"), {
        val sb = StringBuilder()
        sb.append("Code,Company,Type,Dividend,Announced,Source,Headline,Link\n")
        for (f in d.divs) {
            sb.append(listOf(fpCsv(f.code), fpCsv(d.names[f.code] ?: ""), fpCsv(f.kind), fpCsv(f.detail ?: ""), LocalDate.ofEpochDay(f.epochDay).toString(), fpCsv(f.source), fpCsv(f.title), fpCsv(f.link)).joinToString(",")).append('\n')
        }
        share("NOVA-ONE-dividends-${d.year}.csv", sb.toString())
    }, Modifier.fillMaxWidth(), tonal = true)
    if (msg != null) Text(msg ?: "", color = NovaColors.orange)
    Spacer(Modifier.height(8.dp))
    MutedText(tr("Full backup and restore of all your data (investments, money, calendar and settings) is in Settings → Backup and restore.",
        "আপনার সব তথ্যের (বিনিয়োগ, অর্থ, ক্যালেন্ডার ও সেটিংস) পূর্ণ ব্যাকআপ ও রিস্টোর সেটিংস → ব্যাকআপ ও রিস্টোর-এ আছে।"))
}
