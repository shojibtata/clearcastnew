package com.novaone.app

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import com.novaone.app.ui.NovaRoot
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : FragmentActivity() {
    private val routeFlow = MutableStateFlow<String?>(null)
    private var unlocked by mutableStateOf(false)
    private var stoppedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        routeFlow.value = intent?.getStringExtra("route")
        setContent {
            NovaRoot(
                activity = this,
                routeFlow = routeFlow,
                unlocked = unlocked,
                onUnlocked = { unlocked = true }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("route")?.let { routeFlow.value = it }
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        // Re-lock (when the biometric lock is enabled) only after the app was away for over a minute,
        // so camera / permission / file pickers launched from inside the app don't trigger it.
        if (stoppedAt != 0L && SystemClock.elapsedRealtime() - stoppedAt > 60_000L) unlocked = false
    }
}
