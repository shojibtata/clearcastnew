package com.novaone.app.ui.screens

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import com.novaone.app.core.pick
import com.novaone.app.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

// ---------------------------------------------------------------------------------------------------------------------
// Rules for what the cleanup may touch. Everything not matched here is preserved.
// ---------------------------------------------------------------------------------------------------------------------

private val STO_IMG = setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "dng", "raw")
private val STO_VID = setOf("mp4", "mkv", "mov", "avi", "3gp", "webm", "m4v", "ts")
private val STO_AUD = setOf("mp3", "m4a", "aac", "wav", "ogg", "flac", "opus", "amr", "wma")
private val STO_DOC = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "odt", "ods", "rtf", "epub", "mobi", "json", "xml", "html", "htm", "vcf")
private val STO_ARC = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz")
private val STO_APK = setOf("apk", "xapk", "apks")

/** Only these extensions count as temporary files, and only when untouched for 3+ days (so nothing in progress is hit). */
private val STO_TEMP_EXT = setOf("tmp", "temp", "crdownload", "part", "partial")
private const val STO_TEMP_AGE_MS = 3L * 24 * 60 * 60 * 1000
private const val STO_BIG_MIN = 20L * 1024 * 1024
private const val STO_DUP_MIN = 1L * 1024 * 1024

private class StoCat(val en: String, val bn: String, val color: Color) {
    var bytes = 0L
    var count = 0
}

private class StoScan(
    val cats: List<StoCat>,
    val big: List<Pair<File, Long>>,
    val dupes: List<List<File>>,
    val dupBytes: Long,
    val downloadsBytes: Long,
    val tempFiles: List<File>,
    val tempBytes: Long,
    val visited: Int,
    val partial: Boolean
)

private class StoPlan(
    val cache: List<File>,
    val cacheBytes: Long,
    val temp: List<File>,
    val tempBytes: Long,
    val scanned: Int,
    val allFiles: Boolean,
    val scan: StoScan?
)

private class StoResult(
    val scanned: Int,
    val cacheCount: Int,
    val cacheBytes: Long,
    val tempCount: Int,
    val tempBytes: Long,
    val failed: Int,
    val allFiles: Boolean
)

private class StoApp(val label: String, val pkg: String, val cache: Long)

@Suppress("DEPRECATION")
private fun stoRoot(): File = Environment.getExternalStorageDirectory()

private fun stoAllFiles(): Boolean = Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()

private fun stoIsTemp(root: File, f: File, len: Long, now: Long): Boolean {
    val ext = f.extension.lowercase()
    if (ext in STO_TEMP_EXT) return f.lastModified() < now - STO_TEMP_AGE_MS
    val parent = f.parentFile ?: return false
    if (parent.name == ".thumbnails" && len < 5L * 1024 * 1024) {
        val rel = f.path.removePrefix(root.path + "/")
        return rel.startsWith("DCIM/") || rel.startsWith("Pictures/")
    }
    return false
}

private fun stoHash(f: File, len: Long): String? {
    return try {
        val md = MessageDigest.getInstance("SHA-1")
        RandomAccessFile(f, "r").use { raf ->
            val buf = ByteArray(64 * 1024)
            if (len <= 16L * 1024 * 1024) {
                var n = raf.read(buf)
                while (n > 0) { md.update(buf, 0, n); n = raf.read(buf) }
            } else {
                for (pos in longArrayOf(0L, len / 2, len - buf.size)) {
                    raf.seek(pos.coerceAtLeast(0L))
                    val n = raf.read(buf)
                    if (n > 0) md.update(buf, 0, n)
                }
            }
        }
        md.update(len.toString().toByteArray())
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
        null
    }
}

private fun stoScan(root: File, cancelled: () -> Boolean): StoScan {
    val cats = listOf(
        StoCat("Photos", "ছবি", NovaColors.pink),
        StoCat("Videos", "ভিডিও", NovaColors.violet),
        StoCat("Audio", "অডিও", NovaColors.cyan),
        StoCat("Documents", "ডকুমেন্ট", NovaColors.orange),
        StoCat("Archives", "আর্কাইভ", NovaColors.gold),
        StoCat("Installers (APK)", "ইনস্টলার (APK)", NovaColors.green),
        StoCat("Other files", "অন্যান্য ফাইল", NovaColors.teal)
    )
    val big = ArrayList<Pair<File, Long>>()
    val bySize = HashMap<Long, MutableList<File>>()
    var dupCandidates = 0
    val temps = ArrayList<File>()
    var tempBytes = 0L
    var visited = 0
    var downloads = 0L
    val now = System.currentTimeMillis()
    val dlPrefix = File(root, "Download").path + "/"
    var partial = false
    val begin = System.currentTimeMillis()
    val stack = ArrayDeque<File>()
    stack.addLast(root)
    while (stack.isNotEmpty()) {
        if (cancelled()) { partial = true; break }
        if (visited > 800_000 || System.currentTimeMillis() - begin > 90_000) { partial = true; break }
        val dir = stack.removeLast()
        val list = try { dir.listFiles() } catch (e: Exception) { null } ?: continue
        for (f in list) {
            try {
                if (java.nio.file.Files.isSymbolicLink(f.toPath())) continue
                if (f.isDirectory) {
                    if (dir == root && f.name == "Android") continue
                    stack.addLast(f)
                    continue
                }
                if (!f.isFile) continue
                visited++
                val len = f.length()
                val ext = f.extension.lowercase()
                val cat = when (ext) {
                    in STO_IMG -> cats[0]; in STO_VID -> cats[1]; in STO_AUD -> cats[2]; in STO_DOC -> cats[3]
                    in STO_ARC -> cats[4]; in STO_APK -> cats[5]; else -> cats[6]
                }
                cat.bytes += len
                cat.count++
                if (f.path.startsWith(dlPrefix)) downloads += len
                if (len >= STO_BIG_MIN) {
                    big.add(f to len)
                    if (big.size > 60) { big.sortByDescending { it.second }; while (big.size > 25) big.removeAt(big.size - 1) }
                }
                if (len >= STO_DUP_MIN && dupCandidates < 60_000) {
                    bySize.getOrPut(len) { ArrayList() }.add(f)
                    dupCandidates++
                }
                if (stoIsTemp(root, f, len, now)) { temps.add(f); tempBytes += len }
            } catch (e: Exception) {
                // unreadable entry: skip, never guess
            }
        }
    }
    big.sortByDescending { it.second }
    val bigTop = big.take(25)

    val groups = ArrayList<List<File>>()
    var wasted = 0L
    val hashStart = System.currentTimeMillis()
    for ((size, files) in bySize) {
        if (files.size < 2) continue
        if (cancelled() || System.currentTimeMillis() - hashStart > 30_000) break
        val byHash = HashMap<String, MutableList<File>>()
        for (f in files) {
            val h = stoHash(f, size) ?: continue
            byHash.getOrPut(h) { ArrayList() }.add(f)
        }
        for (g in byHash.values) if (g.size >= 2) { groups.add(g.sortedBy { it.lastModified() }); wasted += size * (g.size - 1) }
    }
    groups.sortByDescending { it[0].length() * (it.size - 1) }
    return StoScan(cats, bigTop, groups.take(20), wasted, downloads, temps, tempBytes, visited, partial)
}

private fun stoPlan(ctx: Context, allFiles: Boolean, cancelled: () -> Boolean): StoPlan {
    val cutoff = System.currentTimeMillis() - 120_000L
    val dirs = ArrayList<File>()
    dirs.add(ctx.cacheDir)
    for (d in ctx.externalCacheDirs) if (d != null) dirs.add(d)
    val cache = ArrayList<File>()
    var cacheBytes = 0L
    var scanned = 0
    for (d in dirs) {
        for (f in d.walkTopDown()) {
            if (f.isFile) {
                scanned++
                if (f.lastModified() < cutoff) { cache.add(f); cacheBytes += f.length() }
            }
        }
    }
    var scan: StoScan? = null
    var temp: List<File> = emptyList()
    var tempBytes = 0L
    if (allFiles) {
        scan = stoScan(stoRoot(), cancelled)
        scanned += scan.visited
        temp = scan.tempFiles
        tempBytes = scan.tempBytes
    }
    return StoPlan(cache, cacheBytes, temp, tempBytes, scanned, allFiles, scan)
}

private fun stoRun(plan: StoPlan): StoResult {
    var cc = 0
    var cb = 0L
    var failed = 0
    for (f in plan.cache) {
        val len = f.length()
        if (f.delete()) { cc++; cb += len } else if (f.exists()) failed++
    }
    var tc = 0
    var tb = 0L
    val root = stoRoot()
    val now = System.currentTimeMillis()
    for (f in plan.temp) {
        try {
            if (!f.isFile || java.nio.file.Files.isSymbolicLink(f.toPath())) continue
            val len = f.length()
            if (!stoIsTemp(root, f, len, now)) continue // re-check right before deleting
            if (f.delete()) { tc++; tb += len } else if (f.exists()) failed++
        } catch (e: Exception) {
            failed++
        }
    }
    return StoResult(plan.scanned, cc, cb, tc, tb, failed, plan.allFiles)
}

private fun stoUsageGranted(ctx: Context): Boolean = try {
    val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = if (Build.VERSION.SDK_INT >= 29)
        ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
    else
        @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
    mode == AppOpsManager.MODE_ALLOWED
} catch (e: Exception) {
    false
}

@Suppress("DEPRECATION")
private fun stoApps(ctx: Context): List<StoApp> {
    val ssm = ctx.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
    val pm = ctx.packageManager
    val out = ArrayList<StoApp>()
    for (a in pm.getInstalledApplications(0)) {
        try {
            val st = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, a.packageName, Process.myUserHandle())
            if (st.cacheBytes > 0) out.add(StoApp(pm.getApplicationLabel(a).toString(), a.packageName, st.cacheBytes))
        } catch (e: Exception) {
        }
    }
    return out.sortedByDescending { it.cache }.take(15)
}

private fun stoOwn(ctx: Context): LongArray? = try {
    val ssm = ctx.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
    val st = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, ctx.packageName, Process.myUserHandle())
    longArrayOf(st.appBytes, st.dataBytes, st.cacheBytes)
} catch (e: Exception) {
    null
}

private fun stoOpenSystemCleaner(ctx: Context): Boolean {
    val lool = ctx.packageManager.getLaunchIntentForPackage("com.samsung.android.lool") // Samsung Device Care
    if (lool != null && utilStart(ctx, lool)) return true
    return utilStart(ctx, Intent(AndroidSettings.ACTION_INTERNAL_STORAGE_SETTINGS))
}

private fun stoRequestAllFiles(ctx: Context) {
    if (Build.VERSION.SDK_INT >= 30) {
        val ok = utilStart(ctx, Intent(AndroidSettings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + ctx.packageName)))
        if (!ok) utilStart(ctx, Intent(AndroidSettings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
    }
}

@Composable
fun StorageScreen(nav: NavController) {
    val ctx = LocalContext.current
    val lang = LocalSettings.current.lang
    val scope = rememberCoroutineScope()
    val root = remember { stoRoot() }

    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val allFiles = remember(tick) { stoAllFiles() }
    val usage = remember(tick) { stoUsageGranted(ctx) }

    var scan by remember { mutableStateOf<StoScan?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var plan by remember { mutableStateOf<StoPlan?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<StoResult?>(null) }
    var apps by remember { mutableStateOf<List<StoApp>>(emptyList()) }
    var own by remember { mutableStateOf<LongArray?>(null) }
    var delTarget by remember { mutableStateOf<File?>(null) }
    val gone = remember { mutableStateListOf<String>() }

    val stat = remember(tick, result) {
        try { StatFs(Environment.getDataDirectory().path).let { longArrayOf(it.totalBytes, it.availableBytes) } } catch (e: Exception) { longArrayOf(0L, 0L) }
    }
    val total = stat[0]
    val free = stat[1]
    val used = (total - free).coerceAtLeast(0L)

    fun analyze() {
        scope.launch {
            busy = "analyze"
            val r = withContext(Dispatchers.IO) { stoScan(root) { !isActive } }
            scan = r
            gone.clear()
            busy = null
        }
    }

    LaunchedEffect(allFiles) { if (allFiles && scan == null) analyze() }
    LaunchedEffect(tick, result) {
        own = withContext(Dispatchers.IO) { stoOwn(ctx) }
    }
    LaunchedEffect(usage, result) {
        apps = if (usage) withContext(Dispatchers.IO) { stoApps(ctx) } else emptyList()
    }

    fun startCleanup() {
        scope.launch {
            result = null
            busy = "cleanup"
            val p = withContext(Dispatchers.IO) { stoPlan(ctx, allFiles) { !isActive } }
            plan = p
            if (p.scan != null) { scan = p.scan; gone.clear() }
            busy = null
            if (p.cache.isEmpty() && p.temp.isEmpty()) result = StoResult(p.scanned, 0, 0L, 0, 0L, 0, p.allFiles) else confirm = true
        }
    }

    ScrollScreen(title = pick(lang, "Storage & Cleanup", "স্টোরেজ ও ক্লিনআপ"), onBack = { nav.popBackStack() }) {
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.blue) {
            SectionHeader(pick(lang, "Phone storage", "ফোনের স্টোরেজ"))
            if (total > 0L) {
                Text(utilBytes(used, lang) + " / " + utilBytes(total, lang), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Meter(used.toFloat() / total.toFloat(), NovaColors.blue, height = 12.dp)
                MutedText(pick(lang, "Available: ", "খালি: ") + utilBytes(free, lang) + pick(lang, " · as reported by Android", " · অ্যান্ড্রয়েডের দেওয়া হিসাব"))
            } else MutedText(pick(lang, "Storage size is not reported by this device.", "এই ডিভাইস স্টোরেজের আকার জানাচ্ছে না।"))
        }

        NovaButton(
            pick(lang, "ONE-CLICK CLEANUP", "ওয়ান-ক্লিক ক্লিনআপ"),
            { startCleanup() },
            Modifier.fillMaxWidth().height(64.dp),
            enabled = busy == null, color = NovaColors.green
        )
        MutedText(pick(lang, "Cleans only cache and temporary files this app is allowed to reach. Photos, videos, music, documents, PDFs, downloads, apps and system files are never touched. You see a summary and confirm first.",
            "শুধু ক্যাশ ও অস্থায়ী ফাইল মোছে যেগুলো এই অ্যাপ নিয়মমতো ধরতে পারে। ছবি, ভিডিও, গান, ডকুমেন্ট, PDF, ডাউনলোড, অ্যাপ ও সিস্টেম ফাইল কখনো ছোঁয়া হয় না। আগে সারাংশ দেখে আপনি নিশ্চিত করবেন।"))

        if (busy != null) {
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    Text(if (busy == "cleanup") pick(lang, "Scanning cache and temporary files…", "ক্যাশ ও অস্থায়ী ফাইল স্ক্যান হচ্ছে…") else pick(lang, "Analysing storage…", "স্টোরেজ বিশ্লেষণ হচ্ছে…"))
                }
            }
        }

        val res = result
        if (res != null) {
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.green) {
                SectionHeader(pick(lang, "Cleanup result", "ক্লিনআপের ফলাফল"))
                Text(pick(lang, "Recovered ", "ফিরে পাওয়া গেছে ") + utilBytes(res.cacheBytes + res.tempBytes, lang), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = NovaColors.green)
                MutedText(pick(lang, "Items scanned: ", "স্ক্যান করা আইটেম: ") + nn(res.scanned))
                MutedText(pick(lang, "Cache files cleaned: ", "ক্যাশ ফাইল পরিষ্কার: ") + nn(res.cacheCount) + " (" + utilBytes(res.cacheBytes, lang) + ")")
                MutedText(pick(lang, "Temporary files cleaned: ", "অস্থায়ী ফাইল পরিষ্কার: ") + nn(res.tempCount) + " (" + utilBytes(res.tempBytes, lang) + ")")
                SectionHeader(pick(lang, "Needs system permission", "সিস্টেমের অনুমতি লাগে"))
                if (!res.allFiles) MutedText("• " + pick(lang, "Temporary files in shared storage were not scanned: All files access is off.", "শেয়ার্ড স্টোরেজের অস্থায়ী ফাইল স্ক্যান হয়নি: 'সব ফাইলের অ্যাক্সেস' বন্ধ।"))
                MutedText("• " + pick(lang, "Other apps' cache: Android lets only the system (or you, in App info) clear it.", "অন্য অ্যাপের ক্যাশ: শুধু সিস্টেম (বা আপনি App info থেকে) মুছতে পারে।"))
                SectionHeader(pick(lang, "Could not be accessed", "ধরা যায়নি"))
                MutedText("• " + nn(res.failed) + pick(lang, " files could not be deleted", "টি ফাইল মোছা যায়নি"))
                MutedText("• " + pick(lang, "Android/data and Android/obb folders are blocked by Android and were not touched.", "Android/data ও Android/obb ফোল্ডার অ্যান্ড্রয়েড বন্ধ রাখে, তাই ছোঁয়া হয়নি।"))
                NovaButton(pick(lang, "Open phone's storage cleaner", "ফোনের স্টোরেজ ক্লিনার খুলুন"), {
                    if (!stoOpenSystemCleaner(ctx)) ctx.toast(pick(lang, "Could not open it.", "খোলা যায়নি।"))
                }, Modifier.fillMaxWidth(), tonal = true)
            }
        }

        if (!allFiles) {
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) {
                SectionHeader(pick(lang, "All files access", "সব ফাইলের অ্যাক্সেস"))
                MutedText(pick(lang, "Needed to measure photos, videos, downloads, large files and duplicates, and to find leftover temporary files. NOVA ONE only reads names and sizes, and deletes only what you confirm or the strict temporary-file rules match.",
                    "ছবি, ভিডিও, ডাউনলোড, বড় ফাইল ও ডুপ্লিকেট মাপতে এবং অবশিষ্ট অস্থায়ী ফাইল খুঁজতে লাগে। NOVA ONE শুধু নাম ও আকার পড়ে, আর আপনার নিশ্চিত করা বা কঠোর অস্থায়ী-ফাইলের নিয়মে মেলা ফাইলই মোছে।"))
                NovaButton(pick(lang, "Allow access", "অ্যাক্সেস দিন"), { stoRequestAllFiles(ctx) }, Modifier.fillMaxWidth())
            }
        }

        val sc = scan
        if (sc != null) {
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.violet) {
                SectionHeader(pick(lang, "What is using storage", "কীসে স্টোরেজ যাচ্ছে"), trailing = {
                    NovaButton(pick(lang, "Rescan", "আবার"), { analyze() }, tonal = true, enabled = busy == null)
                })
                val denom = if (total > 0L) total.toFloat() else 1f
                for (c in sc.cats) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ColorDot(c.color)
                        Text(pick(lang, c.en, c.bn), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(utilBytes(c.bytes, lang), fontWeight = FontWeight.SemiBold)
                    }
                    Meter(c.bytes.toFloat() / denom, c.color)
                }
                val seen = sc.cats.sumOf { it.bytes }
                val rest = (used - seen).coerceAtLeast(0L)
                MutedText(pick(lang, "Apps, system and other data (not readable by apps): ", "অ্যাপ, সিস্টেম ও অন্য ডেটা (অ্যাপ পড়তে পারে না): ") + utilBytes(rest, lang))
                MutedText(pick(lang, "Files read: ", "পড়া ফাইল: ") + nn(sc.visited) + (if (sc.partial) pick(lang, " (scan stopped early — figures are partial)", " (স্ক্যান আগে থেমেছে — হিসাব আংশিক)") else ""))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(pick(lang, "Downloads", "ডাউনলোড"), utilBytes(sc.downloadsBytes, lang), NovaColors.cyan, Modifier.weight(1f))
                StatTile(pick(lang, "Temporary files", "অস্থায়ী ফাইল"), utilBytes(sc.tempBytes, lang), NovaColors.orange, Modifier.weight(1f), sub = nn(sc.tempFiles.size) + pick(lang, " files", "টি ফাইল"))
            }

            val bigList = sc.big.filter { it.first.path !in gone }
            SectionHeader(pick(lang, "Large files (20 MB+)", "বড় ফাইল (২০ MB+)"))
            if (bigList.isEmpty()) GlassCard(Modifier.fillMaxWidth()) { EmptyNote(pick(lang, "No large files found.", "কোনো বড় ফাইল পাওয়া যায়নি।")) }
            for ((f, len) in bigList) {
                GlassCard(Modifier.fillMaxWidth(), padding = 12.dp) {
                    Text(f.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    MutedText((f.parentFile?.path ?: "").removePrefix(root.path) + " · " + utilBytes(len, lang))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NovaButton(pick(lang, "Open", "খুলুন"), { if (!utilOpenFile(ctx, f, utilMime(f.name))) ctx.toast(pick(lang, "No app can open this.", "খোলার অ্যাপ নেই।")) }, Modifier.weight(1f), tonal = true)
                        NovaButton(pick(lang, "Delete", "মুছুন"), { delTarget = f }, Modifier.weight(1f), tonal = true)
                    }
                }
            }

            val dupes = sc.dupes.map { g -> g.filter { it.path !in gone } }.filter { it.size >= 2 }
            SectionHeader(pick(lang, "Likely duplicates", "সম্ভাব্য ডুপ্লিকেট"))
            MutedText(pick(lang, "Same size and same content fingerprint. Nothing is deleted automatically — you choose which copy to remove.", "একই আকার ও একই কনটেন্ট ফিঙ্গারপ্রিন্ট। কিছুই নিজে মোছা হয় না — কোন কপি মুছবেন আপনি ঠিক করবেন।"))
            if (dupes.isEmpty()) GlassCard(Modifier.fillMaxWidth()) { EmptyNote(pick(lang, "No duplicates found (files of 1 MB+).", "কোনো ডুপ্লিকেট পাওয়া যায়নি (১ MB+ ফাইল)।")) }
            else MutedText(pick(lang, "Possible saving: ", "সম্ভাব্য সাশ্রয়: ") + utilBytes(sc.dupBytes, lang))
            for (g in dupes) {
                GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.pink, padding = 12.dp) {
                    Text(nn(g.size) + pick(lang, " copies · ", " কপি · ") + utilBytes(g[0].length(), lang) + pick(lang, " each", " করে"), fontWeight = FontWeight.SemiBold)
                    for (f in g) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(f.path.removePrefix(root.path), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            NovaButton(pick(lang, "Delete", "মুছুন"), { delTarget = f }, tonal = true)
                        }
                    }
                }
            }
        }

        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.teal) {
            SectionHeader(pick(lang, "Apps and cache", "অ্যাপ ও ক্যাশ"))
            val o = own
            if (o != null) MutedText("NOVA ONE: " + pick(lang, "app ", "অ্যাপ ") + utilBytes(o[0], lang) + pick(lang, " · data ", " · ডেটা ") + utilBytes(o[1], lang) + pick(lang, " · cache ", " · ক্যাশ ") + utilBytes(o[2], lang))
            MutedText(pick(lang, "Android does not let a normal app clear other apps' cache. To see which apps hold the most cache, allow Usage access; then open an app's info and tap Storage → Clear cache.",
                "অ্যান্ড্রয়েড সাধারণ অ্যাপকে অন্য অ্যাপের ক্যাশ মুছতে দেয় না। কোন অ্যাপে বেশি ক্যাশ তা দেখতে Usage access দিন; তারপর অ্যাপের তথ্য খুলে Storage → Clear cache চাপুন।"))
            if (!usage) NovaButton(pick(lang, "Allow Usage access", "Usage access দিন"), { utilStart(ctx, Intent(AndroidSettings.ACTION_USAGE_ACCESS_SETTINGS)) }, Modifier.fillMaxWidth(), tonal = true)
            for (a in apps) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(a.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(utilBytes(a.cache, lang), fontWeight = FontWeight.SemiBold)
                    NovaButton(pick(lang, "App info", "App info"), {
                        utilStart(ctx, Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg)))
                    }, tonal = true)
                }
            }
            NovaButton(pick(lang, "Open phone's storage cleaner", "ফোনের স্টোরেজ ক্লিনার খুলুন"), {
                if (!stoOpenSystemCleaner(ctx)) ctx.toast(pick(lang, "Could not open it.", "খোলা যায়নি।"))
            }, Modifier.fillMaxWidth(), tonal = true)
        }
    }

    val p = plan
    if (confirm && p != null) {
        NovaDialog(pick(lang, "Clean now?", "এখন পরিষ্কার করবেন?"), { confirm = false }, pick(lang, "Clean now", "পরিষ্কার করুন"), {
            confirm = false
            scope.launch {
                busy = "cleanup"
                result = withContext(Dispatchers.IO) { stoRun(p) }
                busy = null
                scan = null
                gone.clear()
                if (allFiles) analyze()
            }
        }) {
            Text(pick(lang, "Scanned ", "স্ক্যান করা হয়েছে ") + nn(p.scanned) + pick(lang, " items.", "টি আইটেম।"))
            Text("• " + pick(lang, "Cache files: ", "ক্যাশ ফাইল: ") + nn(p.cache.size) + " (" + utilBytes(p.cacheBytes, lang) + ")")
            Text("• " + pick(lang, "Temporary files: ", "অস্থায়ী ফাইল: ") + nn(p.temp.size) + " (" + utilBytes(p.tempBytes, lang) + ")")
            MutedText(pick(lang, "Temporary files = .tmp/.temp/partial downloads untouched for 3+ days, and gallery thumbnail caches. Everything else is kept.", "অস্থায়ী ফাইল = ৩+ দিন অপরিবর্তিত .tmp/.temp/অসম্পূর্ণ ডাউনলোড এবং গ্যালারি থাম্বনেইল ক্যাশ। বাকি সব থাকবে।"))
            MutedText(pick(lang, "Never deleted: photos, videos, music, documents, PDFs, downloads, apps, system files.", "কখনো মোছা হয় না: ছবি, ভিডিও, গান, ডকুমেন্ট, PDF, ডাউনলোড, অ্যাপ, সিস্টেম ফাইল।"))
        }
    }

    val dt = delTarget
    if (dt != null) ConfirmDialog(
        pick(lang, "Delete this file?", "ফাইলটি মুছবেন?"),
        dt.name + "\n" + utilBytes(dt.length(), lang) + "\n" + pick(lang, "This cannot be undone.", "এটি ফেরানো যাবে না।"),
        pick(lang, "Delete", "মুছুন"),
        onConfirm = {
            val ok = try { dt.delete() } catch (e: Exception) { false }
            if (ok) gone.add(dt.path) else ctx.toast(pick(lang, "Could not delete this file.", "ফাইলটি মোছা যায়নি।"))
            delTarget = null
            tick++
        },
        onDismiss = { delTarget = null }
    )
}
