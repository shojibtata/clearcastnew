package com.novaone.app.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.novaone.app.NovaApp
import com.novaone.app.core.DHAKA
import com.novaone.app.core.Fmt
import com.novaone.app.core.Invest
import com.novaone.app.core.Market
import com.novaone.app.core.TradeRec
import com.novaone.app.core.WxMap
import com.novaone.app.core.pick
import com.novaone.app.data.Prefs
import com.novaone.app.widget.WidgetRenderer
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

object Workers {
    private val NET = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Battery-friendly background refreshes (weather/widget, finance + news, holiday feed). */
    fun ensure(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        wm.enqueueUniquePeriodicWork("weather", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WeatherWorker>(30, TimeUnit.MINUTES).setConstraints(NET).build())
        wm.enqueueUniquePeriodicWork("finance", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<FinanceWorker>(3, TimeUnit.HOURS).setConstraints(NET).build())
        wm.enqueueUniquePeriodicWork("holidays", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<HolidayWorker>(24, TimeUnit.HOURS).setConstraints(NET).build())
    }

    fun weatherNow(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork("weather_now", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<WeatherWorker>().setConstraints(NET).build())
    }
}

class WeatherWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val app = applicationContext as NovaApp
        val s = app.prefs.snapshot()
        return try {
            val wx = app.weather.fetch(s.lat, s.lon, s.placeName)
            WidgetRenderer.updateAll(applicationContext)
            // one severe-weather notice per day, only from actual forecast codes
            val today = LocalDate.now(DHAKA).toString()
            val alerts = WxMap.advisories(wx, s.lang).take(1)
            if (alerts.isNotEmpty() && app.prefs.stringOrNull(Prefs.LAST_WX_NOTE) != today) {
                Notifier.post(applicationContext, s, "weather", pick(s.lang, "Weather notice", "আবহাওয়া সতর্কতা"), alerts[0], 400)
                app.prefs.put(Prefs.LAST_WX_NOTE, today)
            }
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}

class HolidayWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val app = applicationContext as NovaApp
        val s = app.prefs.snapshot()
        if (s.holidayUrl.isEmpty()) return Result.success()
        val y = LocalDate.now(DHAKA).year
        val changed = app.holidays.refreshRemote(s.holidayUrl, listOf(y, y + 1, y + 2))
        if (changed > 0) {
            Notifier.post(applicationContext, s, "holiday", pick(s.lang, "Holiday calendar updated", "সরকারি ছুটির তালিকা হালনাগাদ হয়েছে"),
                pick(s.lang, "A newer official holiday list was downloaded.", "সরকারি ছুটির নতুন তালিকা নামানো হয়েছে।"), 410)
        }
        return Result.success()
    }
}

/** Refreshes share news (and expires news older than two months); posts a post-close portfolio summary once per trading day. */
class FinanceWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val app = applicationContext as NovaApp
        val s = app.prefs.snapshot()
        val dao = app.db.dao()
        return try {
            val twoMonthsAgo = LocalDate.now(DHAKA).minusMonths(2).atStartOfDay(DHAKA).toInstant().toEpochMilli()
            dao.purgeNews(twoMonthsAgo, System.currentTimeMillis())
            val trades = dao.tradesOnce()
            val held = trades.groupBy { it.code }.filter { (_, t) ->
                Invest.position("x", t.map { TradeRec(it.side, it.qty, it.price, it.fees, it.commission, it.other, it.epochDay) }).qty > 0
            }.keys
            val codes = (held + dao.watchOnce().map { it.code }).toSet()
            if (s.newsOn && codes.isNotEmpty()) {
                var added = 0
                for (code in codes.take(25)) {
                    try {
                        val name = dao.watchOnce().firstOrNull { it.code == code }?.name
                        val before = dao.newsIds(code).toSet()
                        val items = app.dse.news(code, name).map { app.dse.toEntity(code, it) }
                        dao.insertNews(items)
                        if (code in held) added += items.count { it.id !in before }
                    } catch (e: Exception) {
                    }
                }
                if (added > 0) {
                    Notifier.post(applicationContext, s, "news", pick(s.lang, "New share news", "শেয়ারের নতুন সংবাদ"),
                        pick(s.lang, "$added new item(s) about shares you hold.", "আপনার শেয়ার সম্পর্কে ${Fmt.num(s.lang, added)}টি নতুন সংবাদ।"), 420)
                }
            }
            // post-close summary
            val now = LocalDateTime.now(DHAKA)
            val holidays = app.holidays.load().values.flatMap { it.holidays }
            val todayKey = now.toLocalDate().toString()
            if (held.isNotEmpty() && Market.isTradingDay(now.toLocalDate(), holidays) &&
                now.toLocalTime().isAfter(LocalTime.of(14, 45)) && app.prefs.stringOrNull(Prefs.LAST_MARKET_NOTE) != todayKey
            ) {
                val snap = app.dse.fetchQuotes()
                var value = 0.0
                var cost = 0.0
                for (code in held) {
                    val h = Invest.position(code, trades.filter { it.code == code }.map { TradeRec(it.side, it.qty, it.price, it.fees, it.commission, it.other, it.epochDay) })
                    val q = snap.quotes[code] ?: continue
                    value += h.qty * q.ltp; cost += h.totalCost
                }
                if (cost > 0) {
                    val pl = value - cost
                    Notifier.post(applicationContext, s, "invest", pick(s.lang, "Market close — your portfolio", "বাজার বন্ধ — আপনার পোর্টফোলিও"),
                        pick(s.lang, "Value ${Fmt.money(value, s.currency, s.lang, 0)} · unrealized ${Fmt.money(pl, s.currency, s.lang, 0)} (all-inclusive cost)",
                            "মূল্য ${Fmt.money(value, s.currency, s.lang, 0)} · অনির্ধারিত লাভ/ক্ষতি ${Fmt.money(pl, s.currency, s.lang, 0)}"), 430)
                    app.prefs.put(Prefs.LAST_MARKET_NOTE, todayKey)
                }
            }
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }
}
