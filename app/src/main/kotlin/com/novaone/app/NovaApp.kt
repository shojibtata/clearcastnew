package com.novaone.app

import android.app.Application
import android.content.Context
import com.novaone.app.core.Sky
import com.novaone.app.data.DseRepo
import com.novaone.app.data.HolidayRepo
import com.novaone.app.data.NovaDb
import com.novaone.app.data.Prefs
import com.novaone.app.data.WeatherRepo
import com.novaone.app.notify.Notifier
import com.novaone.app.notify.Scheduler
import com.novaone.app.notify.Workers
import com.novaone.app.widget.WidgetRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** What the full-screen animated weather backdrop should show (null = plain aurora background). */
data class BackdropInfo(
    val sky: Sky,
    val night: Boolean,
    val twilight: Float,
    val intensity: Float,
    val windKmh: Double
)

class NovaApp : Application() {
    /** App-lifetime scope for work that must outlive a screen (saving settings, rescheduling alarms). */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val db: NovaDb get() = NovaDb.get(this)
    val prefs: Prefs by lazy { Prefs(this) }
    val holidays: HolidayRepo by lazy { HolidayRepo(this) }
    val weather: WeatherRepo by lazy { WeatherRepo(this) }
    val dse: DseRepo by lazy { DseRepo(this) }

    /** Set by the Home / Weather screens while visible; drawn full-screen behind the whole app by the root. */
    val backdrop = MutableStateFlow<BackdropInfo?>(null)

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            try {
                val s = prefs.snapshot()
                Notifier.ensureChannels(this@NovaApp, s)
                Workers.ensure(this@NovaApp)
                Scheduler.rescheduleAll(this@NovaApp)
            } catch (e: Exception) {
            }
        }
    }

    /** Fire-and-forget settings write that survives leaving the screen. */
    fun save(block: suspend Prefs.() -> Unit) {
        scope.launch {
            try {
                prefs.block()
            } catch (e: Exception) {
            }
        }
    }

    /** Re-arm prayer/reminder alarms and redraw widgets after settings or data changed. */
    fun reschedule() {
        scope.launch {
            try {
                Scheduler.rescheduleAll(this@NovaApp)
                WidgetRenderer.updateAll(this@NovaApp)
            } catch (e: Exception) {
            }
        }
    }
}

val Context.app: NovaApp get() = applicationContext as NovaApp
