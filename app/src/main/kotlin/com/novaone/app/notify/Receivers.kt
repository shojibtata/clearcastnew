package com.novaone.app.notify

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.novaone.app.NovaApp
import com.novaone.app.core.DHAKA
import com.novaone.app.core.pick
import com.novaone.app.data.MoneyTxn
import com.novaone.app.data.Planner
import com.novaone.app.widget.WidgetRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class NovaReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Notifier.ACTION_STOP) {
            context.getSystemService(NotificationManager::class.java)?.cancel(intent.getIntExtra("id", -1))
            return
        }
        val pending = goAsync()
        val app = context.applicationContext as NovaApp
        CoroutineScope(Dispatchers.Default).launch {
            try {
                when (action) {
                    Scheduler.ACT_PRAYER -> {
                        val at = intent.getLongExtra("at", 0L)
                        // ignore very stale deliveries (e.g. device was off) so old prayers are not announced
                        if (at == 0L || System.currentTimeMillis() - at < 10 * 60 * 1000L) {
                            Scheduler.postPrayer(context, intent.getStringExtra("kind") ?: "")
                        }
                    }
                    Scheduler.ACT_REMIND -> {
                        val s = app.prefs.snapshot()
                        val now = System.currentTimeMillis()
                        for (d in Scheduler.dueReminders(context, now - 3 * 60 * 1000L, now + 60 * 1000L, s.lang)) {
                            Notifier.post(context, s, d.category, d.title, d.body, d.id)
                        }
                    }
                    Scheduler.ACT_DIGEST -> {
                        applyRecurring(context)
                        Scheduler.postDigest(context)
                    }
                    Scheduler.ACT_MIDNIGHT -> {
                        applyRecurring(context)
                        WidgetRenderer.updateAll(context)
                    }
                    Scheduler.ACT_TIMER -> {
                        val s = app.prefs.snapshot()
                        Notifier.post(context, s, "reminder", pick(s.lang, "Timer finished", "টাইমার শেষ হয়েছে"),
                            pick(s.lang, "Your countdown has ended.", "আপনার কাউন্টডাউন শেষ হয়েছে।"), 6000, forceSound = true)
                    }
                    // boot, time-zone change, clock change, app update: re-arm everything
                    else -> {
                        Workers.ensure(context)
                    }
                }
                if (action != Scheduler.ACT_TIMER) Scheduler.rescheduleAll(context)
            } catch (e: Exception) {
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** Creates this month's entries for recurring (non-bill) expenses/income whose day has arrived. */
        suspend fun applyRecurring(ctx: Context) {
            val dao = (ctx.applicationContext as NovaApp).db.dao()
            val today = LocalDate.now(DHAKA)
            val ym = today.year * 100 + today.monthValue
            for (r in dao.recurringsOnce()) {
                if (!r.active || r.isBill || r.lastAppliedYm >= ym) continue
                val due = Planner.safeDate(today.year, today.monthValue, minOf(r.dayOfMonth, today.lengthOfMonth()))
                if (due.isAfter(today)) continue
                dao.putTxn(MoneyTxn(type = r.type, amount = r.amount, category = r.category, method = r.method,
                    note = r.title, epochDay = due.toEpochDay()))
                dao.putRecurring(r.copy(lastAppliedYm = ym))
            }
        }
    }
}
