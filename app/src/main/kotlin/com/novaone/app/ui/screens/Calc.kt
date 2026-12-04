package com.novaone.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.navigation.NavController
import com.novaone.app.app
import com.novaone.app.core.Calc
import com.novaone.app.core.Fmt
import com.novaone.app.core.pick
import com.novaone.app.ui.*
import kotlinx.coroutines.launch

private val CALC_HISTORY = stringPreferencesKey("calc_history")

private fun calcTry(expr: String): String? {
    if (expr.isBlank()) return null
    return try {
        val v = Calc.eval(expr)
        if (v.isNaN() || v.isInfinite()) null else Calc.format(v)
    } catch (e: Exception) {
        null
    }
}

@Composable
fun CalcScreen(nav: NavController) {
    val ctx = LocalContext.current
    val lang = LocalSettings.current.lang
    val app = ctx.app
    val scope = rememberCoroutineScope()
    var expr by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var history by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(Unit) {
        history = (app.prefs.stringOrNull(CALC_HISTORY) ?: "").split("\n").filter { it.isNotBlank() }
    }

    fun press(k: String) {
        error = null
        when (k) {
            "C" -> expr = ""
            "⌫" -> expr = expr.dropLast(1)
            "%" -> if (expr.isNotEmpty()) expr += "÷100"
            "=" -> {
                if (expr.isBlank()) return
                try {
                    val v = Calc.eval(expr)
                    if (v.isNaN() || v.isInfinite()) {
                        error = pick(lang, "Cannot divide by zero", "শূন্য দিয়ে ভাগ করা যায় না")
                    } else {
                        val r = Calc.format(v)
                        val line = "$expr = $r"
                        history = (listOf(line) + history).take(30)
                        val joined = history.joinToString("\n")
                        scope.launch { app.prefs.put(CALC_HISTORY, joined) }
                        expr = r
                    }
                } catch (e: Exception) {
                    error = pick(lang, "Invalid expression", "ভুল এক্সপ্রেশন")
                }
            }
            else -> if (expr.length < 80) expr += k
        }
    }

    ScrollScreen(title = pick(lang, "Calculator", "ক্যালকুলেটর"), onBack = { nav.popBackStack() }) {
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.green) {
            Text(
                if (expr.isEmpty()) Fmt.num(lang, "0") else Fmt.num(lang, expr), Modifier.fillMaxWidth(),
                fontSize = 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, maxLines = 2
            )
            val live = calcTry(expr)
            Text(
                error ?: (if (live != null && live != expr) "= " + Fmt.num(lang, live) else " "),
                Modifier.fillMaxWidth(), textAlign = TextAlign.End, style = MaterialTheme.typography.titleLarge,
                color = if (error != null) NovaColors.red else NovaColors.green
            )
        }
        val rows = listOf(
            listOf("C", "(", ")", "⌫"), listOf("7", "8", "9", "÷"), listOf("4", "5", "6", "×"),
            listOf("1", "2", "3", "−"), listOf("0", ".", "%", "+")
        )
        for (r in rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (k in r) {
                    val op = k in listOf("÷", "×", "−", "+", "%", "(", ")")
                    NovaButton(
                        if (k.length == 1 && k[0].isDigit()) Fmt.num(lang, k) else k, { press(k) },
                        Modifier.weight(1f).height(60.dp), tonal = !op && k != "C",
                        color = if (k == "C") NovaColors.red else NovaColors.violet
                    )
                }
            }
        }
        NovaButton("=", { press("=") }, Modifier.fillMaxWidth().height(60.dp), color = NovaColors.green)

        if (history.isNotEmpty()) {
            GlassCard(Modifier.fillMaxWidth()) {
                SectionHeader(pick(lang, "History", "ইতিহাস"))
                for (h in history.take(15)) {
                    Text(Fmt.num(lang, h), Modifier.fillMaxWidth().clickable { expr = h.substringAfterLast("= ") }.padding(vertical = 6.dp))
                }
                NovaButton(pick(lang, "Clear history", "ইতিহাস মুছুন"), { history = emptyList(); scope.launch { app.prefs.put(CALC_HISTORY, "") } }, Modifier.fillMaxWidth(), tonal = true)
            }
        }
    }
}
