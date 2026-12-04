package com.novaone.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.novaone.app.app
import com.novaone.app.core.pick
import com.novaone.app.data.Prefs
import com.novaone.app.ui.*

@Composable
fun OnboardingScreen() {
    val ctx = LocalContext.current
    val s = LocalSettings.current
    val lang = s.lang
    val app = ctx.app
    var page by remember { mutableIntStateOf(0) }
    var place by remember { mutableStateOf(false) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val last = 3

    fun finish() { app.save { put(Prefs.ONBOARDED, true) }; app.reschedule() }

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
            Spacer(Modifier.height(24.dp))
            Text(
                "NOVA ONE",
                style = MaterialTheme.typography.displaySmall.copy(brush = Brush.horizontalGradient(listOf(NovaColors.violet, NovaColors.cyan, NovaColors.pink))),
                fontWeight = FontWeight.ExtraBold
            )
            Text(pick(lang, "Your World. Your Phone. One App.", "আপনার বিশ্ব। আপনার ফোন। একটি অ্যাপ।"), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(24.dp))
            when (page) {
                0 -> GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.violet) {
                    Text(pick(lang, "Welcome", "স্বাগতম"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(pick(lang, "Weather, prayer times, holidays, shares, money, calendar and handy tools — all in one place, built for Bangladesh. Your data stays on this phone.", "আবহাওয়া, নামাজের সময়, সরকারি ছুটি, শেয়ার, অর্থ, ক্যালেন্ডার ও দরকারি টুলস — সব এক জায়গায়, বাংলাদেশের জন্য তৈরি। আপনার তথ্য এই ফোনেই থাকে।"))
                }
                1 -> GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.cyan) {
                    Text(pick(lang, "Language & theme", "ভাষা ও থিম"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Segmented(listOf("বাংলা", "English"), if (lang == "bn") 0 else 1, { i -> app.save { put(Prefs.LANG, if (i == 0) "bn" else "en") } })
                    val themes = listOf("system", "light", "dark")
                    Segmented(
                        listOf(pick(lang, "System", "সিস্টেম"), pick(lang, "Light", "হালকা"), pick(lang, "Dark", "গাঢ়")),
                        themes.indexOf(s.theme).coerceAtLeast(0), { i -> app.save { put(Prefs.THEME, themes[i]) } }
                    )
                }
                2 -> GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.teal) {
                    Text(pick(lang, "Your location", "আপনার অবস্থান"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(pick(lang, "Used for weather and prayer times. Current: ", "আবহাওয়া ও নামাজের সময়ের জন্য। বর্তমান: ") + s.placeName)
                    NovaButton(pick(lang, "Choose location", "অবস্থান বাছাই করুন"), { place = true }, Modifier.fillMaxWidth())
                    MutedText(pick(lang, "You can skip this and keep Dhaka.", "এটি বাদ দিয়ে ঢাকা রাখতে পারেন।"))
                }
                else -> GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) {
                    Text(pick(lang, "Notifications", "নোটিফিকেশন"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(pick(lang, "Allow notifications for prayer times, reminders, bills and weather notices. Other permissions are asked only when a feature needs them.", "নামাজের সময়, রিমাইন্ডার, বিল ও আবহাওয়া নোটিশের জন্য নোটিফিকেশন অনুমতি দিন। অন্য অনুমতি শুধু দরকারের সময় চাওয়া হবে।"))
                    NovaButton(pick(lang, "Allow notifications", "নোটিফিকেশন অনুমতি দিন"), {
                        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }, Modifier.fillMaxWidth(), color = NovaColors.orange)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (page > 0) TextButton(onClick = { page-- }) { Text(pick(lang, "Back", "পেছনে")) }
            Spacer(Modifier.weight(1f))
            Text(com.novaone.app.core.Fmt.num(lang, "${page + 1}/${last + 1}"), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.weight(1f))
            if (page < last) {
                TextButton(onClick = { finish() }) { Text(pick(lang, "Skip", "বাদ")) }
                NovaButton(pick(lang, "Next", "পরবর্তী"), { page++ })
            } else {
                NovaButton(pick(lang, "Start", "শুরু করুন"), { finish() })
            }
        }
    }
    if (place) PlaceDialog(lang, { place = false }) { name, lat, lon, gps ->
        place = false
        app.save { put(Prefs.PLACE, name); put(Prefs.LAT, lat); put(Prefs.LON, lon); put(Prefs.USE_GPS, gps) }
    }
}
