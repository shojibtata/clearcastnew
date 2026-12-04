package com.novaone.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.novaone.app.core.Calc
import com.novaone.app.core.Fmt
import com.novaone.app.core.Units
import com.novaone.app.core.pick
import com.novaone.app.ui.*

@Composable
fun UnitScreen(nav: NavController) {
    val lang = LocalSettings.current.lang
    var cat by remember { mutableIntStateOf(0) }
    var from by remember { mutableIntStateOf(0) }
    var to by remember { mutableIntStateOf(1) }
    var input by remember { mutableStateOf("1") }
    val c = Units.categories[cat]
    val f = c.units[from.coerceIn(0, c.units.size - 1)]
    val t = c.units[to.coerceIn(0, c.units.size - 1)]
    val v = input.trim().replace(",", "").toDoubleOrNull()

    ScrollScreen(title = pick(lang, "Unit Converter", "একক রূপান্তর"), onBack = { nav.popBackStack() }) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Units.categories.forEachIndexed { i, k -> Pill(pick(lang, k.en, k.bn), cat == i, { cat = i; from = 0; to = 1 }) }
        }
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.cyan) {
            NovaField(input, { input = it }, pick(lang, "Value", "মান"), keyboard = KeyboardType.Decimal)
            MutedText(pick(lang, "From", "থেকে"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                c.units.forEachIndexed { i, u -> Pill(pick(lang, u.en, u.bn), from == i, { from = i }) }
            }
            NovaButton(pick(lang, "Swap", "অদলবদল"), { val x = from; from = to; to = x }, Modifier.fillMaxWidth(), tonal = true)
            MutedText(pick(lang, "To", "এতে"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                c.units.forEachIndexed { i, u -> Pill(pick(lang, u.en, u.bn), to == i, { to = i }, color = NovaColors.teal) }
            }
        }
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.teal) {
            if (v == null) {
                Text(pick(lang, "Enter a number", "একটি সংখ্যা লিখুন"))
            } else {
                Text(Fmt.num(lang, Calc.format(v)) + " " + pick(lang, f.en, f.bn), style = MaterialTheme.typography.bodyLarge)
                Text("= " + Fmt.num(lang, Calc.format(Units.convert(c, f, t, v))) + " " + pick(lang, t.en, t.bn), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = NovaColors.teal)
            }
        }
        if (v != null) GlassCard(Modifier.fillMaxWidth()) {
            SectionHeader(pick(lang, "All units", "সব একক"))
            for (u in c.units) Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(pick(lang, u.en, u.bn), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(Fmt.num(lang, Calc.format(Units.convert(c, f, u, v))), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
