package com.novaone.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.novaone.app.core.pick

data class Feature(
    val id: String,
    val route: String,
    val en: String,
    val bn: String,
    val icon: ImageVector,
    val color: Color
) {
    fun title(lang: String): String = pick(lang, en, bn)
}

/** Catalogue of every launchable feature: used by Tools, Quick Access, Search and Customize. */
object Features {
    val list: List<Feature> = listOf(
        Feature("search", "search", "Search", "অনুসন্ধান", Icons.Filled.Search, NovaColors.blue),
        Feature("qr", "qr", "QR Scanner", "কিউআর স্ক্যানার", Icons.Filled.QrCodeScanner, NovaColors.violet),
        Feature("barcode", "barcode", "Barcode Scanner", "বারকোড স্ক্যানার", Icons.Filled.QrCodeScanner, NovaColors.teal),
        Feature("qrgen", "qrgen", "QR / Barcode Generator", "কিউআর / বারকোড তৈরি", Icons.Filled.QrCode, NovaColors.pink),
        Feature("docscan", "docscan", "Document Scanner", "ডকুমেন্ট স্ক্যানার", Icons.Filled.DocumentScanner, NovaColors.orange),
        Feature("calc", "calc", "Calculator", "ক্যালকুলেটর", Icons.Filled.Calculate, NovaColors.green),
        Feature("unit", "unit", "Unit Converter", "একক রূপান্তর", Icons.Filled.SwapHoriz, NovaColors.cyan),
        Feature("calendar", "calendar", "Calendar", "ক্যালেন্ডার", Icons.Filled.CalendarMonth, NovaColors.red),
        Feature("files", "files", "File Manager", "ফাইল ম্যানেজার", Icons.Filled.Folder, NovaColors.gold),
        Feature("speed", "speed", "Internet Speed Test", "ইন্টারনেট স্পিড টেস্ট", Icons.Filled.Speed, NovaColors.blue),
        Feature("compass", "compass", "Compass", "কম্পাস", Icons.Filled.Explore, NovaColors.teal),
        Feature("flash", "flash", "Flashlight", "ফ্ল্যাশলাইট", Icons.Filled.FlashlightOn, NovaColors.gold),
        Feature("battery", "battery", "Battery", "ব্যাটারি", Icons.Filled.BatteryFull, NovaColors.green),
        Feature("storage", "storage", "Storage & Cleanup", "স্টোরেজ ও ক্লিনআপ", Icons.Filled.Storage, NovaColors.violet),
        Feature("expense", "money", "Expense Tracker", "ব্যয় ট্র্যাকার", Icons.Filled.AccountBalanceWallet, NovaColors.pink),
        Feature("voice", "voice", "Voice Notes", "ভয়েস নোট", Icons.Filled.Mic, NovaColors.orange),
        Feature("worldclock", "worldclock", "World Clock", "বিশ্ব ঘড়ি", Icons.Filled.Public, NovaColors.cyan),
        Feature("stopwatch", "stopwatch", "Stopwatch", "স্টপওয়াচ", Icons.Filled.Timer, NovaColors.red),
        Feature("timer", "timer", "Timer", "টাইমার", Icons.Filled.Alarm, NovaColors.violet),
        // not in the Tools grid by default but used by Quick Access / Search
        Feature("islamic", "islamic", "Islamic Companion", "ইসলামিক সঙ্গী", Icons.Filled.NightsStay, NovaColors.teal),
        Feature("todo", "todo", "To-Do", "করণীয় তালিকা", Icons.Filled.Checklist, NovaColors.green),
        Feature("finance", "finance", "Finance", "ফাইন্যান্স", Icons.Filled.ShowChart, NovaColors.green),
        Feature("money", "money", "Money Manager", "অর্থ ব্যবস্থাপনা", Icons.Filled.AccountBalanceWallet, NovaColors.pink),
        Feature("holidays", "holidays", "Government Holidays", "সরকারি ছুটি", Icons.Filled.Event, NovaColors.red),
        Feature("weather", "weather", "Weather", "আবহাওয়া", Icons.Filled.WbSunny, NovaColors.orange),
        Feature("notifications", "notifications", "Notification Center", "নোটিফিকেশন কেন্দ্র", Icons.Filled.Notifications, NovaColors.blue),
        Feature("customize", "customize", "Customize", "কাস্টমাইজ", Icons.Filled.Tune, NovaColors.violet)
    )

    private val byId: Map<String, Feature> = list.associateBy { it.id }

    fun get(id: String): Feature? = byId[id]

    /** Bottom-navigation tabs. */
    val tabs: Map<String, Feature> = mapOf(
        "home" to Feature("home", "home", "Home", "হোম", Icons.Filled.Home, NovaColors.violet),
        "finance" to Feature("finance", "finance", "Finance", "ফাইন্যান্স", Icons.Filled.ShowChart, NovaColors.green),
        "weather" to Feature("weather", "weather", "Weather", "আবহাওয়া", Icons.Filled.Cloud, NovaColors.cyan),
        "tools" to Feature("tools", "tools", "Tools", "টুলস", Icons.Filled.Apps, NovaColors.orange),
        "settings" to Feature("settings", "settings", "Settings", "সেটিংস", Icons.Filled.Settings, NovaColors.blue)
    )
}

/** Titles of the Home dashboard cards (used by Home and Customize). */
object HomeCards {
    val titles: Map<String, Pair<String, String>> = mapOf(
        "date" to ("Today" to "আজকের তারিখ"),
        "holidays" to ("Upcoming holidays" to "আসন্ন সরকারি ছুটি"),
        "search" to ("Search" to "অনুসন্ধান"),
        "quick" to ("Quick access" to "দ্রুত অ্যাক্সেস"),
        "prayer" to ("Prayer times" to "নামাজের সময়"),
        "sehri" to ("Sehri & Iftar" to "সেহেরি ও ইফতার"),
        "weather" to ("Weather" to "আবহাওয়া"),
        "birthdays" to ("Birthdays & events" to "জন্মদিন ও ইভেন্ট"),
        "watchlist" to ("Watchlist" to "ওয়াচলিস্ট"),
        "invest" to ("Investment summary" to "বিনিয়োগ সারসংক্ষেপ"),
        "battery" to ("Battery" to "ব্যাটারি"),
        "storage" to ("Storage" to "স্টোরেজ"),
        "money" to ("Money this month" to "এ মাসের অর্থ"),
        "activity" to ("Recent activity" to "সাম্প্রতিক কার্যকলাপ")
    )

    fun title(id: String, lang: String): String = titles[id]?.let { pick(lang, it.first, it.second) } ?: id
}

/** Titles of the Finance screen sections (used by Finance and Customize). */
object FinanceSections {
    val titles: Map<String, Pair<String, String>> = mapOf(
        "summary" to ("Market & portfolio summary" to "বাজার ও পোর্টফোলিও সারসংক্ষেপ"),
        "watchlist" to ("Watchlist" to "ওয়াচলিস্ট"),
        "holdings" to ("Portfolio & holdings" to "পোর্টফোলিও ও হোল্ডিংস"),
        "dividends" to ("Dividends (this year)" to "লভ্যাংশ (চলতি বছর)"),
        "news" to ("Share news (last 2 months)" to "শেয়ার সংবাদ (গত ২ মাস)"),
        "analysis" to ("Share analysis" to "শেয়ার বিশ্লেষণ"),
        "month" to ("Last 30 days" to "গত ৩০ দিনের বিশ্লেষণ"),
        "export" to ("Export" to "এক্সপোর্ট")
    )

    fun title(id: String, lang: String): String = titles[id]?.let { pick(lang, it.first, it.second) } ?: id
}

fun NavController.go(route: String) {
    navigate(route) { launchSingleTop = true }
}

fun NavController.goTab(route: String) {
    navigate(route) {
        popUpTo("home") { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun featureTitle(id: String): String {
    val f = Features.get(id) ?: return id
    return pick(LocalLang.current, f.en, f.bn)
}
