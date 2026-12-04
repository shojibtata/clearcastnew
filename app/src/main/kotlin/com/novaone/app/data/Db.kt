package com.novaone.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "watch_item")
data class WatchItem(
    @PrimaryKey val code: String,
    val name: String = "",
    val sort: Int = 0,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "portfolio")
data class Portfolio(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

@Entity(tableName = "trade", indices = [Index("portfolioId"), Index("code")])
data class Trade(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val portfolioId: Long,
    val code: String,
    val side: String, // BUY | SELL
    val qty: Int,
    val price: Double,
    val fees: Double,
    val commission: Double,
    val other: Double,
    val epochDay: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "news", indices = [Index("code"), Index("pubMillis")])
data class NewsItem(
    @PrimaryKey val id: String,
    val code: String,
    val title: String,
    val link: String,
    val source: String,
    val summary: String,
    val pubMillis: Long,
    val fetchedAt: Long,
    val expiresAt: Long
)

@Entity(tableName = "money_txn", indices = [Index("epochDay")])
data class MoneyTxn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // INCOME | EXPENSE
    val amount: Double,
    val category: String,
    val method: String,
    val note: String = "",
    val epochDay: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "money_cat")
data class MoneyCat(
    @PrimaryKey val name: String,
    val type: String, // INCOME | EXPENSE
    val color: Long,
    val budget: Double = 0.0 // monthly budget (expense categories)
)

@Entity(tableName = "recurring")
data class Recurring(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amount: Double,
    val category: String,
    val method: String,
    val type: String,
    val isBill: Boolean,
    val dayOfMonth: Int,
    val lastAppliedYm: Int = 0, // yyyymm of the last month an entry was auto-created
    val active: Boolean = true
)

@Entity(tableName = "saving")
data class Saving(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val target: Double,
    val saved: Double
)

@Entity(tableName = "event_item")
data class EventItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val kind: String, // BIRTHDAY | ANNIVERSARY | FAMILY | PERSONAL | APPOINTMENT | OTHER
    val epochDay: Long,
    val timeMinutes: Int = -1, // -1 = all-day
    val yearly: Boolean = false,
    val remindMinutes: Int = -1, // -1 none, 0 at time, else minutes before (all-day: 9:00 minus this)
    val note: String = ""
)

@Entity(tableName = "todo")
data class TodoItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val dueEpochDay: Long = -1,
    val dueMinutes: Int = -1,
    val priority: Int = 1, // 0 low, 1 medium, 2 high
    val done: Boolean = false,
    val remind: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "notif")
data class NotifItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val title: String,
    val body: String,
    val time: Long,
    val read: Boolean = false
)

@Entity(tableName = "scan")
data class ScanItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val value: String,
    val format: String,
    val time: Long
)

@Dao
interface NovaDao {
    // watchlist
    @Query("SELECT * FROM watch_item ORDER BY sort, addedAt") fun watch(): Flow<List<WatchItem>>
    @Query("SELECT * FROM watch_item ORDER BY sort, addedAt") suspend fun watchOnce(): List<WatchItem>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putWatch(w: WatchItem)
    @Query("DELETE FROM watch_item WHERE code = :code") suspend fun delWatch(code: String)

    // portfolios & trades
    @Query("SELECT * FROM portfolio ORDER BY id") fun portfolios(): Flow<List<Portfolio>>
    @Query("SELECT COUNT(*) FROM portfolio") suspend fun portfolioCount(): Int
    @Insert suspend fun insertPortfolio(p: Portfolio): Long
    @Query("UPDATE portfolio SET name = :name WHERE id = :id") suspend fun renamePortfolio(id: Long, name: String)
    @Query("DELETE FROM portfolio WHERE id = :id") suspend fun deletePortfolio(id: Long)
    @Query("DELETE FROM trade WHERE portfolioId = :pid") suspend fun deleteTradesOf(pid: Long)
    @Query("SELECT * FROM trade ORDER BY epochDay, id") fun trades(): Flow<List<Trade>>
    @Query("SELECT * FROM trade ORDER BY epochDay, id") suspend fun tradesOnce(): List<Trade>
    @Insert suspend fun insertTrade(t: Trade): Long
    @Query("DELETE FROM trade WHERE id = :id") suspend fun deleteTrade(id: Long)
    @Query("SELECT * FROM trade WHERE portfolioId = :pid AND code = :code ORDER BY createdAt DESC LIMIT 1")
    suspend fun lastTrade(pid: Long, code: String): Trade?

    // news
    @Query("SELECT * FROM news WHERE pubMillis >= :since ORDER BY pubMillis DESC") fun news(since: Long): Flow<List<NewsItem>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertNews(items: List<NewsItem>)
    @Query("DELETE FROM news WHERE pubMillis < :before OR expiresAt < :now") suspend fun purgeNews(before: Long, now: Long)
    @Query("DELETE FROM news WHERE code = :code") suspend fun deleteNewsOf(code: String)
    @Query("SELECT id FROM news WHERE code = :code") suspend fun newsIds(code: String): List<String>

    // money
    @Query("SELECT * FROM money_txn ORDER BY epochDay DESC, id DESC") fun txns(): Flow<List<MoneyTxn>>
    @Query("SELECT * FROM money_txn ORDER BY epochDay DESC, id DESC") suspend fun txnsOnce(): List<MoneyTxn>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putTxn(t: MoneyTxn): Long
    @Query("DELETE FROM money_txn WHERE id = :id") suspend fun deleteTxn(id: Long)
    @Query("SELECT * FROM money_cat ORDER BY type, name") fun cats(): Flow<List<MoneyCat>>
    @Query("SELECT COUNT(*) FROM money_cat") suspend fun catCount(): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putCat(c: MoneyCat)
    @Query("DELETE FROM money_cat WHERE name = :name") suspend fun deleteCat(name: String)
    @Query("SELECT * FROM recurring ORDER BY dayOfMonth") fun recurrings(): Flow<List<Recurring>>
    @Query("SELECT * FROM recurring ORDER BY dayOfMonth") suspend fun recurringsOnce(): List<Recurring>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putRecurring(r: Recurring): Long
    @Query("DELETE FROM recurring WHERE id = :id") suspend fun deleteRecurring(id: Long)
    @Query("SELECT * FROM saving ORDER BY id") fun savings(): Flow<List<Saving>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSaving(s: Saving): Long
    @Query("DELETE FROM saving WHERE id = :id") suspend fun deleteSaving(id: Long)

    // calendar & todo
    @Query("SELECT * FROM event_item ORDER BY epochDay") fun events(): Flow<List<EventItem>>
    @Query("SELECT * FROM event_item ORDER BY epochDay") suspend fun eventsOnce(): List<EventItem>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putEvent(e: EventItem): Long
    @Query("DELETE FROM event_item WHERE id = :id") suspend fun deleteEvent(id: Long)
    @Query("SELECT * FROM todo ORDER BY done, CASE WHEN dueEpochDay < 0 THEN 1 ELSE 0 END, dueEpochDay, priority DESC")
    fun todos(): Flow<List<TodoItem>>
    @Query("SELECT * FROM todo") suspend fun todosOnce(): List<TodoItem>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putTodo(t: TodoItem): Long
    @Query("DELETE FROM todo WHERE id = :id") suspend fun deleteTodo(id: Long)

    // notification history & scans
    @Query("SELECT * FROM notif ORDER BY time DESC LIMIT 300") fun notifs(): Flow<List<NotifItem>>
    @Insert suspend fun insertNotif(n: NotifItem): Long
    @Query("DELETE FROM notif") suspend fun clearNotifs()
    @Query("DELETE FROM notif WHERE id = :id") suspend fun deleteNotif(id: Long)
    @Query("SELECT COUNT(*) FROM notif WHERE read = 0") fun unreadCount(): Flow<Int>
    @Query("UPDATE notif SET read = 1") suspend fun markAllRead()
    @Query("SELECT * FROM scan ORDER BY time DESC LIMIT 100") fun scans(): Flow<List<ScanItem>>
    @Insert suspend fun insertScan(s: ScanItem): Long
    @Query("DELETE FROM scan") suspend fun clearScans()
}

@Database(
    entities = [
        WatchItem::class, Portfolio::class, Trade::class, NewsItem::class, MoneyTxn::class, MoneyCat::class,
        Recurring::class, Saving::class, EventItem::class, TodoItem::class, NotifItem::class, ScanItem::class
    ],
    version = 1,
    exportSchema = true
)
abstract class NovaDb : RoomDatabase() {
    abstract fun dao(): NovaDao

    companion object {
        const val FILE = "nova.db"

        @Volatile
        private var inst: NovaDb? = null

        fun get(ctx: Context): NovaDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, NovaDb::class.java, FILE)
                // Future schema changes must add explicit Migration objects here — user data is never wiped.
                .build().also { inst = it }
        }

        fun closeAndReset() {
            synchronized(this) { inst?.close(); inst = null }
        }
    }
}
