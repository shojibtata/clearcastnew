package com.novaone.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.novaone.app.core.pick
import com.novaone.app.ui.*

@Composable
fun ToolsScreen(nav: NavController) {
    val s = LocalSettings.current
    val lang = s.lang
    var q by remember { mutableStateOf("") }
    val key = q.trim()
    val items = s.toolsOrder.filter { it !in s.toolsHidden }.mapNotNull { Features.get(it) }
        .filter { key.isEmpty() || it.en.contains(key, ignoreCase = true) || it.bn.contains(key) }

    ScrollScreen(
        title = pick(lang, "Tools", "টুলস"),
        onBack = null,
        actions = {
            IconButton(onClick = { nav.go("customize") }) {
                Icon(Icons.Filled.Tune, contentDescription = pick(lang, "Customize", "কাস্টমাইজ"))
            }
        }
    ) {
        NovaField(q, { q = it }, pick(lang, "Search tools", "টুলস খুঁজুন"))
        if (items.isEmpty()) EmptyNote(pick(lang, "No tool matches.", "কোনো টুল মেলেনি।"))
        for (row in items.chunked(3)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (f in row) {
                    GlassCard(Modifier.weight(1f), onClick = { nav.go(f.route) }, accent = f.color, padding = 10.dp) {
                        Box(
                            Modifier.align(Alignment.CenterHorizontally).size(52.dp).clip(RoundedCornerShape(18.dp))
                                .background(f.color.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(f.icon, contentDescription = null, tint = f.color, modifier = Modifier.size(30.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            f.title(lang),
                            Modifier.fillMaxWidth().heightIn(min = 40.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                for (k in row.size until 3) Spacer(Modifier.weight(1f))
            }
        }
    }
}
