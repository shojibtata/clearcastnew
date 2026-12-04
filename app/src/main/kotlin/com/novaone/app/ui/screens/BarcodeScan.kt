package com.novaone.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.google.mlkit.vision.barcode.common.Barcode
import com.novaone.app.core.pick
import com.novaone.app.ui.LocalSettings

@Composable
fun BarcodeScanScreen(nav: NavController) {
    val lang = LocalSettings.current.lang
    ScanBody(
        nav, pick(lang, "Barcode Scanner", "বারকোড স্ক্যানার"),
        intArrayOf(
            Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E,
            Barcode.FORMAT_CODE_128, Barcode.FORMAT_CODE_39, Barcode.FORMAT_CODE_93, Barcode.FORMAT_ITF, Barcode.FORMAT_CODABAR
        )
    )
}
