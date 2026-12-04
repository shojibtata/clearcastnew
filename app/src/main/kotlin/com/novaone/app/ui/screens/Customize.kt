package com.novaone.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.novaone.app.app
import com.novaone.app.core.pick
import com.novaone.app.data.Defaults
import com.novaone.app.data.Prefs
import com.novaone.app.ui.*
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun CustomizeScreen(nav: NavController) {
    val ctx = LocalContext.current
    val s = LocalSettings.current
    val lang = s.lang
    val app = ctx.app
    var kind by remember { mutableIntStateOf(0) }
    var resetAsk by remember { mutableStateOf(false) }
    var epoch by remember { mutableIntStateOf(0) }

    fun initialOrder(k: Int): List<String> = when (k) {
        0 -> s.homeOrder
        1 -> s.quick + Features.list.map { it.id }.filter { it !in s.quick }
        2 -> s.toolsOrder
        3 -> s.navOrder
        else -> s.financeOrder
    }
    fun initialVisible(k: Int): Set<String> = when (k) {
        0 -> s.homeOrder.filter { it !in s.homeHidden }.toSet()
        1 -> s.quick.toSet()
        2 -> s.toolsOrder.filter { it !in s.toolsHidden }.toSet()
        3 -> s.navOrder.toSet()
        else -> s.financeOrder.filter { it !in s.financeHidden }.toSet()
    }

    var list by remember(kind, epoch) { mutableStateOf(initialOrder(kind)) }
    var visible by remember(kind, epoch) { mutableStateOf(initialVisible(kind)) }

    fun persist(order: List<String>, vis: Set<String>) {
        val hidden = order.filter { it !in vis }
        app.save {
            when (kind) {
                0 -> { putList(Prefs.HOME_ORDER, order); putList(Prefs.HOME_HIDDEN, hidden) }
                1 -> putList(Prefs.QUICK, order.filter { it in vis })
                2 -> { putList(Prefs.TOOLS_ORDER, order); putList(Prefs.TOOLS_HIDDEN, hidden) }
                3 -> putList(Prefs.NAV_ORDER, order)
                else -> { putList(Prefs.FIN_ORDER, order); putList(Prefs.FIN_HIDDEN, hidden) }
            }
        }
    }

    fun titleOf(id: String): String = when (kind) {
        0 -> HomeCards.title(id, lang)
        3 -> Features.tabs[id]?.title(lang) ?: id
        4 -> FinanceSections.title(id, lang)
        else -> Features.get(id)?.title(lang) ?: id
    }

    val lazy = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(lazy) { from, to ->
        val m = list.toMutableList()
        m.add(to.index, m.removeAt(from.index))
        if (kind == 3 && m.first() != "home") return@rememberReorderableLazyListState
        list = m
        persist(m, visible)
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(pick(lang, "Customize", "কাস্টমাইজ"), { nav.popBackStack() })
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val names = listOf(pick(lang, "Home cards", "হোম কার্ড"), pick(lang, "Quick access", "দ্রুত অ্যাক্সেস"), pick(lang, "Tools", "টুলস"), pick(lang, "Bottom tabs", "নিচের ট্যাব"), pick(lang, "Finance", "ফাইন্যান্স"))
                names.forEachIndexed { i, n -> Pill(n, kind == i, { kind = i }) }
            }
            MutedText(pick(lang, "Drag the handle to reorder. Changes apply instantly.", "সাজাতে হ্যান্ডেল টেনে আনুন। পরিবর্তন সঙ্গে সঙ্গে প্রযোজ্য।"))
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), state = lazy,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(list, key = { it }) { id ->
                ReorderableItem(reorder, key = id) { dragging ->
                    GlassCard(Modifier.fillMaxWidth(), accent = if (dragging) NovaColors.violet else null, padding = 8.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {}, modifier = Modifier.draggableHandle()) {
                                Icon(Icons.Filled.DragHandle, contentDescription = pick(lang, "Drag", "টানুন"))
                            }
                            Text(titleOf(id), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            val locked = kind == 3
                            if (!locked) Switch(checked = id in visible, onCheckedChange = { on ->
                                val v = if (on) visible + id else visible - id
                                visible = v
                                persist(list, v)
                            })
                        }
                    }
                }
            }
            item {
                NovaButton(pick(lang, "Reset to default", "ডিফল্টে ফিরুন"), { resetAsk = true }, Modifier.fillMaxWidth(), tonal = true)
            }
        }
    }

    if (resetAsk) ConfirmDialog(
        pick(lang, "Reset this list?", "এই তালিকা রিসেট করবেন?"), pick(lang, "The order and visibility return to the default.", "ক্রম ও দৃশ্যমানতা ডিফল্টে ফিরবে।"), pick(lang, "Reset", "রিসেট"),
        onConfirm = {
            resetAsk = false
            app.save {
                when (kind) {
                    0 -> remove(Prefs.HOME_ORDER, Prefs.HOME_HIDDEN)
                    1 -> remove(Prefs.QUICK)
                    2 -> remove(Prefs.TOOLS_ORDER, Prefs.TOOLS_HIDDEN)
                    3 -> remove(Prefs.NAV_ORDER)
                    else -> remove(Prefs.FIN_ORDER, Prefs.FIN_HIDDEN)
                }
            }
            list = when (kind) { 0 -> Defaults.HOME; 1 -> Defaults.QUICK + Features.list.map { it.id }.filter { it !in Defaults.QUICK }; 2 -> Defaults.TOOLS; 3 -> Defaults.NAV; else -> Defaults.FINANCE }
            visible = when (kind) { 1 -> Defaults.QUICK.toSet(); else -> list.toSet() }
        },
        onDismiss = { resetAsk = false }
    )
}
