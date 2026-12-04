package com.novaone.app.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import com.novaone.app.core.Bn
import com.novaone.app.core.DHAKA
import com.novaone.app.core.Fmt
import com.novaone.app.core.pick
import com.novaone.app.ui.*
import java.io.File
import java.time.Instant

private fun fileIcon(f: File): Pair<ImageVector, Color> {
    if (f.isDirectory) return Icons.Filled.Folder to NovaColors.gold
    return when (f.extension.lowercase()) {
        "jpg", "jpeg", "png", "gif", "webp", "heic", "bmp" -> Icons.Filled.Image to NovaColors.pink
        "mp4", "mkv", "mov", "avi", "3gp", "webm" -> Icons.Filled.Movie to NovaColors.violet
        "mp3", "m4a", "aac", "wav", "ogg", "flac", "opus" -> Icons.Filled.MusicNote to NovaColors.cyan
        "pdf" -> Icons.Filled.PictureAsPdf to NovaColors.red
        "apk" -> Icons.Filled.Android to NovaColors.green
        else -> Icons.Filled.Description to NovaColors.blue
    }
}

@Suppress("DEPRECATION")
@Composable
fun FilesScreen(nav: NavController) {
    val ctx = LocalContext.current
    val lang = LocalSettings.current.lang
    val root = remember { Environment.getExternalStorageDirectory() }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val allFiles = remember(tick) { Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager() }

    var dir by remember { mutableStateOf(root) }
    var sort by remember { mutableIntStateOf(0) }
    var hidden by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf<File?>(null) }
    var renaming by remember { mutableStateOf<File?>(null) }
    var deleting by remember { mutableStateOf<File?>(null) }
    var info by remember { mutableStateOf<File?>(null) }
    var newFolder by remember { mutableStateOf(false) }

    BackHandler(enabled = dir.path != root.path) { dir = dir.parentFile ?: root }

    val all = remember(dir, sort, hidden, tick) {
        val raw = try { dir.listFiles()?.toList() } catch (e: Exception) { null } ?: emptyList()
        val vis = if (hidden) raw else raw.filter { !it.name.startsWith(".") }
        val cmp: Comparator<File> = when (sort) {
            1 -> compareByDescending<File> { it.lastModified() }
            2 -> compareByDescending<File> { if (it.isDirectory) -1L else it.length() }
            else -> compareBy<File> { it.name.lowercase() }
        }
        vis.sortedWith(compareByDescending<File> { it.isDirectory }.then(cmp))
    }
    val shown = remember(all, query) { if (query.isBlank()) all else all.filter { it.name.contains(query.trim(), ignoreCase = true) } }

    ScrollScreen(
        title = pick(lang, "File Manager", "ফাইল ম্যানেজার"),
        onBack = { if (dir.path != root.path) dir = dir.parentFile ?: root else nav.popBackStack() },
        fab = { AddFab { newFolder = true } }
    ) {
        if (!allFiles) {
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) {
                MutedText(pick(lang, "To browse all folders, allow All files access. Without it Android shows only part of the storage.", "সব ফোল্ডার দেখতে 'সব ফাইলের অ্যাক্সেস' দিন। না দিলে অ্যান্ড্রয়েড স্টোরেজের কিছু অংশই দেখায়।"))
                NovaButton(pick(lang, "Allow access", "অ্যাক্সেস দিন"), {
                    if (Build.VERSION.SDK_INT >= 30) {
                        val ok = utilStart(ctx, Intent(AndroidSettings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + ctx.packageName)))
                        if (!ok) utilStart(ctx, Intent(AndroidSettings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                }, Modifier.fillMaxWidth())
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(pick(lang, "Internal", "ইন্টারনাল"), dir.path == root.path, { dir = root })
            val names = listOf("Download" to pick(lang, "Downloads", "ডাউনলোড"), "DCIM" to "DCIM", "Pictures" to pick(lang, "Pictures", "ছবি"),
                "Documents" to pick(lang, "Documents", "ডকুমেন্ট"), "Music" to pick(lang, "Music", "গান"), "Movies" to pick(lang, "Movies", "মুভি"))
            for ((n, label) in names) {
                val d = File(root, n)
                if (d.isDirectory) Pill(label, dir.path == d.path, { dir = d }, color = NovaColors.cyan)
            }
        }
        Text(dir.path.removePrefix(root.path.substringBeforeLast('/')), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        NovaField(query, { query = it }, pick(lang, "Search in this folder", "এই ফোল্ডারে খুঁজুন"))
        Segmented(listOf(pick(lang, "Name", "নাম"), pick(lang, "Newest", "নতুন"), pick(lang, "Largest", "বড়")), sort, { sort = it })
        SwitchRow(pick(lang, "Show hidden files", "লুকানো ফাইল দেখান"), hidden, { hidden = it })
        if (dir.path != root.path) NovaButton(pick(lang, "Up one folder", "উপরের ফোল্ডারে"), { dir = dir.parentFile ?: root }, Modifier.fillMaxWidth(), tonal = true)

        if (shown.isEmpty()) GlassCard(Modifier.fillMaxWidth()) { EmptyNote(pick(lang, "This folder is empty or cannot be read.", "ফোল্ডারটি খালি বা পড়া যাচ্ছে না।")) }
        for (f in shown.take(300)) {
            val (icon, tint) = fileIcon(f)
            GlassCard(Modifier.fillMaxWidth().clickable {
                if (f.isDirectory) { dir = f; query = "" }
                else if (!utilOpenFile(ctx, f, utilMime(f.name))) ctx.toast(pick(lang, "No app can open this file.", "এই ফাইল খোলার অ্যাপ নেই।"))
            }, padding = 10.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(icon, null, tint = tint)
                    Column(Modifier.weight(1f)) {
                        Text(f.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val z = Instant.ofEpochMilli(f.lastModified()).atZone(DHAKA)
                        val sub = if (f.isDirectory) nn(f.list()?.size ?: 0) + pick(lang, " items", "টি আইটেম") else utilBytes(f.length(), lang)
                        MutedText(sub + " · " + Fmt.dayMonth(z.toLocalDate(), lang) + " " + Bn.weekday(z.toLocalDate()))
                    }
                    IconButton(onClick = { sel = f }) { Icon(Icons.Filled.MoreVert, contentDescription = null) }
                }
            }
        }
        if (shown.size > 300) MutedText(pick(lang, "Showing the first 300 items. Use search to narrow down.", "প্রথম ৩০০টি আইটেম দেখানো হচ্ছে। সীমিত করতে সার্চ করুন।"))
    }

    val s = sel
    if (s != null) {
        NovaDialog(s.name, { sel = null }, pick(lang, "Close", "বন্ধ"), { sel = null }) {
            if (s.isFile) {
                NovaButton(pick(lang, "Open", "খুলুন"), { sel = null; if (!utilOpenFile(ctx, s, utilMime(s.name))) ctx.toast(pick(lang, "No app can open this file.", "এই ফাইল খোলার অ্যাপ নেই।")) }, Modifier.fillMaxWidth(), tonal = true)
                NovaButton(pick(lang, "Share", "শেয়ার"), { sel = null; if (!utilShareFile(ctx, s, utilMime(s.name), "NOVA ONE")) ctx.toast(pick(lang, "Could not share.", "শেয়ার করা যায়নি।")) }, Modifier.fillMaxWidth(), tonal = true)
            }
            NovaButton(pick(lang, "Rename", "নাম বদল"), { renaming = s; sel = null }, Modifier.fillMaxWidth(), tonal = true)
            NovaButton(pick(lang, "Details", "বিবরণ"), { info = s; sel = null }, Modifier.fillMaxWidth(), tonal = true)
            NovaButton(pick(lang, "Delete", "মুছুন"), { deleting = s; sel = null }, Modifier.fillMaxWidth(), tonal = true)
        }
    }
    val inf = info
    if (inf != null) NovaDialog(inf.name, { info = null }, "OK", { info = null }) {
        Text(inf.path)
        if (inf.isFile) Text(pick(lang, "Size: ", "আকার: ") + utilBytes(inf.length(), lang))
        val z = Instant.ofEpochMilli(inf.lastModified()).atZone(DHAKA)
        Text(pick(lang, "Modified: ", "পরিবর্তন: ") + Fmt.date(z.toLocalDate(), lang) + " " + Bn.weekday(z.toLocalDate()) + ", " + Fmt.time(z.toLocalTime(), lang))
    }
    val rn = renaming
    if (rn != null) {
        var name by remember(rn) { mutableStateOf(rn.name) }
        NovaDialog(pick(lang, "Rename", "নাম বদল"), { renaming = null }, pick(lang, "Save", "সংরক্ষণ"), {
            val n = name.trim()
            val target = File(rn.parentFile, n)
            if (n.isEmpty() || n.contains('/')) ctx.toast(pick(lang, "Invalid name.", "নামটি সঠিক নয়।"))
            else if (target.exists()) ctx.toast(pick(lang, "That name already exists.", "এই নামে আগেই আছে।"))
            else if (!rn.renameTo(target)) ctx.toast(pick(lang, "Could not rename.", "নাম বদলানো যায়নি।"))
            renaming = null; tick++
        }, confirmEnabled = name.isNotBlank()) { NovaField(name, { name = it }, pick(lang, "Name", "নাম")) }
    }
    val dl = deleting
    if (dl != null) ConfirmDialog(pick(lang, "Delete?", "মুছবেন?"), dl.name + "\n" + pick(lang, "This cannot be undone.", "এটি ফেরানো যাবে না।") +
        (if (dl.isDirectory) "\n" + pick(lang, "Only empty folders can be deleted.", "শুধু খালি ফোল্ডার মোছা যায়।") else ""), pick(lang, "Delete", "মুছুন"),
        onConfirm = {
            val ok = try { if (dl.isDirectory) (dl.list()?.isEmpty() == true && dl.delete()) else dl.delete() } catch (e: Exception) { false }
            if (!ok) ctx.toast(pick(lang, "Could not delete.", "মোছা যায়নি।"))
            deleting = null; tick++
        }, onDismiss = { deleting = null })
    if (newFolder) {
        var name by remember { mutableStateOf("") }
        NovaDialog(pick(lang, "New folder", "নতুন ফোল্ডার"), { newFolder = false }, pick(lang, "Create", "তৈরি"), {
            val n = name.trim()
            if (n.isEmpty() || n.contains('/')) ctx.toast(pick(lang, "Invalid name.", "নামটি সঠিক নয়।"))
            else if (!File(dir, n).mkdirs()) ctx.toast(pick(lang, "Could not create the folder.", "ফোল্ডার তৈরি করা যায়নি।"))
            newFolder = false; tick++
        }, confirmEnabled = name.isNotBlank()) { NovaField(name, { name = it }, pick(lang, "Folder name", "ফোল্ডারের নাম")) }
    }
}
