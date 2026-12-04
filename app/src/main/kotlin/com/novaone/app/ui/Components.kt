package com.novaone.app.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaone.app.core.Fmt
import com.novaone.app.core.pick
import java.time.LocalDate
import java.time.LocalTime

// ------------------------------------------------------------------ language helpers

/** Bilingual text for the current app language. */
@Composable
fun tr(en: String, bn: String): String = pick(LocalLang.current, en, bn)

/** Number/text with Bengali digits when the app language is Bengali. */
@Composable
fun nn(i: Int): String = Fmt.num(LocalLang.current, i)

@Composable
fun nn(s: String): String = Fmt.num(LocalLang.current, s)

fun Context.toast(msg: String) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

// ------------------------------------------------------------------ layout

@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back", "পেছনে")) }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        actions()
    }
}

/** Standard scrolling screen: header + padded column of cards. [fab] floats at the bottom-end. */
@Composable
fun ScrollScreen(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    fab: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(title, onBack, actions)
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
        if (fab != null) {
            Box(Modifier.align(Alignment.BottomEnd).padding(16.dp)) { fab() }
        }
    }
}

@Composable
fun AddFab(onClick: () -> Unit) {
    FloatingActionButton(onClick = onClick, containerColor = NovaColors.violet, contentColor = Color.White) {
        Icon(Icons.Filled.Add, contentDescription = tr("Add", "যোগ করুন"))
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, trailing: (@Composable RowScope.() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) trailing()
    }
}

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

@Composable
fun EmptyNote(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

// ------------------------------------------------------------------ controls

@Composable
fun NovaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tonal: Boolean = false,
    enabled: Boolean = true,
    color: Color = NovaColors.violet
) {
    val content: @Composable RowScope.() -> Unit = {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
        }
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (tonal) {
        FilledTonalButton(onClick = onClick, modifier = modifier, enabled = enabled, content = content)
    } else {
        Button(
            onClick = onClick, modifier = modifier, enabled = enabled,
            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
            content = content
        )
    }
}

@Composable
fun NovaField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    readOnly: Boolean = false,
    imeAction: ImeAction = ImeAction.Default,
    onDone: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        modifier = modifier,
        singleLine = singleLine,
        readOnly = readOnly,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }, onSearch = { onDone?.invoke() }, onGo = { onDone?.invoke() }),
        trailingIcon = trailing,
        shape = RoundedCornerShape(16.dp)
    )
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, sub: String? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) MutedText(sub)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Selectable pill (filter chip look) with an optional accent colour. */
@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = NovaColors.violet) {
    val shape = RoundedCornerShape(50)
    val bg = if (selected) color else color.copy(alpha = 0.14f)
    val fg = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
    Box(
        modifier.clip(shape).background(bg).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Row of pills used as a segmented selector. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, o ->
            Pill(o, i == selected, { onSelect(i) }, Modifier.weight(1f))
        }
    }
}

@Composable
fun StatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier, sub: String? = null) {
    GlassCard(modifier, accent = color, padding = 12.dp) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub != null) MutedText(sub)
    }
}

@Composable
fun ColorDot(color: Color, size: Dp = 12.dp) {
    Box(Modifier.width(size).height(size).clip(CircleShape).background(color))
}

/** Thin progress bar (0..1). */
@Composable
fun Meter(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val f = fraction.coerceIn(0f, 1f)
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color.copy(alpha = 0.18f), Offset.Zero, size, r)
        if (f > 0f) drawRoundRect(color, Offset.Zero, Size(size.width * f, size.height), r)
    }
}

/** Simple vertical bar chart: [values] with matching [labels]. */
@Composable
fun BarChart(values: List<Double>, labels: List<String>, color: Color, modifier: Modifier = Modifier, height: Dp = 120.dp) {
    val max = (values.maxOrNull() ?: 0.0).coerceAtLeast(0.0001)
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val n = values.size.coerceAtLeast(1)
            val slot = size.width / n
            val bw = slot * 0.56f
            values.forEachIndexed { i, v ->
                val h = (v / max).toFloat().coerceIn(0f, 1f) * size.height
                drawRoundRect(
                    color = color,
                    topLeft = Offset(i * slot + (slot - bw) / 2f, size.height - h),
                    size = Size(bw, h.coerceAtLeast(2f)),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            labels.forEach {
                Text(it, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

// ------------------------------------------------------------------ dialogs & pickers

@Composable
fun NovaDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String? = null,
    confirmEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        },
        confirmButton = { TextButton(onClick = onConfirm, enabled = confirmEnabled) { Text(confirmText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissText ?: tr("Cancel", "বাতিল")) } }
    )
}

@Composable
fun ConfirmDialog(title: String, message: String, confirmText: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "বাতিল")) } }
    )
}

/** Button that shows a date (with Bengali weekday) and opens a date picker. [epochDay] is a local epoch day. */
@Composable
fun DatePickerButton(epochDay: Long, onPick: (Long) -> Unit, label: String, modifier: Modifier = Modifier) {
    val lang = LocalLang.current
    var open by remember { mutableStateOf(false) }
    val d = LocalDate.ofEpochDay(epochDay)
    OutlinedButton(onClick = { open = true }, modifier = modifier) {
        Text("$label: ${Fmt.dateWithWeekday(d, lang)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (open) {
        val st = rememberDatePickerState(initialSelectedDateMillis = epochDay * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { onPick(Math.floorDiv(it, 86_400_000L)) }
                    open = false
                }) { Text(pick(lang, "OK", "ঠিক আছে")) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(pick(lang, "Cancel", "বাতিল")) } }
        ) { DatePicker(state = st) }
    }
}

/** Button that shows a time of day (minutes since midnight; negative = not set) and opens a time picker. */
@Composable
fun TimePickerButton(minutes: Int, onPick: (Int) -> Unit, label: String, modifier: Modifier = Modifier) {
    val lang = LocalLang.current
    var open by remember { mutableStateOf(false) }
    val shown = if (minutes < 0) pick(lang, "Not set", "নির্ধারিত নয়") else Fmt.time(LocalTime.of((minutes / 60) % 24, minutes % 60), lang)
    OutlinedButton(onClick = { open = true }, modifier = modifier) {
        Text("$label: $shown", maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (open) {
        val m = if (minutes < 0) 9 * 60 else minutes
        val st = rememberTimePickerState(initialHour = (m / 60) % 24, initialMinute = m % 60, is24Hour = false)
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = { onPick(st.hour * 60 + st.minute); open = false }) { Text(pick(lang, "OK", "ঠিক আছে")) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(pick(lang, "Cancel", "বাতিল")) } },
            text = { TimePicker(state = st) }
        )
    }
}

/** Big headline number used on dashboard cards. */
@Composable
fun BigText(text: String, color: Color = MaterialTheme.colorScheme.onSurface, size: Int = 30) {
    Text(text, fontSize = size.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
}
