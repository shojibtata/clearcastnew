package com.novaone.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.novaone.app.app
import com.novaone.app.core.Bn
import com.novaone.app.core.Fmt
import com.novaone.app.core.pick
import com.novaone.app.core.todayBd
import com.novaone.app.data.TodoItem
import com.novaone.app.ui.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun TodoScreen(nav: NavController) {
    val ctx = LocalContext.current
    val s = LocalSettings.current
    val lang = s.lang
    val app = ctx.app
    val dao = remember { app.db.dao() }
    val scope = rememberCoroutineScope()
    val all by dao.todos().collectAsStateWithLifecycle(initialValue = emptyList<TodoItem>())
    var filter by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<TodoItem?>(null) }
    var deleting by remember { mutableStateOf<TodoItem?>(null) }
    var clearAsk by remember { mutableStateOf(false) }
    val today = todayBd()
    val list = when (filter) { 0 -> all.filter { !it.done }; 1 -> all.filter { it.done }; else -> all }

    ScrollScreen(
        title = pick(lang, "To-Do", "করণীয় তালিকা"),
        onBack = { nav.popBackStack() },
        fab = { AddFab { editing = TodoItem(title = "") } }
    ) {
        Segmented(listOf(pick(lang, "Active", "চলমান"), pick(lang, "Done", "সম্পন্ন"), pick(lang, "All", "সব")), filter, { filter = it })
        if (list.isEmpty()) GlassCard(Modifier.fillMaxWidth()) { EmptyNote(pick(lang, "No tasks here. Tap + to add one.", "এখানে কোনো কাজ নেই। + চেপে যোগ করুন।")) }
        for (t in list) {
            val overdue = !t.done && t.dueEpochDay >= 0 && t.dueEpochDay < today.toEpochDay()
            val pc = when (t.priority) { 2 -> NovaColors.red; 0 -> NovaColors.teal; else -> NovaColors.orange }
            GlassCard(Modifier.fillMaxWidth(), accent = if (overdue) NovaColors.red else pc, padding = 10.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = t.done, onCheckedChange = { v -> scope.launch { dao.putTodo(t.copy(done = v)); app.reschedule() } })
                    Column(Modifier.weight(1f)) {
                        Text(t.title, fontWeight = FontWeight.SemiBold, textDecoration = if (t.done) TextDecoration.LineThrough else TextDecoration.None)
                        if (t.dueEpochDay >= 0) {
                            val d = LocalDate.ofEpochDay(t.dueEpochDay)
                            Text(
                                Fmt.dateWithWeekday(d, lang) + (if (t.dueMinutes >= 0) " · " + Fmt.time(LocalTime.of(t.dueMinutes / 60, t.dueMinutes % 60), lang) else "") +
                                    (if (t.remind) " 🔔" else "") + (if (overdue) " · " + pick(lang, "overdue", "মেয়াদোত্তীর্ণ") else ""),
                                style = MaterialTheme.typography.bodySmall, color = if (overdue) NovaColors.red else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { editing = t }) { Icon(Icons.Filled.Edit, contentDescription = pick(lang, "Edit", "সম্পাদনা")) }
                    IconButton(onClick = { deleting = t }) { Icon(Icons.Filled.Delete, contentDescription = pick(lang, "Delete", "মুছুন")) }
                }
            }
        }
        if (all.any { it.done }) NovaButton(pick(lang, "Clear completed", "সম্পন্নগুলো মুছুন"), { clearAsk = true }, Modifier.fillMaxWidth(), tonal = true)
    }

    val ed = editing
    if (ed != null) {
        var title by remember(ed) { mutableStateOf(ed.title) }
        var prio by remember(ed) { mutableIntStateOf(ed.priority) }
        var hasDue by remember(ed) { mutableStateOf(ed.dueEpochDay >= 0) }
        var due by remember(ed) { mutableLongStateOf(if (ed.dueEpochDay >= 0) ed.dueEpochDay else today.toEpochDay()) }
        var time by remember(ed) { mutableIntStateOf(ed.dueMinutes) }
        var remind by remember(ed) { mutableStateOf(ed.remind) }
        NovaDialog(
            title = if (ed.id == 0L) pick(lang, "New task", "নতুন কাজ") else pick(lang, "Edit task", "কাজ সম্পাদনা"),
            onDismiss = { editing = null },
            confirmText = pick(lang, "Save", "সংরক্ষণ"),
            confirmEnabled = title.isNotBlank(),
            onConfirm = {
                val item = ed.copy(title = title.trim(), priority = prio, dueEpochDay = if (hasDue) due else -1L, dueMinutes = if (hasDue) time else -1, remind = hasDue && remind)
                editing = null
                scope.launch { dao.putTodo(item); app.reschedule() }
            }
        ) {
            NovaField(title, { title = it }, pick(lang, "Task", "কাজ"))
            MutedText(pick(lang, "Priority", "অগ্রাধিকার"))
            Segmented(listOf(pick(lang, "Low", "কম"), pick(lang, "Medium", "মাঝারি"), pick(lang, "High", "বেশি")), prio, { prio = it })
            SwitchRow(pick(lang, "Due date", "শেষ তারিখ"), hasDue, { hasDue = it })
            if (hasDue) {
                DatePickerButton(due, { due = it }, pick(lang, "Date", "তারিখ"), Modifier.fillMaxWidth())
                TimePickerButton(time, { time = it }, pick(lang, "Time (optional)", "সময় (ঐচ্ছিক)"), Modifier.fillMaxWidth())
                SwitchRow(pick(lang, "Remind me", "আমাকে মনে করিয়ে দিন"), remind, { remind = it })
            }
        }
    }
    val del = deleting
    if (del != null) ConfirmDialog(pick(lang, "Delete task?", "কাজটি মুছবেন?"), del.title, pick(lang, "Delete", "মুছুন"),
        onConfirm = { deleting = null; scope.launch { dao.deleteTodo(del.id); app.reschedule() } }, onDismiss = { deleting = null })
    if (clearAsk) ConfirmDialog(pick(lang, "Clear completed tasks?", "সম্পন্ন কাজ মুছবেন?"), pick(lang, "All completed tasks will be deleted.", "সব সম্পন্ন কাজ মুছে যাবে।"), pick(lang, "Clear", "মুছুন"),
        onConfirm = { clearAsk = false; scope.launch { all.filter { it.done }.forEach { dao.deleteTodo(it.id) }; app.reschedule() } }, onDismiss = { clearAsk = false })
}
