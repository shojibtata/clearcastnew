package com.novaone.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.novaone.app.BackdropInfo
import com.novaone.app.app
import com.novaone.app.core.Holiday
import com.novaone.app.core.Market
import com.novaone.app.core.DHAKA
import com.novaone.app.core.Wx
import com.novaone.app.core.WxMap
import com.novaone.app.core.pick
import com.novaone.app.core.todayBd
import com.novaone.app.data.QuoteSnapshot
import com.novaone.app.ui.LocalSettings
import com.novaone.app.ui.NovaColors
import com.novaone.app.ui.go
import com.novaone.app.ui.goTab
import kotlinx.coroutines.CancellationException
import java.time.LocalDateTime

internal fun homeBackdrop(wx: Wx): BackdropInfo {
    val sky = WxMap.sky(wx.code, wx.visibilityM)
    return BackdropInfo(
        sky = sky,
        night = !wx.isDay,
        twilight = WxMap.twilight(wx.localNow, wx.daily.firstOrNull()),
        intensity = WxMap.intensity(wx.code),
        windKmh = wx.windKmh
    )
}

@Composable
fun HomeScreen(nav: NavController) {
    val ctx = LocalContext.current
    val s = LocalSettings.current
    val lang = s.lang
    val app = ctx.app
    val today = todayBd()

    var wx by remember { mutableStateOf<Wx?>(null) }
    var wxLoading by remember { mutableStateOf(true) }
    var offline by remember { mutableStateOf(false) }
    var quotes by remember { mutableStateOf<QuoteSnapshot?>(null) }
    var holidays by remember { mutableStateOf<List<Holiday>?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }

    val visible = s.homeOrder.filter { it !in s.homeHidden }
    val needQuotes = "watchlist" in visible || "invest" in visible

    LaunchedEffect(Unit) {
        try {
            holidays = app.holidays.load().values.flatMap { it.holidays }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            holidays = emptyList()
        }
    }
    LaunchedEffect(s.lat, s.lon, s.placeName, refreshKey) {
        wxLoading = true
        val c = app.weather.cached()
        if (c != null && c.place == s.placeName) wx = c
        try {
            wx = app.weather.fetch(s.lat, s.lon, s.placeName)
            offline = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            offline = true
        }
        wxLoading = false
    }
    LaunchedEffect(needQuotes, refreshKey) {
        if (needQuotes) {
            quotes = app.dse.cachedQuotes()
            try {
                quotes = app.dse.fetchQuotes()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
            }
        }
    }
    LaunchedEffect(wx) {
        val w = wx
        if (w != null) app.backdrop.value = homeBackdrop(w)
    }

    fun open(route: String) {
        if (route in s.navOrder) nav.goTab(route) else nav.go(route)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "NOVA ONE",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        brush = Brush.horizontalGradient(listOf(NovaColors.violet, NovaColors.cyan, NovaColors.pink))
                    ),
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    pick(lang, "Your World. Your Phone. One App.", "আপনার বিশ্ব। আপনার ফোন। একটি অ্যাপ।"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { refreshKey++ }) { Icon(Icons.Filled.Refresh, contentDescription = pick(lang, "Refresh", "রিফ্রেশ")) }
            IconButton(onClick = { nav.go("search") }) { Icon(Icons.Filled.Search, contentDescription = pick(lang, "Search", "অনুসন্ধান")) }
            IconButton(onClick = { nav.go("notifications") }) { Icon(Icons.Filled.Notifications, contentDescription = pick(lang, "Notifications", "নোটিফিকেশন")) }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val marketOpen = Market.isOpen(LocalDateTime.now(DHAKA), holidays ?: emptyList())
            for (id in visible) {
                when (id) {
                    "date" -> HomeDateCard(today, s)
                    "holidays" -> HomeHolidaysCard(holidays, today, lang) { nav.go("holidays") }
                    "search" -> HomeSearchCard { nav.go("search") }
                    "quick" -> HomeQuickCard(s.quick, lang) { r -> open(r) }
                    "prayer" -> HomePrayerCard(s, lang) { nav.go("islamic") }
                    "sehri" -> HomeSehriCard(s, lang) { nav.go("islamic") }
                    "weather" -> HomeWeatherCard(wx, wxLoading, offline, lang) { open("weather") }
                    "birthdays" -> HomeBirthdaysCard(today, s) { nav.go("calendar") }
                    "watchlist" -> HomeWatchCard(quotes, marketOpen, lang) { open("finance") }
                    "invest" -> HomeInvestCard(quotes, s) { open("finance") }
                    "battery" -> HomeBatteryCard(lang) { nav.go("battery") }
                    "storage" -> HomeStorageCard(lang) { nav.go("storage") }
                    "money" -> HomeMoneyCard(today, s) { nav.go("money") }
                    "activity" -> HomeActivityCard(lang) { nav.go("notifications") }
                }
            }
        }
    }
}
