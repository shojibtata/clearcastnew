package com.novaone.app.ui.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.navigation.NavController
import com.novaone.app.app
import com.novaone.app.core.Bn
import com.novaone.app.core.DHAKA
import com.novaone.app.core.Fmt
import com.novaone.app.core.pick
import com.novaone.app.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private val SPEED_HIST = stringPreferencesKey("speed_hist")
private const val SPEED_HOST = "https://speed.cloudflare.com"

private class SpeedRes(val time: Long, val net: String, val down: Double, val up: Double, val ping: Double, val jitter: Double)

private fun speedNet(ctx: Context, lang: String): String? {
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val n = cm.activeNetwork ?: return null
    val c = cm.getNetworkCapabilities(n) ?: return null
    if (!c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return null
    val base = when {
        c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> pick(lang, "Mobile data", "মোবাইল ডেটা")
        c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> pick(lang, "Other network", "অন্য নেটওয়ার্ক")
    }
    return if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) "$base + VPN" else base
}

private fun speedConn(url: String, post: Boolean = false): HttpURLConnection {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 8000
    c.readTimeout = 8000
    c.useCaches = false
    c.setRequestProperty("Cache-Control", "no-cache")
    if (post) { c.requestMethod = "POST"; c.doOutput = true }
    return c
}

/** HTTP round-trip latency (not ICMP). First sample (TLS handshake) is discarded. Returns ping, jitter in ms. */
private fun speedPing(cancel: AtomicBoolean): Pair<Double, Double>? {
    val samples = ArrayList<Double>()
    for (i in 0 until 11) {
        if (cancel.get()) return null
        try {
            val t0 = System.nanoTime()
            val c = speedConn("$SPEED_HOST/__down?bytes=0")
            c.responseCode
            c.inputStream.use { it.readBytes() }
            val ms = (System.nanoTime() - t0) / 1_000_000.0
            if (i > 0) samples.add(ms)
        } catch (e: Exception) {
        }
    }
    if (samples.size < 4) return null
    val avg = samples.average()
    var jit = 0.0
    for (i in 1 until samples.size) jit += Math.abs(samples[i] - samples[i - 1])
    return avg to (jit / (samples.size - 1))
}

private fun speedDown(cancel: AtomicBoolean, live: (Double) -> Unit): Double {
    val total = AtomicLong(0)
    val stop = AtomicBoolean(false)
    val begin = System.nanoTime()
    val workers = (0 until 4).map {
        Thread {
            val buf = ByteArray(64 * 1024)
            while (!stop.get() && !cancel.get()) {
                try {
                    val c = speedConn("$SPEED_HOST/__down?bytes=25000000")
                    c.inputStream.use { ins ->
                        while (!stop.get() && !cancel.get()) {
                            val n = ins.read(buf)
                            if (n < 0) break
                            total.addAndGet(n.toLong())
                        }
                    }
                    c.disconnect()
                } catch (e: Exception) {
                    try { Thread.sleep(200) } catch (e: InterruptedException) { }
                }
            }
        }.also { it.start() }
    }
    var baseBytes = -1L
    var baseTime = 0L
    var result = -1.0
    while (true) {
        try { Thread.sleep(250) } catch (e: InterruptedException) { }
        val now = System.nanoTime()
        if (cancel.get() || now - begin > 9_000_000_000L) break
        if (baseBytes < 0 && now - begin >= 1_500_000_000L) { baseBytes = total.get(); baseTime = now }
        if (baseBytes >= 0) {
            val dt = (now - baseTime) / 1e9
            if (dt > 0.3) { result = (total.get() - baseBytes) * 8.0 / dt / 1e6; live(result) }
        }
    }
    stop.set(true)
    for (w in workers) try { w.join(1500) } catch (e: Exception) { }
    if (baseBytes >= 0) {
        val dt = (System.nanoTime() - baseTime) / 1e9
        if (dt > 0.5) result = (total.get() - baseBytes) * 8.0 / dt / 1e6
    }
    return if (total.get() == 0L) -1.0 else result
}

private fun speedUp(cancel: AtomicBoolean, live: (Double) -> Unit): Double {
    val done = AtomicLong(0)
    val lastDone = AtomicLong(0)
    val stop = AtomicBoolean(false)
    val begin = System.nanoTime()
    val chunk = ByteArray(1024 * 1024) { (it * 31).toByte() }
    val size = 2 * 1024 * 1024
    val workers = (0 until 3).map {
        Thread {
            while (!stop.get() && !cancel.get()) {
                try {
                    val c = speedConn("$SPEED_HOST/__up", post = true)
                    c.setFixedLengthStreamingMode(size)
                    c.outputStream.use { o -> o.write(chunk); o.write(chunk) }
                    c.responseCode
                    c.inputStream.use { it.readBytes() }
                    c.disconnect()
                    done.addAndGet(size.toLong())
                    lastDone.set(System.nanoTime())
                } catch (e: Exception) {
                    try { Thread.sleep(200) } catch (e: InterruptedException) { }
                }
            }
        }.also { it.start() }
    }
    while (true) {
        try { Thread.sleep(250) } catch (e: InterruptedException) { }
        val now = System.nanoTime()
        if (cancel.get() || now - begin > 8_000_000_000L) break
        val ld = lastDone.get()
        if (ld > begin && done.get() > 0) live(done.get() * 8.0 / ((ld - begin) / 1e9) / 1e6)
    }
    stop.set(true)
    for (w in workers) try { w.join(6000) } catch (e: Exception) { }
    val ld = lastDone.get()
    if (done.get() == 0L || ld <= begin) return -1.0
    return done.get() * 8.0 / ((ld - begin) / 1e9) / 1e6
}

private fun speedParse(s: String?): List<SpeedRes> {
    if (s.isNullOrBlank()) return emptyList()
    return s.lines().mapNotNull { line ->
        val p = line.split("|")
        if (p.size < 6) null else try {
            SpeedRes(p[0].toLong(), p[1], p[2].toDouble(), p[3].toDouble(), p[4].toDouble(), p[5].toDouble())
        } catch (e: Exception) { null }
    }
}

@Composable
fun SpeedScreen(nav: NavController) {
    val ctx = LocalContext.current
    val lang = LocalSettings.current.lang
    val app = ctx.app
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf("") }
    var live by remember { mutableDoubleStateOf(0.0) }
    var last by remember { mutableStateOf<SpeedRes?>(null) }
    var hist by remember { mutableStateOf<List<SpeedRes>>(emptyList()) }
    var msg by remember { mutableStateOf<String?>(null) }
    val cancel = remember { AtomicBoolean(false) }
    val running = phase.isNotEmpty()

    LaunchedEffect(Unit) {
        hist = speedParse(app.prefs.stringOrNull(SPEED_HIST))
        last = hist.firstOrNull()
    }
    DisposableEffect(Unit) { onDispose { cancel.set(true) } }

    fun start() {
        val net = speedNet(ctx, lang)
        if (net == null) { msg = pick(lang, "No internet connection.", "ইন্টারনেট সংযোগ নেই।"); return }
        msg = null
        cancel.set(false)
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                phase = "ping"; live = 0.0
                val pj = speedPing(cancel)
                phase = "down"; live = 0.0
                val d = if (pj != null && !cancel.get()) speedDown(cancel) { live = it } else -1.0
                phase = "up"; live = 0.0
                val u = if (d > 0 && !cancel.get()) speedUp(cancel) { live = it } else -1.0
                if (cancel.get()) null else Triple(pj, d, u)
            }
            phase = ""
            if (r == null) { msg = pick(lang, "Test stopped.", "টেস্ট থামানো হয়েছে।"); return@launch }
            val (pj, d, u) = r
            if (pj == null || d <= 0.0) {
                msg = pick(lang, "The test server could not be reached. Check your connection and try again.", "টেস্ট সার্ভারে পৌঁছানো যায়নি। সংযোগ দেখে আবার চেষ্টা করুন।")
                return@launch
            }
            val res = SpeedRes(System.currentTimeMillis(), net, d, if (u > 0) u else 0.0, pj.first, pj.second)
            last = res
            val next = (listOf(res) + hist).take(8)
            hist = next
            app.save { put(SPEED_HIST, next.joinToString("\n") { "${it.time}|${it.net.replace("|", " ")}|${it.down}|${it.up}|${it.ping}|${it.jitter}" }) }
        }
    }

    ScrollScreen(title = pick(lang, "Internet Speed Test", "ইন্টারনেট স্পিড টেস্ট"), onBack = { nav.popBackStack() }) {
        if (!running) NovaButton(pick(lang, "Start test", "টেস্ট শুরু"), { start() }, Modifier.fillMaxWidth().height(60.dp))
        else NovaButton(pick(lang, "Stop", "থামান"), { cancel.set(true) }, Modifier.fillMaxWidth().height(60.dp), tonal = true)
        MutedText(pick(lang, "Real measurement against Cloudflare's speed servers. Uses about 50–150 MB of data (more on fast links), so prefer Wi-Fi.", "ক্লাউডফ্লেয়ারের স্পিড সার্ভারের সাথে আসল মাপ। প্রায় ৫০–১৫০ MB ডেটা লাগে (দ্রুত লাইনে বেশি), তাই Wi-Fi ভালো।"))
        if (running) {
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.cyan) {
                val label = when (phase) { "ping" -> pick(lang, "Measuring latency…", "লেটেন্সি মাপা হচ্ছে…"); "down" -> pick(lang, "Testing download…", "ডাউনলোড মাপা হচ্ছে…"); else -> pick(lang, "Testing upload…", "আপলোড মাপা হচ্ছে…") }
                Text(label)
                if (phase != "ping") BigText(Fmt.dec(live, lang, 1) + " Mbps", NovaColors.cyan, 36)
            }
        }
        if (msg != null) GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) { Text(msg ?: "") }
        val r = last
        if (r != null && !running) {
            val z = Instant.ofEpochMilli(r.time).atZone(DHAKA)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(pick(lang, "Download", "ডাউনলোড"), Fmt.dec(r.down, lang, 1) + " Mbps", NovaColors.green, Modifier.weight(1f), sub = "≈ " + Fmt.dec(r.down / 8.0, lang, 1) + " MB/s")
                StatTile(pick(lang, "Upload", "আপলোড"), if (r.up > 0) Fmt.dec(r.up, lang, 1) + " Mbps" else pick(lang, "Not measured", "মাপা যায়নি"), NovaColors.violet, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(pick(lang, "Ping", "পিং"), Fmt.dec(r.ping, lang, 0) + " ms", NovaColors.orange, Modifier.weight(1f))
                StatTile(pick(lang, "Jitter", "জিটার"), Fmt.dec(r.jitter, lang, 1) + " ms", NovaColors.pink, Modifier.weight(1f))
            }
            GlassCard(Modifier.fillMaxWidth()) {
                MutedText(pick(lang, "Connection: ", "সংযোগ: ") + r.net)
                MutedText(pick(lang, "Server: Cloudflare (speed.cloudflare.com)", "সার্ভার: Cloudflare (speed.cloudflare.com)"))
                MutedText(pick(lang, "Tested: ", "টেস্টের সময়: ") + Fmt.date(z.toLocalDate(), lang) + " " + Bn.weekday(z.toLocalDate()) + ", " + Fmt.time(z.toLocalTime(), lang))
                MutedText(pick(lang, "Ping is HTTP round-trip time, not ICMP. Results vary with load and distance to the server.", "পিং হলো HTTP রাউন্ড-ট্রিপ সময়, ICMP নয়। লোড ও সার্ভারের দূরত্বে ফল বদলায়।"))
            }
        }
        if (hist.size > 1) {
            SectionHeader(pick(lang, "Previous tests", "আগের টেস্ট"))
            for (h in hist.drop(1)) {
                val z = Instant.ofEpochMilli(h.time).atZone(DHAKA)
                GlassCard(Modifier.fillMaxWidth(), padding = 12.dp) {
                    Text("↓ " + Fmt.dec(h.down, lang, 1) + "  ↑ " + Fmt.dec(h.up, lang, 1) + " Mbps · " + Fmt.dec(h.ping, lang, 0) + " ms", fontWeight = FontWeight.SemiBold)
                    MutedText(h.net + " · " + Fmt.dayMonth(z.toLocalDate(), lang) + " " + Bn.weekday(z.toLocalDate()) + ", " + Fmt.time(z.toLocalTime(), lang))
                }
            }
        }
    }
}
