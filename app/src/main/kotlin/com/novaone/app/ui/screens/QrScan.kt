package com.novaone.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.novaone.app.app
import com.novaone.app.core.Bn
import com.novaone.app.core.DHAKA
import com.novaone.app.core.Fmt
import com.novaone.app.core.pick
import com.novaone.app.data.ScanItem
import com.novaone.app.ui.*
import kotlinx.coroutines.launch
import java.time.Instant

private fun scanFormatName(f: Int): String = when (f) {
    Barcode.FORMAT_QR_CODE -> "QR"
    Barcode.FORMAT_EAN_13 -> "EAN-13"
    Barcode.FORMAT_EAN_8 -> "EAN-8"
    Barcode.FORMAT_UPC_A -> "UPC-A"
    Barcode.FORMAT_UPC_E -> "UPC-E"
    Barcode.FORMAT_CODE_128 -> "Code 128"
    Barcode.FORMAT_CODE_39 -> "Code 39"
    Barcode.FORMAT_CODE_93 -> "Code 93"
    Barcode.FORMAT_ITF -> "ITF"
    Barcode.FORMAT_CODABAR -> "Codabar"
    Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
    Barcode.FORMAT_AZTEC -> "Aztec"
    Barcode.FORMAT_PDF417 -> "PDF417"
    else -> "Code"
}

private fun scanCopy(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("NOVA ONE", text))
}

private fun wifiField(raw: String, key: String): String? {
    val body = raw.removePrefix("WIFI:")
    val m = Regex("(?:^|;)" + key + ":((?:\\\\.|[^;])*)").find(body) ?: return null
    return m.groupValues[1].replace(Regex("\\\\(.)"), "$1")
}

/** Shared body of the QR and barcode scanner screens. Opening/dialing/etc. only ever happens on an explicit tap. */
@Composable
internal fun ScanBody(nav: NavController, title: String, formats: IntArray) {
    val ctx = LocalContext.current
    val lang = LocalSettings.current.lang
    val dao = remember { ctx.app.db.dao() }
    val scope = rememberCoroutineScope()
    val history by dao.scans().collectAsStateWithLifecycle(initialValue = emptyList<ScanItem>())
    var value by remember { mutableStateOf<String?>(null) }
    var fmt by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var clearAsk by remember { mutableStateOf(false) }

    fun start() {
        msg = null
        try {
            val b = GmsBarcodeScannerOptions.Builder()
            val opts = if (formats.size > 1) b.setBarcodeFormats(formats[0], *formats.copyOfRange(1, formats.size)).build() else b.setBarcodeFormats(formats[0]).build()
            GmsBarcodeScanning.getClient(ctx, opts).startScan()
                .addOnSuccessListener { bc ->
                    val raw = bc.rawValue ?: bc.displayValue ?: ""
                    if (raw.isNotEmpty()) {
                        value = raw
                        fmt = scanFormatName(bc.format)
                        scope.launch { dao.insertScan(ScanItem(value = raw, format = fmt, time = System.currentTimeMillis())) }
                    }
                }
                .addOnCanceledListener { }
                .addOnFailureListener {
                    msg = pick(lang, "The scanner is not available yet. Connect to the internet (Google Play services may need to download the scanner) and try again.", "স্ক্যানার এখনো পাওয়া যাচ্ছে না। ইন্টারনেট চালু করে আবার চেষ্টা করুন (Google Play services স্ক্যানার নামাতে পারে)।")
                }
        } catch (e: Exception) {
            msg = pick(lang, "Could not start the scanner.", "স্ক্যানার চালু করা যায়নি।")
        }
    }

    ScrollScreen(title = title, onBack = { nav.popBackStack() }) {
        NovaButton(pick(lang, "Scan now", "এখন স্ক্যান করুন"), { start() }, Modifier.fillMaxWidth().height(60.dp))
        MutedText(pick(lang, "Uses Google's on-device scanner. No camera permission needed and nothing is uploaded.", "গুগলের ডিভাইসের ভেতরের স্ক্যানার ব্যবহার হয়। ক্যামেরা অনুমতি লাগে না, কিছু আপলোড হয় না।"))
        if (msg != null) GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) { Text(msg ?: "") }
        val v = value
        if (v != null) {
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.violet) {
                SectionHeader(pick(lang, "Result", "ফলাফল") + " · " + fmt)
                Text(v, style = MaterialTheme.typography.bodyLarge)
                val low = v.lowercase()
                if (low.startsWith("wifi:")) {
                    MutedText("Wi-Fi: " + (wifiField(v, "S") ?: "?"))
                    val pw = wifiField(v, "P")
                    if (pw != null) NovaButton(pick(lang, "Copy Wi-Fi password", "ওয়াই-ফাই পাসওয়ার্ড কপি"), { scanCopy(ctx, pw); ctx.toast(pick(lang, "Copied", "কপি হয়েছে")) }, Modifier.fillMaxWidth(), tonal = true)
                }
                if (low.startsWith("http://") || low.startsWith("https://"))
                    NovaButton(pick(lang, "Open link", "লিংক খুলুন"), { utilStart(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(v))) }, Modifier.fillMaxWidth())
                if (low.startsWith("tel:"))
                    NovaButton(pick(lang, "Dial number", "নম্বরে ডায়াল"), { utilStart(ctx, Intent(Intent.ACTION_DIAL, Uri.parse(v))) }, Modifier.fillMaxWidth())
                if (low.startsWith("mailto:"))
                    NovaButton(pick(lang, "Write email", "ইমেইল লিখুন"), { utilStart(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse(v))) }, Modifier.fillMaxWidth())
                if (low.startsWith("geo:"))
                    NovaButton(pick(lang, "Open in maps", "ম্যাপে খুলুন"), { utilStart(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(v))) }, Modifier.fillMaxWidth())
                NovaButton(pick(lang, "Copy text", "টেক্সট কপি"), { scanCopy(ctx, v); ctx.toast(pick(lang, "Copied", "কপি হয়েছে")) }, Modifier.fillMaxWidth(), tonal = true)
                NovaButton(pick(lang, "Share", "শেয়ার"), {
                    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, v) }
                    utilStart(ctx, Intent.createChooser(send, "NOVA ONE"))
                }, Modifier.fillMaxWidth(), tonal = true)
                MutedText(pick(lang, "Links are opened only when you tap. Check the address before you open it.", "লিংক শুধু আপনি চাপলে খোলে। খোলার আগে ঠিকানা দেখে নিন।"))
            }
        }
        if (history.isNotEmpty()) {
            SectionHeader(pick(lang, "Scan history", "স্ক্যানের ইতিহাস"), trailing = {
                NovaButton(pick(lang, "Clear", "মুছুন"), { clearAsk = true }, tonal = true)
            })
            for (h in history.take(30)) {
                val z = Instant.ofEpochMilli(h.time).atZone(DHAKA)
                GlassCard(Modifier.fillMaxWidth().clickable { value = h.value; fmt = h.format }, padding = 12.dp) {
                    Text(h.value, maxLines = 2, fontWeight = FontWeight.SemiBold)
                    MutedText(h.format + " · " + Fmt.dayMonth(z.toLocalDate(), lang) + " " + Bn.weekday(z.toLocalDate()) + ", " + Fmt.time(z.toLocalTime(), lang))
                }
            }
        }
    }
    if (clearAsk) ConfirmDialog(pick(lang, "Clear scan history?", "স্ক্যানের ইতিহাস মুছবেন?"), pick(lang, "Saved scan results will be deleted from this phone.", "সংরক্ষিত স্ক্যান ফলাফল ফোন থেকে মুছে যাবে।"), pick(lang, "Clear", "মুছুন"),
        onConfirm = { clearAsk = false; scope.launch { dao.clearScans() } }, onDismiss = { clearAsk = false })
}

@Composable
fun QrScanScreen(nav: NavController) {
    val lang = LocalSettings.current.lang
    ScanBody(nav, pick(lang, "QR Scanner", "কিউআর স্ক্যানার"), intArrayOf(Barcode.FORMAT_QR_CODE, Barcode.FORMAT_AZTEC, Barcode.FORMAT_DATA_MATRIX))
}
