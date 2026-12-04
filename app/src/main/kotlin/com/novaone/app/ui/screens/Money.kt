package com.novaone.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.novaone.app.app
import com.novaone.app.core.Bn
import com.novaone.app.core.Fmt
import com.novaone.app.core.pick
import com.novaone.app.core.todayBd
import com.novaone.app.data.MoneyCat
import com.novaone.app.data.MoneyTxn
import com.novaone.app.data.Recurring
import com.novaone.app.data.Saving
import com.novaone.app.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

private val CAT_COLORS = listOf(0xFF7B5CFFL, 0xFF18C7F2L, 0xFFFF5C93L, 0xFFFF9F43L, 0xFF22C58BL, 0xFFFFC53DL, 0xFF3D8BFFL, 0xFF14B8A6L)
private val METHODS = listOf("Cash", "bKash", "Nagad", "Card", "Bank")

private fun moneyNum(s: String): Double? = s.trim().replace(",", "").toDoubleOrNull()?.takeIf { it > 0.0 && it < 1.0e12 }

private fun csvCell(s: String): String = "\"" + s.replace("\"", "\"\"") + "\""

@Composable
fun MoneyScreen(nav: NavController) {
    val ctx = LocalContext.current
    val s = LocalSettings.current
    val lang = s.lang
    val cur = s.currency
    val app = ctx.app
    val dao = remember { app.db.dao() }
    val scope = rememberCoroutineScope()
    val txns by dao.txns().collectAsStateWithLifecycle(initialValue = emptyList<MoneyTxn>())
    val cats by dao.cats().collectAsStateWithLifecycle(initialValue = emptyList<MoneyCat>())
    val recs by dao.recurrings().collectAsStateWithLifecycle(initialValue = emptyList<Recurring>())
    val savings by dao.savings().collectAsStateWithLifecycle(initialValue = emptyList<Saving>())

    var tab by remember { mutableIntStateOf(0) }
    var month by remember { mutableStateOf(YearMonth.from(todayBd())) }
    var editTxn by remember { mutableStateOf<MoneyTxn?>(null) }
    var delTxn by remember { mutableStateOf<MoneyTxn?>(null) }
    var editRec by remember { mutableStateOf<Recurring?>(null) }
    var delRec by remember { mutableStateOf<Recurring?>(null) }
    var editSav by remember { mutableStateOf<Saving?>(null) }
    var delSav by remember { mutableStateOf<Saving?>(null) }
    var newCat by remember { mutableStateOf("") }
    var newCatType by remember { mutableIntStateOf(0) }
    var delCat by remember { mutableStateOf<MoneyCat?>(null) }

    LaunchedEffect(Unit) {
        if (dao.catCount() == 0) {
            val ex = if (lang == "bn") listOf("খাবার", "যাতায়াত", "বিল", "কেনাকাটা", "স্বাস্থ্য", "শিক্ষা", "ভাড়া", "অন্যান্য")
            else listOf("Food", "Transport", "Bills", "Shopping", "Health", "Education", "Rent", "Other")
            val inc = if (lang == "bn") listOf("বেতন", "ব্যবসা", "অন্যান্য আয়") else listOf("Salary", "Business", "Other income")
            ex.forEachIndexed { i, n -> dao.putCat(MoneyCat(n, "EXPENSE", CAT_COLORS[i % CAT_COLORS.size])) }
            inc.forEachIndexed { i, n -> dao.putCat(MoneyCat(n, "INCOME", CAT_COLORS[(i + 3) % CAT_COLORS.size])) }
        }
    }

    val from = month.atDay(1).toEpochDay()
    val to = month.atEndOfMonth().toEpochDay()
    val mt = txns.filter { it.epochDay in from..to }
    val income = mt.filter { it.type == "INCOME" }.sumOf { it.amount }
    val expense = mt.filter { it.type == "EXPENSE" }.sumOf { it.amount }
    fun money(v: Double) = Fmt.money(v, cur, lang, 0)

    ScrollScreen(
        title = pick(lang, "Money Manager", "অর্থ ব্যবস্থাপনা"),
        onBack = { nav.popBackStack() },
        fab = {
            AddFab {
                when (tab) {
                    2 -> editRec = Recurring(title = "", amount = 0.0, category = "", method = "Cash", type = "EXPENSE", isBill = true, dayOfMonth = 1)
                    3 -> editSav = Saving(name = "", target = 0.0, saved = 0.0)
                    else -> editTxn = MoneyTxn(type = "EXPENSE", amount = 0.0, category = cats.firstOrNull { it.type == "EXPENSE" }?.name ?: "", method = "Cash", epochDay = todayBd().toEpochDay())
                }
            }
        }
    ) {
        Segmented(
            listOf(pick(lang, "Overview", "সারসংক্ষেপ"), pick(lang, "Entries", "এন্ট্রি"), pick(lang, "Bills", "বিল"), pick(lang, "Savings", "সঞ্চয়"), pick(lang, "Types", "ধরন")),
            tab, { tab = it }
        )
        if (tab <= 1) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NovaButton("‹", { month = month.minusMonths(1) }, tonal = true)
                Text(Fmt.month(lang, month.monthValue) + " " + Fmt.num(lang, month.year), Modifier.weight(1f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                NovaButton("›", { month = month.plusMonths(1) }, tonal = true)
            }
        }
        when (tab) {
            0 -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(pick(lang, "Income", "আয়"), money(income), NovaColors.up, Modifier.weight(1f))
                    StatTile(pick(lang, "Expense", "ব্যয়"), money(expense), NovaColors.down, Modifier.weight(1f))
                    StatTile(pick(lang, "Balance", "ব্যালেন্স"), money(income - expense), NovaColors.blue, Modifier.weight(1f))
                }
                val byCat = mt.filter { it.type == "EXPENSE" }.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }.entries.sortedByDescending { it.value }
                GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.pink) {
                    SectionHeader(pick(lang, "Spending by category", "খাতভিত্তিক ব্যয়"))
                    if (byCat.isEmpty()) EmptyNote(pick(lang, "No expenses this month.", "এ মাসে কোনো ব্যয় নেই।"))
                    byCat.forEachIndexed { i, e ->
                        val budget = cats.firstOrNull { it.name == e.key }?.budget ?: 0.0
                        Row { Text(e.key, Modifier.weight(1f)); Text(money(e.value), fontWeight = FontWeight.Bold) }
                        Meter((if (expense > 0) e.value / expense else 0.0).toFloat(), NovaColors.palette[i % NovaColors.palette.size])
                        if (budget > 0) MutedText(pick(lang, "Budget ", "বাজেট ") + money(budget) + if (e.value > budget) pick(lang, " — over budget", " — বাজেট ছাড়িয়েছে") else "")
                        Spacer(Modifier.height(4.dp))
                    }
                }
                val weeks = DoubleArray(5)
                for (t in mt.filter { it.type == "EXPENSE" }) weeks[((LocalDate.ofEpochDay(t.epochDay).dayOfMonth - 1) / 7).coerceAtMost(4)] += t.amount
                GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) {
                    SectionHeader(pick(lang, "Weekly spending", "সাপ্তাহিক ব্যয়"))
                    BarChart(weeks.toList(), (1..5).map { pick(lang, "W$it", "সপ্তাহ ${Bn.digits(it)}") }, NovaColors.orange)
                }
                NovaButton(pick(lang, "Export this month (CSV)", "এ মাসের এক্সপোর্ট (CSV)"), {
                    scope.launch {
                        val f = withContext(Dispatchers.IO) {
                            val file = File(ctx.cacheDir, "money-" + month.toString() + ".csv")
                            val sb = StringBuilder("﻿")
                            sb.append("Date,Weekday,Type,Category,Method,Amount,Note\n")
                            for (t in mt.sortedBy { it.epochDay }) {
                                val d = LocalDate.ofEpochDay(t.epochDay)
                                sb.append(d.toString()).append(',').append(Bn.weekday(d)).append(',').append(t.type).append(',').append(csvCell(t.category)).append(',').append(t.method).append(',').append(t.amount).append(',').append(csvCell(t.note)).append('\n')
                            }
                            file.writeText(sb.toString(), Charsets.UTF_8)
                            file
                        }
                        if (!utilShareFile(ctx, f, "text/csv", "CSV")) ctx.toast(pick(lang, "Could not share the file.", "ফাইল শেয়ার করা যায়নি।"))
                    }
                }, Modifier.fillMaxWidth(), tonal = true, icon = Icons.Filled.Share)
            }
            1 -> {
                if (mt.isEmpty()) GlassCard(Modifier.fillMaxWidth()) { EmptyNote(pick(lang, "No entries this month. Tap + to add.", "এ মাসে কোনো এন্ট্রি নেই। + চেপে যোগ করুন।")) }
                for (t in mt) {
                    val d = LocalDate.ofEpochDay(t.epochDay)
                    val inc = t.type == "INCOME"
                    GlassCard(Modifier.fillMaxWidth(), accent = if (inc) NovaColors.up else NovaColors.down, padding = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t.category.ifBlank { "—" }, fontWeight = FontWeight.SemiBold)
                                MutedText(Fmt.dayMonth(d, lang) + " " + Bn.weekday(d) + " · " + t.method + if (t.note.isNotBlank()) " · " + t.note else "")
                            }
                            Text((if (inc) "+" else "−") + money(t.amount), fontWeight = FontWeight.Bold, color = if (inc) NovaColors.up else NovaColors.down)
                            IconButton(onClick = { editTxn = t }) { Icon(Icons.Filled.Edit, contentDescription = pick(lang, "Edit", "সম্পাদনা")) }
                            IconButton(onClick = { delTxn = t }) { Icon(Icons.Filled.Delete, contentDescription = pick(lang, "Delete", "মুছুন")) }
                        }
                    }
                }
            }
            2 -> {
                MutedText(pick(lang, "Bills remind you before the due day. Other recurring items add an entry automatically each month.", "বিল নির্ধারিত দিনের আগে মনে করিয়ে দেয়। অন্য পুনরাবৃত্ত আইটেম প্রতি মাসে নিজে এন্ট্রি যোগ করে।"))
                if (recs.isEmpty()) GlassCard(Modifier.fillMaxWidth()) { EmptyNote(pick(lang, "No recurring items.", "কোনো পুনরাবৃত্ত আইটেম নেই।")) }
                for (r in recs) GlassCard(Modifier.fillMaxWidth(), accent = if (r.isBill) NovaColors.orange else NovaColors.blue, padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.title + if (!r.active) " (" + pick(lang, "paused", "বন্ধ") + ")" else "", fontWeight = FontWeight.SemiBold)
                            MutedText((if (r.isBill) pick(lang, "Bill", "বিল") else pick(lang, "Recurring", "পুনরাবৃত্ত")) + " · " + pick(lang, "day ", "প্রতি মাসের ") + Fmt.num(lang, r.dayOfMonth) + " · " + money(r.amount))
                        }
                        IconButton(onClick = { editRec = r }) { Icon(Icons.Filled.Edit, contentDescription = pick(lang, "Edit", "সম্পাদনা")) }
                        IconButton(onClick = { delRec = r }) { Icon(Icons.Filled.Delete, contentDescription = pick(lang, "Delete", "মুছুন")) }
                    }
                }
            }
            3 -> {
                if (savings.isEmpty()) GlassCard(Modifier.fillMaxWidth()) { EmptyNote(pick(lang, "No savings pots yet.", "এখনো কোনো সঞ্চয় নেই।")) }
                for (v in savings) GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.green, padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(v.name, fontWeight = FontWeight.SemiBold)
                            MutedText(money(v.saved) + " / " + money(v.target))
                        }
                        IconButton(onClick = { editSav = v }) { Icon(Icons.Filled.Edit, contentDescription = pick(lang, "Edit", "সম্পাদনা")) }
                        IconButton(onClick = { delSav = v }) { Icon(Icons.Filled.Delete, contentDescription = pick(lang, "Delete", "মুছুন")) }
                    }
                    Meter((if (v.target > 0) v.saved / v.target else 0.0).toFloat(), NovaColors.green)
                }
            }
            else -> {
                GlassCard(Modifier.fillMaxWidth()) {
                    SectionHeader(pick(lang, "Categories", "খাত"))
                    for (c in cats) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text((if (c.type == "INCOME") "＋ " else "− ") + c.name + if (c.budget > 0) " · " + pick(lang, "budget ", "বাজেট ") + money(c.budget) else "", Modifier.weight(1f))
                        IconButton(onClick = { delCat = c }) { Icon(Icons.Filled.Delete, contentDescription = pick(lang, "Delete", "মুছুন")) }
                    }
                    NovaField(newCat, { newCat = it }, pick(lang, "New category", "নতুন খাত"))
                    Segmented(listOf(pick(lang, "Expense", "ব্যয়"), pick(lang, "Income", "আয়")), newCatType, { newCatType = it })
                    NovaButton(pick(lang, "Add category", "খাত যোগ করুন"), {
                        val n = newCat.trim()
                        if (n.isNotEmpty()) scope.launch { dao.putCat(MoneyCat(n, if (newCatType == 0) "EXPENSE" else "INCOME", 0xFF7B5CFFL)); newCat = "" }
                    }, Modifier.fillMaxWidth(), enabled = newCat.isNotBlank())
                }
            }
        }
    }

    // ---- dialogs
    val et = editTxn
    if (et != null) {
        var type by remember(et) { mutableStateOf(et.type) }
        var amount by remember(et) { mutableStateOf(if (et.amount > 0) et.amount.toString().removeSuffix(".0") else "") }
        var cat by remember(et) { mutableStateOf(et.category) }
        var method by remember(et) { mutableStateOf(et.method) }
        var note by remember(et) { mutableStateOf(et.note) }
        var day by remember(et) { mutableLongStateOf(et.epochDay) }
        NovaDialog(
            title = if (et.id == 0L) pick(lang, "New entry", "নতুন এন্ট্রি") else pick(lang, "Edit entry", "এন্ট্রি সম্পাদনা"),
            onDismiss = { editTxn = null },
            confirmText = pick(lang, "Save", "সংরক্ষণ"),
            confirmEnabled = moneyNum(amount) != null,
            onConfirm = {
                val v = moneyNum(amount) ?: 0.0
                editTxn = null
                scope.launch { dao.putTxn(et.copy(type = type, amount = v, category = cat, method = method, note = note.trim(), epochDay = day)) }
            }
        ) {
            Segmented(listOf(pick(lang, "Expense", "ব্যয়"), pick(lang, "Income", "আয়")), if (type == "EXPENSE") 0 else 1, { i -> type = if (i == 0) "EXPENSE" else "INCOME"; cat = cats.firstOrNull { it.type == type }?.name ?: "" })
            NovaField(amount, { amount = it }, pick(lang, "Amount", "পরিমাণ") + " ($cur)", keyboard = KeyboardType.Decimal)
            MutedText(pick(lang, "Category", "খাত"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in cats.filter { it.type == type }) Pill(c.name, cat == c.name, { cat = c.name })
            }
            MutedText(pick(lang, "Paid with", "পরিশোধ মাধ্যম"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (m in METHODS) Pill(m, method == m, { method = m })
            }
            DatePickerButton(day, { day = it }, pick(lang, "Date", "তারিখ"), Modifier.fillMaxWidth())
            NovaField(note, { note = it }, pick(lang, "Note (optional)", "নোট (ঐচ্ছিক)"))
        }
    }
    val dt = delTxn
    if (dt != null) ConfirmDialog(pick(lang, "Delete entry?", "এন্ট্রি মুছবেন?"), money(dt.amount) + " · " + dt.category, pick(lang, "Delete", "মুছুন"),
        onConfirm = { delTxn = null; scope.launch { dao.deleteTxn(dt.id) } }, onDismiss = { delTxn = null })

    val er = editRec
    if (er != null) {
        var title by remember(er) { mutableStateOf(er.title) }
        var amount by remember(er) { mutableStateOf(if (er.amount > 0) er.amount.toString().removeSuffix(".0") else "") }
        var dom by remember(er) { mutableIntStateOf(er.dayOfMonth) }
        var bill by remember(er) { mutableStateOf(er.isBill) }
        var type by remember(er) { mutableStateOf(er.type) }
        var active by remember(er) { mutableStateOf(er.active) }
        var cat by remember(er) { mutableStateOf(er.category) }
        NovaDialog(
            title = pick(lang, "Recurring item / bill", "পুনরাবৃত্ত আইটেম / বিল"),
            onDismiss = { editRec = null },
            confirmText = pick(lang, "Save", "সংরক্ষণ"),
            confirmEnabled = title.isNotBlank() && moneyNum(amount) != null,
            onConfirm = {
                val v = moneyNum(amount) ?: 0.0
                editRec = null
                scope.launch { dao.putRecurring(er.copy(title = title.trim(), amount = v, dayOfMonth = dom, isBill = bill, type = if (bill) "EXPENSE" else type, active = active, category = cat)); app.reschedule() }
            }
        ) {
            NovaField(title, { title = it }, pick(lang, "Title", "শিরোনাম"))
            NovaField(amount, { amount = it }, pick(lang, "Amount", "পরিমাণ") + " ($cur)", keyboard = KeyboardType.Decimal)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(pick(lang, "Day of month: ", "মাসের তারিখ: ") + Fmt.num(lang, dom), Modifier.weight(1f))
                NovaButton("−", { if (dom > 1) dom-- }, tonal = true)
                Spacer(Modifier.width(6.dp))
                NovaButton("+", { if (dom < 31) dom++ }, tonal = true)
            }
            SwitchRow(pick(lang, "This is a bill (remind me)", "এটি বিল (মনে করিয়ে দিন)"), bill, { bill = it })
            if (!bill) Segmented(listOf(pick(lang, "Expense", "ব্যয়"), pick(lang, "Income", "আয়")), if (type == "EXPENSE") 0 else 1, { i -> type = if (i == 0) "EXPENSE" else "INCOME" })
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in cats.filter { it.type == (if (bill) "EXPENSE" else type) }) Pill(c.name, cat == c.name, { cat = c.name })
            }
            SwitchRow(pick(lang, "Active", "সক্রিয়"), active, { active = it })
        }
    }
    val dr = delRec
    if (dr != null) ConfirmDialog(pick(lang, "Delete this item?", "আইটেমটি মুছবেন?"), dr.title, pick(lang, "Delete", "মুছুন"),
        onConfirm = { delRec = null; scope.launch { dao.deleteRecurring(dr.id); app.reschedule() } }, onDismiss = { delRec = null })

    val es = editSav
    if (es != null) {
        var name by remember(es) { mutableStateOf(es.name) }
        var target by remember(es) { mutableStateOf(if (es.target > 0) es.target.toString().removeSuffix(".0") else "") }
        var saved by remember(es) { mutableStateOf(if (es.saved > 0) es.saved.toString().removeSuffix(".0") else "") }
        NovaDialog(
            title = pick(lang, "Savings", "সঞ্চয়"),
            onDismiss = { editSav = null },
            confirmText = pick(lang, "Save", "সংরক্ষণ"),
            confirmEnabled = name.isNotBlank() && moneyNum(target) != null,
            onConfirm = {
                val t = moneyNum(target) ?: 0.0
                val sv = saved.trim().replace(",", "").toDoubleOrNull() ?: 0.0
                editSav = null
                scope.launch { dao.putSaving(es.copy(name = name.trim(), target = t, saved = sv.coerceAtLeast(0.0))) }
            }
        ) {
            NovaField(name, { name = it }, pick(lang, "Name", "নাম"))
            NovaField(target, { target = it }, pick(lang, "Target amount", "লক্ষ্যমাত্রা") + " ($cur)", keyboard = KeyboardType.Decimal)
            NovaField(saved, { saved = it }, pick(lang, "Saved so far", "এ পর্যন্ত জমা") + " ($cur)", keyboard = KeyboardType.Decimal)
        }
    }
    val ds = delSav
    if (ds != null) ConfirmDialog(pick(lang, "Delete savings?", "সঞ্চয় মুছবেন?"), ds.name, pick(lang, "Delete", "মুছুন"),
        onConfirm = { delSav = null; scope.launch { dao.deleteSaving(ds.id) } }, onDismiss = { delSav = null })
    val dc = delCat
    if (dc != null) ConfirmDialog(pick(lang, "Delete category?", "খাত মুছবেন?"), pick(lang, "Existing entries keep their category name.", "আগের এন্ট্রিতে খাতের নাম থেকে যাবে।"), pick(lang, "Delete", "মুছুন"),
        onConfirm = { delCat = null; scope.launch { dao.deleteCat(dc.name) } }, onDismiss = { delCat = null })
}
