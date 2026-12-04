package com.novaone.app.ui.screens

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.novaone.app.core.pick
import com.novaone.app.ui.*
import java.io.File

private val GEN_TYPES = listOf("text", "url", "wifi", "phone", "sms", "email", "contact", "barcode")
private val GEN_BARS = listOf("CODE_128", "EAN_13", "EAN_8", "UPC_A", "CODE_39", "ITF")

private fun genEsc(s: String): String = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(":", "\\:").replace("\"", "\\\"")

private fun genBitmap(text: String, format: BarcodeFormat, w: Int, h: Int): Bitmap {
    val hints = HashMap<EncodeHintType, Any>()
    hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
    hints[EncodeHintType.MARGIN] = if (format == BarcodeFormat.QR_CODE) 2 else 10
    if (format == BarcodeFormat.QR_CODE) hints[EncodeHintType.ERROR_CORRECTION] = ErrorCorrectionLevel.M
    val m = MultiFormatWriter().encode(text, format, w, h, hints)
    val px = IntArray(m.width * m.height)
    for (y in 0 until m.height) for (x in 0 until m.width) px[y * m.width + x] = if (m.get(x, y)) AColor.BLACK else AColor.WHITE
    return Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888)
}

@Composable
fun QrGenScreen(nav: NavController) {
    val ctx = LocalContext.current
    val lang = LocalSettings.current.lang
    var type by remember { mutableStateOf("text") }
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var c by remember { mutableStateOf("") }
    var sec by remember { mutableIntStateOf(0) }
    var bar by remember { mutableStateOf("CODE_128") }
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var err by remember { mutableStateOf<String?>(null) }

    fun names(t: String) = when (t) {
        "text" -> pick(lang, "Text", "টেক্সট"); "url" -> pick(lang, "Link", "লিংক"); "wifi" -> "Wi-Fi"
        "phone" -> pick(lang, "Phone", "ফোন"); "sms" -> "SMS"; "email" -> pick(lang, "Email", "ইমেইল")
        "contact" -> pick(lang, "Contact", "কন্টাক্ট"); else -> pick(lang, "Barcode", "বারকোড")
    }

    fun payload(): String = when (type) {
        "wifi" -> "WIFI:T:" + (when (sec) { 0 -> "WPA"; 1 -> "WEP"; else -> "nopass" }) + ";S:" + genEsc(a) + ";" + (if (sec < 2) "P:" + genEsc(b) + ";" else "") + ";"
        "phone" -> "tel:" + a.trim()
        "sms" -> "SMSTO:" + a.trim() + ":" + b
        "email" -> "mailto:" + a.trim() + (if (b.isNotBlank() || c.isNotBlank()) "?subject=" + java.net.URLEncoder.encode(b, "UTF-8") + "&body=" + java.net.URLEncoder.encode(c, "UTF-8") else "")
        "contact" -> "BEGIN:VCARD\nVERSION:3.0\nFN:" + a + "\nTEL:" + b + "\nEMAIL:" + c + "\nEND:VCARD"
        else -> a
    }

    fun generate() {
        err = null
        val text = payload()
        if (a.isBlank()) { err = pick(lang, "Enter the content first.", "আগে তথ্য লিখুন।"); bmp = null; return }
        try {
            bmp = if (type == "barcode") {
                val f = BarcodeFormat.valueOf(bar)
                val digits = a.all { it.isDigit() }
                if ((bar == "EAN_13" || bar == "EAN_8" || bar == "UPC_A" || bar == "ITF") && !digits) throw IllegalArgumentException("digits")
                genBitmap(a, f, 900, 320)
            } else genBitmap(text, BarcodeFormat.QR_CODE, 800, 800)
        } catch (e: Exception) {
            bmp = null
            err = when (bar) {
                "EAN_13" -> pick(lang, "EAN-13 needs 12 digits (the 13th check digit is added) or 13 valid digits.", "EAN-13 এ ১২টি অঙ্ক লাগে (১৩তম চেক ডিজিট নিজে যোগ হয়) বা ১৩টি সঠিক অঙ্ক।")
                "EAN_8" -> pick(lang, "EAN-8 needs 7 digits (check digit added) or 8 valid digits.", "EAN-8 এ ৭টি অঙ্ক লাগে (চেক ডিজিট যোগ হয়) বা ৮টি সঠিক অঙ্ক।")
                "UPC_A" -> pick(lang, "UPC-A needs 11 digits (check digit added) or 12 valid digits.", "UPC-A এ ১১টি অঙ্ক লাগে (চেক ডিজিট যোগ হয়) বা ১২টি সঠিক অঙ্ক।")
                "ITF" -> pick(lang, "ITF needs an even number of digits.", "ITF এ জোড় সংখ্যক অঙ্ক লাগে।")
                else -> pick(lang, "This content cannot be encoded in this format.", "এই তথ্য এই ফরম্যাটে তৈরি করা যায়নি।")
            }
            if (type != "barcode") err = pick(lang, "This content is too long or invalid for a QR code.", "তথ্য খুব বড় বা QR কোডের জন্য অবৈধ।")
        }
    }

    ScrollScreen(title = pick(lang, "QR / Barcode Generator", "কিউআর / বারকোড তৈরি"), onBack = { nav.popBackStack() }) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (t in GEN_TYPES) Pill(names(t), type == t, { type = t; bmp = null; err = null })
        }
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.pink) {
            when (type) {
                "wifi" -> {
                    NovaField(a, { a = it }, pick(lang, "Network name (SSID)", "নেটওয়ার্কের নাম (SSID)"))
                    Segmented(listOf("WPA", "WEP", pick(lang, "Open", "খোলা")), sec, { sec = it })
                    if (sec < 2) NovaField(b, { b = it }, pick(lang, "Password", "পাসওয়ার্ড"))
                }
                "phone" -> NovaField(a, { a = it }, pick(lang, "Phone number", "ফোন নম্বর"), keyboard = KeyboardType.Phone)
                "sms" -> {
                    NovaField(a, { a = it }, pick(lang, "Phone number", "ফোন নম্বর"), keyboard = KeyboardType.Phone)
                    NovaField(b, { b = it }, pick(lang, "Message", "বার্তা"))
                }
                "email" -> {
                    NovaField(a, { a = it }, pick(lang, "Email address", "ইমেইল ঠিকানা"), keyboard = KeyboardType.Email)
                    NovaField(b, { b = it }, pick(lang, "Subject (optional)", "বিষয় (ঐচ্ছিক)"))
                    NovaField(c, { c = it }, pick(lang, "Message (optional)", "বার্তা (ঐচ্ছিক)"))
                }
                "contact" -> {
                    NovaField(a, { a = it }, pick(lang, "Name", "নাম"))
                    NovaField(b, { b = it }, pick(lang, "Phone", "ফোন"), keyboard = KeyboardType.Phone)
                    NovaField(c, { c = it }, pick(lang, "Email", "ইমেইল"), keyboard = KeyboardType.Email)
                }
                "barcode" -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (f in GEN_BARS) Pill(f.replace('_', '-'), bar == f, { bar = f; bmp = null; err = null }, color = NovaColors.teal)
                    }
                    NovaField(a, { a = it }, pick(lang, "Content", "তথ্য"))
                }
                else -> NovaField(a, { a = it }, if (type == "url") "https://…" else pick(lang, "Text", "টেক্সট"), singleLine = false)
            }
            NovaButton(pick(lang, "Generate", "তৈরি করুন"), { generate() }, Modifier.fillMaxWidth())
            if (err != null) Text(err ?: "", color = NovaColors.red)
        }
        val bm = bmp
        if (bm != null) {
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.teal) {
                Image(bm.asImageBitmap(), contentDescription = null, Modifier.fillMaxWidth().heightIn(max = 340.dp).align(Alignment.CenterHorizontally), contentScale = ContentScale.Fit)
                NovaButton(pick(lang, "Share image", "ছবি শেয়ার"), {
                    try {
                        val f = File(ctx.cacheDir, "code.png")
                        f.outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        utilShareFile(ctx, f, "image/png", "NOVA ONE")
                    } catch (e: Exception) { ctx.toast(pick(lang, "Could not share.", "শেয়ার করা যায়নি।")) }
                }, Modifier.fillMaxWidth())
                NovaButton(pick(lang, "Save to Pictures", "পিকচার্সে সংরক্ষণ"), {
                    if (Build.VERSION.SDK_INT < 29) {
                        ctx.toast(pick(lang, "Saving needs Android 10+. Use Share instead.", "সংরক্ষণে অ্যান্ড্রয়েড ১০+ লাগে। শেয়ার ব্যবহার করুন।"))
                    } else try {
                        val v = ContentValues().apply {
                            put(MediaStore.Images.Media.DISPLAY_NAME, "NOVA-ONE-" + System.currentTimeMillis() + ".png")
                            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/NOVA ONE")
                        }
                        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)
                        if (uri != null) ctx.contentResolver.openOutputStream(uri)?.use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        ctx.toast(pick(lang, "Saved to Pictures/NOVA ONE", "Pictures/NOVA ONE এ সংরক্ষিত"))
                    } catch (e: Exception) { ctx.toast(pick(lang, "Could not save.", "সংরক্ষণ করা যায়নি।")) }
                }, Modifier.fillMaxWidth(), tonal = true)
            }
        }
    }
}
