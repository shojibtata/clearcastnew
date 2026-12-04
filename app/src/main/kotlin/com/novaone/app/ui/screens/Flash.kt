package com.novaone.app.ui.screens

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.novaone.app.core.pick
import com.novaone.app.ui.*

@Composable
fun FlashScreen(nav: NavController) {
    val ctx = LocalContext.current
    val lang = LocalSettings.current.lang
    val cm = remember { ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager }
    val camId = remember {
        try {
            cm.cameraIdList.firstOrNull { id ->
                val ch = cm.getCameraCharacteristics(id)
                ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }
        } catch (e: Exception) {
            null
        }
    }
    var on by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    DisposableEffect(camId) {
        val cb = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == camId) on = enabled
            }
        }
        if (camId != null) {
            try { cm.registerTorchCallback(cb, null) } catch (e: Exception) { }
        }
        onDispose {
            try { cm.unregisterTorchCallback(cb) } catch (e: Exception) { }
            if (camId != null) try { cm.setTorchMode(camId, false) } catch (e: Exception) { }
        }
    }

    ScrollScreen(title = pick(lang, "Flashlight", "ফ্ল্যাশলাইট"), onBack = { nav.popBackStack() }) {
        if (camId == null) {
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) {
                Text(pick(lang, "This phone has no usable flash.", "এই ফোনে ব্যবহারযোগ্য ফ্ল্যাশ নেই।"))
            }
        } else {
            GlassCard(Modifier.fillMaxWidth(), accent = if (on) NovaColors.gold else NovaColors.blue, padding = 28.dp) {
                Icon(
                    if (on) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff, contentDescription = null,
                    tint = if (on) NovaColors.gold else NovaColors.blue, modifier = Modifier.size(120.dp).align(Alignment.CenterHorizontally)
                )
                Text(
                    if (on) pick(lang, "ON", "চালু") else pick(lang, "OFF", "বন্ধ"),
                    Modifier.align(Alignment.CenterHorizontally), style = androidx.compose.material3.MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(12.dp))
                NovaButton(
                    if (on) pick(lang, "Turn off", "বন্ধ করুন") else pick(lang, "Turn on", "চালু করুন"),
                    {
                        try { cm.setTorchMode(camId, !on); error = null }
                        catch (e: Exception) { error = pick(lang, "Cannot control the flash right now (another app may be using the camera).", "এখন ফ্ল্যাশ চালানো যাচ্ছে না (অন্য অ্যাপ ক্যামেরা ব্যবহার করছে হতে পারে)।") }
                    },
                    Modifier.fillMaxWidth().height(60.dp), color = if (on) NovaColors.orange else NovaColors.gold
                )
            }
            if (error != null) MutedText(error ?: "")
            MutedText(pick(lang, "The flashlight turns off when you leave this screen.", "এই স্ক্রিন ছাড়লে ফ্ল্যাশলাইট বন্ধ হয়ে যায়।"))
        }
    }
}
