package com.novaone.app.ui.screens

import android.Manifest
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.novaone.app.core.Bn
import com.novaone.app.core.DHAKA
import com.novaone.app.core.Fmt
import com.novaone.app.core.pick
import com.novaone.app.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private class VoiceRec(val file: File, val durMs: Long)

private fun voiceClock(ms: Long, lang: String): String {
    val s = (ms / 1000).toInt()
    return Fmt.num(lang, String.format(Locale.US, "%02d:%02d", s / 60, s % 60))
}

private fun voiceLoad(dir: File): List<VoiceRec> {
    val files = dir.listFiles()?.filter { it.isFile && it.extension == "m4a" }?.sortedByDescending { it.lastModified() } ?: return emptyList()
    return files.map { f ->
        var d = 0L
        try {
            val r = MediaMetadataRetriever()
            r.setDataSource(f.path)
            d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            r.release()
        } catch (e: Exception) {
        }
        VoiceRec(f, d)
    }
}

@Composable
fun VoiceScreen(nav: NavController) {
    val ctx = LocalContext.current
    val lang = LocalSettings.current.lang
    val dir = remember { File(ctx.filesDir, "voice").also { it.mkdirs() } }
    var recs by remember { mutableStateOf<List<VoiceRec>>(emptyList()) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var current by remember { mutableStateOf<File?>(null) }
    var startedAt by remember { mutableLongStateOf(0L) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf<File?>(null) }
    var pos by remember { mutableLongStateOf(0L) }
    var rationale by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<File?>(null) }
    var deleting by remember { mutableStateOf<File?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }

    suspend fun reload() { recs = withContext(Dispatchers.IO) { voiceLoad(dir) } }
    LaunchedEffect(Unit) { reload() }

    fun stopPlayback() {
        try { player?.stop() } catch (e: Exception) { }
        try { player?.release() } catch (e: Exception) { }
        player = null
        playing = null
    }

    fun stopRecording(): Boolean {
        val r = recorder ?: return false
        val f = current
        var ok = true
        try { r.stop() } catch (e: RuntimeException) { ok = false }
        try { r.release() } catch (e: Exception) { }
        recorder = null
        current = null
        if (!ok && f != null) f.delete()
        return ok
    }

    fun startRecording() {
        msg = null
        stopPlayback()
        try {
            val f = File(dir, "voice-" + LocalDateTime.now(DHAKA).format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US)) + ".m4a")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(96000)
            r.setAudioSamplingRate(44100)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            current = f
            startedAt = System.currentTimeMillis()
            elapsed = 0L
        } catch (e: Exception) {
            msg = pick(lang, "Could not start recording. Another app may be using the microphone.", "রেকর্ডিং শুরু করা যায়নি। অন্য কোনো অ্যাপ মাইক্রোফোন ব্যবহার করতে পারে।")
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else denied = true
    }

    LaunchedEffect(recorder) {
        while (recorder != null) {
            elapsed = System.currentTimeMillis() - startedAt
            delay(250)
        }
    }
    LaunchedEffect(playing) {
        while (playing != null) {
            pos = try { player?.currentPosition?.toLong() ?: 0L } catch (e: Exception) { 0L }
            delay(200)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            try { recorder?.stop() } catch (e: Exception) { }
            try { recorder?.release() } catch (e: Exception) { }
            try { player?.release() } catch (e: Exception) { }
        }
    }

    val isRec = recorder != null
    ScrollScreen(title = pick(lang, "Voice Notes", "ভয়েস নোট"), onBack = { nav.popBackStack() }) {
        GlassCard(Modifier.fillMaxWidth(), accent = if (isRec) NovaColors.red else NovaColors.violet) {
            BigText(if (isRec) voiceClock(elapsed, lang) else Fmt.num(lang, "00:00"), if (isRec) NovaColors.red else NovaColors.violet, 44)
            if (!isRec) NovaButton(pick(lang, "Record", "রেকর্ড করুন"), {
                if (utilHas(ctx, Manifest.permission.RECORD_AUDIO)) startRecording() else rationale = true
            }, Modifier.fillMaxWidth().height(56.dp))
            else NovaButton(pick(lang, "Stop and save", "থামিয়ে সংরক্ষণ করুন"), {
                val ok = stopRecording()
                msg = if (ok) pick(lang, "Saved.", "সংরক্ষিত হয়েছে।") else pick(lang, "Recording was too short to save.", "রেকর্ডিং খুব ছোট, সংরক্ষণ হয়নি।")
            }, Modifier.fillMaxWidth().height(56.dp), color = NovaColors.red)
            MutedText(pick(lang, "Recordings stay on this phone, inside NOVA ONE. If you leave this screen, the recording stops and is saved.", "রেকর্ডিং এই ফোনে NOVA ONE এর ভেতরেই থাকে। স্ক্রিন ছেড়ে গেলে রেকর্ডিং থেমে সংরক্ষিত হয়।"))
        }
        if (msg != null) GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) { Text(msg ?: "") }
        if (denied) GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) {
            MutedText(pick(lang, "Microphone permission is off. Turn it on in App info to record.", "মাইক্রোফোনের অনুমতি বন্ধ। রেকর্ড করতে App info থেকে চালু করুন।"))
            NovaButton(pick(lang, "Open App info", "App info খুলুন"), { utilOpenAppSettings(ctx) }, Modifier.fillMaxWidth(), tonal = true)
        }
        if (recs.isEmpty() && !isRec) GlassCard(Modifier.fillMaxWidth()) { EmptyNote(pick(lang, "No recordings yet.", "এখনো কোনো রেকর্ডিং নেই।")) }
        for (v in recs) {
            val f = v.file
            val z = Instant.ofEpochMilli(f.lastModified()).atZone(DHAKA)
            val isPlaying = playing?.path == f.path
            GlassCard(Modifier.fillMaxWidth(), accent = if (isPlaying) NovaColors.green else null, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = {
                        if (isPlaying) stopPlayback() else {
                            stopPlayback()
                            try {
                                val mp = MediaPlayer()
                                mp.setDataSource(f.path)
                                mp.prepare()
                                mp.setOnCompletionListener { playing = null; try { it.release() } catch (e: Exception) { }; player = null }
                                mp.start()
                                player = mp
                                playing = f
                                pos = 0L
                            } catch (e: Exception) {
                                msg = pick(lang, "Could not play this recording.", "রেকর্ডিংটি চালানো যায়নি।")
                            }
                        }
                    }) { Icon(if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = null, tint = NovaColors.violet) }
                    Column(Modifier.weight(1f)) {
                        Text(f.nameWithoutExtension, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        MutedText(Fmt.dayMonth(z.toLocalDate(), lang) + " " + Bn.weekday(z.toLocalDate()) + ", " + Fmt.time(z.toLocalTime(), lang) + " · " + voiceClock(v.durMs, lang) + " · " + utilBytes(f.length(), lang))
                    }
                }
                if (isPlaying && v.durMs > 0) Meter(pos.toFloat() / v.durMs.toFloat(), NovaColors.green)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NovaButton(pick(lang, "Share", "শেয়ার"), { utilShareFile(ctx, f, "audio/mp4", "NOVA ONE") }, Modifier.weight(1f), tonal = true)
                    NovaButton(pick(lang, "Rename", "নাম"), { renaming = f }, Modifier.weight(1f), tonal = true)
                    NovaButton(pick(lang, "Delete", "মুছুন"), { deleting = f }, Modifier.weight(1f), tonal = true)
                }
            }
        }
    }

    if (rationale) ConfirmDialog(
        pick(lang, "Allow microphone?", "মাইক্রোফোনের অনুমতি দেবেন?"),
        pick(lang, "NOVA ONE needs the microphone only to record the voice notes you start. Audio is saved on this phone and is never uploaded.", "NOVA ONE শুধু আপনার শুরু করা ভয়েস নোট রেকর্ড করতে মাইক্রোফোন ব্যবহার করে। অডিও ফোনেই থাকে, আপলোড হয় না।"),
        pick(lang, "Continue", "চালিয়ে যান"),
        onConfirm = { rationale = false; permLauncher.launch(Manifest.permission.RECORD_AUDIO) },
        onDismiss = { rationale = false }
    )
    val rn = renaming
    if (rn != null) {
        var name by remember(rn) { mutableStateOf(rn.nameWithoutExtension) }
        NovaDialog(pick(lang, "Rename", "নাম বদল"), { renaming = null }, pick(lang, "Save", "সংরক্ষণ"), {
            val n = name.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
            if (n.isNotEmpty() && !File(dir, "$n.m4a").exists()) {
                if (playing?.path == rn.path) stopPlayback()
                rn.renameTo(File(dir, "$n.m4a"))
            }
            renaming = null
            recs = voiceLoad(dir)
        }, confirmEnabled = name.isNotBlank()) { NovaField(name, { name = it }, pick(lang, "Name", "নাম")) }
    }
    val dl = deleting
    if (dl != null) ConfirmDialog(pick(lang, "Delete this recording?", "রেকর্ডিংটি মুছবেন?"), dl.nameWithoutExtension, pick(lang, "Delete", "মুছুন"),
        onConfirm = {
            if (playing?.path == dl.path) stopPlayback()
            dl.delete()
            deleting = null
            recs = voiceLoad(dir)
        }, onDismiss = { deleting = null })
}
