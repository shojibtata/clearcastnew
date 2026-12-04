package com.novaone.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.novaone.app.core.Fmt
import java.io.File
import java.util.Locale

internal fun utilHas(ctx: Context, perm: String): Boolean =
    ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED

internal fun utilActivity(ctx: Context): Activity? {
    var c: Context = ctx
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

internal fun utilStart(ctx: Context, intent: Intent): Boolean {
    return try {
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        false
    }
}

internal fun utilOpenAppSettings(ctx: Context) {
    utilStart(ctx, Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
}

/** Share a file that lives under cacheDir / filesDir / externalFilesDir through the app FileProvider. */
internal fun utilShareFile(ctx: Context, file: File, mime: String, title: String): Boolean {
    return try {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        utilStart(ctx, Intent.createChooser(send, title))
    } catch (e: Exception) {
        false
    }
}

internal fun utilOpenFile(ctx: Context, file: File, mime: String): Boolean {
    return try {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        utilStart(ctx, view)
    } catch (e: Exception) {
        false
    }
}

internal fun utilBytes(b: Long, lang: String): String {
    val v = b.toDouble()
    val s = when {
        v >= 1024.0 * 1024 * 1024 -> String.format(Locale.US, "%.2f GB", v / (1024.0 * 1024 * 1024))
        v >= 1024.0 * 1024 -> String.format(Locale.US, "%.1f MB", v / (1024.0 * 1024))
        v >= 1024.0 -> String.format(Locale.US, "%.0f KB", v / 1024.0)
        else -> "$b B"
    }
    return Fmt.num(lang, s)
}

internal fun utilMime(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when (ext) {
        "pdf" -> "application/pdf"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "m4a" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "mp4" -> "video/mp4"
        "txt", "csv" -> "text/plain"
        "zip" -> "application/zip"
        else -> "*/*"
    }
}
