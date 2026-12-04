package com.novaone.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.novaone.app.core.Bn
import com.novaone.app.core.DHAKA
import com.novaone.app.core.Fmt
import com.novaone.app.core.pick
import com.novaone.app.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant

@Composable
fun DocScanScreen(nav: NavController) {
    val ctx = LocalContext.current
    val lang = LocalSettings.current.lang
    val scope = rememberCoroutineScope()
    val dir = remember { File(ctx.filesDir, "scans").also { it.mkdirs() } }
    var files by remember { mutableStateOf(dir.listFiles()?.filter { it.extension == "pdf" }?.sortedByDescending { it.lastModified() } ?: emptyList()) }
    var msg by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<File?>(null) }
    var deleting by remember { mutableStateOf<File?>(null) }
    fun reload() { files = dir.listFiles()?.filter { it.extension == "pdf" }?.sortedByDescending { it.lastModified() } ?: emptyList() }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val data = r.data
        if (r.resultCode == android.app.Activity.RESULT_OK && data != null) {
            val res = GmsDocumentScanningResult.fromActivityResultIntent(data)
            val pdf = res?.pdf
            if (pdf != null) scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        val out = File(dir, "scan-" + System.currentTimeMillis() + ".pdf")
                        ctx.contentResolver.openInputStream(pdf.uri)?.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
                        true
                    } catch (e: Exception) { false }
                }
                msg = if (ok) pick(lang, "Scan saved.", "স্ক্যান সংরক্ষিত হয়েছে।") else pick(lang, "Could not save the scan.", "স্ক্যান সংরক্ষণ করা যায়নি।")
                reload()
            }
        }
    }

    fun start() {
        msg = null
        val act = utilActivity(ctx)
        if (act == null) { msg = pick(lang, "Cannot start the scanner here.", "এখানে স্ক্যানার চালু করা যাচ্ছে না।"); return }
        val opts = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true).setPageLimit(20)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG, GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL).build()
        GmsDocumentScanning.getClient(opts).getStartScanIntent(act)
            .addOnSuccessListener { sender -> launcher.launch(IntentSenderRequest.Builder(sender).build()) }
            .addOnFailureListener { msg = pick(lang, "The document scanner is not available yet. Connect to the internet and try again.", "ডকুমেন্ট স্ক্যানার এখনো পাওয়া যাচ্ছে না। ইন্টারনেট চালু করে আবার চেষ্টা করুন।") }
    }

    ScrollScreen(title = pick(lang, "Document Scanner", "ডকুমেন্ট স্ক্যানার"), onBack = { nav.popBackStack() }) {
        NovaButton(pick(lang, "Scan document", "ডকুমেন্ট স্ক্যান করুন"), { start() }, Modifier.fillMaxWidth().height(60.dp))
        MutedText(pick(lang, "Uses Google's on-device document scanner (edge detection, crop, filters, PDF). Saved scans stay inside this app.", "গুগলের ডিভাইসের ভেতরের ডকুমেন্ট স্ক্যানার (কিনারা শনাক্ত, ক্রপ, ফিল্টার, PDF)। স্ক্যান শুধু এই অ্যাপেই থাকে।"))
        if (msg != null) GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) { Text(msg ?: "") }
        if (files.isEmpty()) GlassCard(Modifier.fillMaxWidth()) { EmptyNote(pick(lang, "No saved scans yet.", "এখনো কোনো সংরক্ষিত স্ক্যান নেই।")) }
        for (f in files) {
            val z = Instant.ofEpochMilli(f.lastModified()).atZone(DHAKA)
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) {
                Text(f.nameWithoutExtension, fontWeight = FontWeight.SemiBold)
                MutedText(Fmt.dayMonth(z.toLocalDate(), lang) + " " + Bn.weekday(z.toLocalDate()) + " · " + utilBytes(f.length(), lang))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NovaButton(pick(lang, "Open", "খুলুন"), { if (!utilOpenFile(ctx, f, "application/pdf")) ctx.toast(pick(lang, "No PDF viewer found.", "PDF ভিউয়ার পাওয়া যায়নি।")) }, Modifier.weight(1f), tonal = true)
                    NovaButton(pick(lang, "Share", "শেয়ার"), { utilShareFile(ctx, f, "application/pdf", "NOVA ONE") }, Modifier.weight(1f), tonal = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NovaButton(pick(lang, "Rename", "নাম বদল"), { renaming = f }, Modifier.weight(1f), tonal = true)
                    NovaButton(pick(lang, "Delete", "মুছুন"), { deleting = f }, Modifier.weight(1f), tonal = true)
                }
            }
        }
    }

    val rn = renaming
    if (rn != null) {
        var name by remember(rn) { mutableStateOf(rn.nameWithoutExtension) }
        NovaDialog(pick(lang, "Rename scan", "স্ক্যানের নাম বদল"), { renaming = null }, pick(lang, "Save", "সংরক্ষণ"), {
            val n = name.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
            if (n.isNotEmpty()) { rn.renameTo(File(dir, "$n.pdf")); reload() }
            renaming = null
        }, confirmEnabled = name.isNotBlank()) { NovaField(name, { name = it }, pick(lang, "Name", "নাম")) }
    }
    val dl = deleting
    if (dl != null) ConfirmDialog(pick(lang, "Delete this scan?", "স্ক্যানটি মুছবেন?"), dl.nameWithoutExtension, pick(lang, "Delete", "মুছুন"),
        onConfirm = { dl.delete(); deleting = null; reload() }, onDismiss = { deleting = null })
}
