package com.novaone.app.ui

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.novaone.app.app
import com.novaone.app.core.pick
import com.novaone.app.data.Settings
import com.novaone.app.ui.screens.BarcodeScanScreen
import com.novaone.app.ui.screens.BatteryScreen
import com.novaone.app.ui.screens.CalcScreen
import com.novaone.app.ui.screens.CalendarScreen
import com.novaone.app.ui.screens.CompassScreen
import com.novaone.app.ui.screens.CustomizeScreen
import com.novaone.app.ui.screens.DocScanScreen
import com.novaone.app.ui.screens.FilesScreen
import com.novaone.app.ui.screens.FinanceScreen
import com.novaone.app.ui.screens.FlashScreen
import com.novaone.app.ui.screens.HolidaysScreen
import com.novaone.app.ui.screens.HomeScreen
import com.novaone.app.ui.screens.IslamicScreen
import com.novaone.app.ui.screens.MoneyScreen
import com.novaone.app.ui.screens.NotificationsScreen
import com.novaone.app.ui.screens.OnboardingScreen
import com.novaone.app.ui.screens.QrGenScreen
import com.novaone.app.ui.screens.QrScanScreen
import com.novaone.app.ui.screens.SearchScreen
import com.novaone.app.ui.screens.SettingsScreen
import com.novaone.app.ui.screens.SpeedScreen
import com.novaone.app.ui.screens.StopwatchScreen
import com.novaone.app.ui.screens.StorageScreen
import com.novaone.app.ui.screens.TimerScreen
import com.novaone.app.ui.screens.TodoScreen
import com.novaone.app.ui.screens.ToolsScreen
import com.novaone.app.ui.screens.UnitScreen
import com.novaone.app.ui.screens.VoiceScreen
import com.novaone.app.ui.screens.WeatherBackground
import com.novaone.app.ui.screens.WeatherScreen
import com.novaone.app.ui.screens.WorldClockScreen
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
fun NovaRoot(
    activity: FragmentActivity,
    routeFlow: MutableStateFlow<String?>,
    unlocked: Boolean,
    onUnlocked: () -> Unit
) {
    val app = LocalContext.current.app
    val loaded: Settings? by app.prefs.flow.collectAsStateWithLifecycle(initialValue = null)
    val s = loaded
    if (s == null) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0B0A24)))
        return
    }
    NovaTheme(s) {
        val backdrop by app.backdrop.collectAsStateWithLifecycle()
        AuroraBackground {
            val info = backdrop
            if (info != null && s.onboarded) {
                WeatherBackground(info, s.anim, Modifier.fillMaxSize())
            }
            when {
                !s.onboarded -> OnboardingScreen()
                s.biometric && !unlocked -> LockScreen(activity, onUnlocked)
                else -> MainShell(s, routeFlow)
            }
        }
    }
}

@Composable
private fun MainShell(s: Settings, routeFlow: MutableStateFlow<String?>) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val tabs = s.navOrder
    val showBar = route != null && route in tabs
    val pending by routeFlow.collectAsStateWithLifecycle()

    LaunchedEffect(pending) {
        val r = pending
        if (r != null) {
            routeFlow.value = null
            if (r in tabs) nav.goTab(r) else if (r != "home") nav.go(r)
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            if (showBar) NovaBottomBar(tabs, route, s.lang) { nav.goTab(it) }
        }
    ) { pad ->
        NavHost(navController = nav, startDestination = "home", modifier = Modifier.padding(pad)) {
            composable("home") { HomeScreen(nav) }
            composable("finance") { FinanceScreen(nav) }
            composable("weather") { WeatherScreen(nav) }
            composable("tools") { ToolsScreen(nav) }
            composable("settings") { SettingsScreen(nav) }
            composable("search") { SearchScreen(nav) }
            composable("qr") { QrScanScreen(nav) }
            composable("barcode") { BarcodeScanScreen(nav) }
            composable("qrgen") { QrGenScreen(nav) }
            composable("docscan") { DocScanScreen(nav) }
            composable("calc") { CalcScreen(nav) }
            composable("unit") { UnitScreen(nav) }
            composable("calendar") { CalendarScreen(nav) }
            composable("files") { FilesScreen(nav) }
            composable("speed") { SpeedScreen(nav) }
            composable("compass") { CompassScreen(nav) }
            composable("flash") { FlashScreen(nav) }
            composable("battery") { BatteryScreen(nav) }
            composable("storage") { StorageScreen(nav) }
            composable("money") { MoneyScreen(nav) }
            composable("voice") { VoiceScreen(nav) }
            composable("worldclock") { WorldClockScreen(nav) }
            composable("stopwatch") { StopwatchScreen(nav) }
            composable("timer") { TimerScreen(nav) }
            composable("islamic") { IslamicScreen(nav) }
            composable("todo") { TodoScreen(nav) }
            composable("holidays") { HolidaysScreen(nav) }
            composable("notifications") { NotificationsScreen(nav) }
            composable("customize") { CustomizeScreen(nav) }
        }
    }
}

@Composable
private fun NovaBottomBar(tabs: List<String>, current: String?, lang: String, onSelect: (String) -> Unit) {
    val dark = LocalDark.current
    NavigationBar(
        containerColor = if (dark) Color(0xD90E1030) else Color(0xE6FFFFFF),
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        for (id in tabs) {
            val f = Features.tabs[id] ?: continue
            NavigationBarItem(
                selected = current == id,
                onClick = { onSelect(id) },
                icon = { Icon(f.icon, contentDescription = null) },
                label = { Text(pick(lang, f.en, f.bn), maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(indicatorColor = NovaColors.violet.copy(alpha = 0.28f))
            )
        }
    }
}

@Composable
private fun LockScreen(activity: FragmentActivity, onUnlocked: () -> Unit) {
    val lang = LocalLang.current
    val auth = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun prompt() {
        val bm = BiometricManager.from(activity)
        if (bm.canAuthenticate(auth) != BiometricManager.BIOMETRIC_SUCCESS) {
            // no screen lock / biometrics enrolled: never lock the user out of their own app
            onUnlocked()
            return
        }
        val bp = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onUnlocked()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("NOVA ONE")
            .setSubtitle(pick(lang, "Unlock to continue", "চালিয়ে যেতে আনলক করুন"))
            .setAllowedAuthenticators(auth)
            .build()
        bp.authenticate(info)
    }

    LaunchedEffect(Unit) { prompt() }

    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = NovaColors.violet, modifier = Modifier.height(56.dp))
        Spacer(Modifier.height(16.dp))
        Text("NOVA ONE", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(24.dp))
        NovaButton(pick(lang, "Unlock", "আনলক করুন"), onClick = { prompt() })
    }
}
