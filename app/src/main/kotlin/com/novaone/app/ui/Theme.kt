package com.novaone.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novaone.app.data.Settings

object NovaColors {
    val violet = Color(0xFF7B5CFF)
    val cyan = Color(0xFF18C7F2)
    val pink = Color(0xFFFF5C93)
    val orange = Color(0xFFFF9F43)
    val green = Color(0xFF22C58B)
    val gold = Color(0xFFFFC53D)
    val red = Color(0xFFFF5470)
    val blue = Color(0xFF3D8BFF)
    val teal = Color(0xFF14B8A6)
    val lime = Color(0xFF9BE15D)

    /** Gain / loss colours (green up, red down — Dhaka Stock Exchange convention). */
    val up = Color(0xFF1FBF75)
    val down = Color(0xFFFF4D67)

    val palette = listOf(violet, cyan, pink, orange, green, gold, blue, teal, red, lime)

    fun change(v: Double): Color = if (v > 0.0) up else if (v < 0.0) down else Color(0xFF8E93A8)
}

val LocalDark = staticCompositionLocalOf { true }
val LocalLang = staticCompositionLocalOf { "bn" }
val LocalSettings = staticCompositionLocalOf { Settings() }

@Composable
fun NovaTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = when (settings.theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val scheme = if (dark) {
        darkColorScheme(
            primary = Color(0xFF9D86FF),
            onPrimary = Color(0xFF1B0F52),
            primaryContainer = Color(0xFF3A2A8A),
            onPrimaryContainer = Color(0xFFE6DEFF),
            secondary = Color(0xFF4FD8F7),
            onSecondary = Color(0xFF00323D),
            tertiary = Color(0xFFFF8DB3),
            onTertiary = Color(0xFF4A0F27),
            background = Color(0xFF0B0A24),
            onBackground = Color(0xFFF1F1FA),
            surface = Color(0xFF14153A),
            onSurface = Color(0xFFF1F1FA),
            surfaceVariant = Color(0xFF26294F),
            onSurfaceVariant = Color(0xFFC9CBE6),
            outline = Color(0xFF8588AE),
            error = Color(0xFFFF6B80)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF5B3DE0),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE6DEFF),
            onPrimaryContainer = Color(0xFF200C6B),
            secondary = Color(0xFF0A8FB0),
            onSecondary = Color.White,
            tertiary = Color(0xFFD63A73),
            onTertiary = Color.White,
            background = Color(0xFFF1EEFF),
            onBackground = Color(0xFF15152B),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF15152B),
            surfaceVariant = Color(0xFFE5E3F5),
            onSurfaceVariant = Color(0xFF45476A),
            outline = Color(0xFF7A7D9E),
            error = Color(0xFFC62848)
        )
    }
    CompositionLocalProvider(
        LocalDark provides dark,
        LocalLang provides settings.lang,
        LocalSettings provides settings
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Colourful aurora backdrop used when no weather scene is active. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val dark = LocalDark.current
    val base = if (dark) listOf(Color(0xFF0B0A24), Color(0xFF111440)) else listOf(Color(0xFFF1EEFF), Color(0xFFE3F3FF))
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(base))
            .drawBehind {
                val w = size.width
                val h = size.height
                val a1 = if (dark) 0.42f else 0.30f
                val a2 = if (dark) 0.30f else 0.26f
                val c1 = Offset(w * 0.10f, h * 0.08f)
                val c2 = Offset(w * 0.95f, h * 0.38f)
                val c3 = Offset(w * 0.25f, h * 0.92f)
                drawCircle(
                    Brush.radialGradient(listOf(NovaColors.violet.copy(alpha = a1), Color.Transparent), center = c1, radius = w * 0.95f),
                    radius = w * 0.95f, center = c1
                )
                drawCircle(
                    Brush.radialGradient(listOf(NovaColors.cyan.copy(alpha = a2), Color.Transparent), center = c2, radius = w * 0.85f),
                    radius = w * 0.85f, center = c2
                )
                drawCircle(
                    Brush.radialGradient(listOf(NovaColors.pink.copy(alpha = a2), Color.Transparent), center = c3, radius = w * 0.9f),
                    radius = w * 0.9f, center = c3
                )
            },
        content = content
    )
}

/**
 * The app's "liquid glass" surface: translucent body, soft sheen and a bright rim — readable on any
 * background (aurora or animated weather) in both light and dark themes.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    accent: Color? = null,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val dark = LocalDark.current
    val shape = RoundedCornerShape(26.dp)
    val body = if (dark) Color(0x8C12142E) else Color(0xB8FFFFFF)
    val sheen = if (dark) Brush.linearGradient(listOf(Color(0x26FFFFFF), Color(0x05FFFFFF)))
    else Brush.linearGradient(listOf(Color(0x59FFFFFF), Color(0x0DFFFFFF)))
    val rim = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = if (dark) 0.42f else 0.95f),
            Color.White.copy(alpha = if (dark) 0.06f else 0.25f),
            (accent ?: Color.White).copy(alpha = if (accent != null) 0.55f else if (dark) 0.14f else 0.45f)
        )
    )
    var m = modifier
        .clip(shape)
        .background(body)
        .background(sheen)
        .border(1.dp, rim, shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(modifier = m.padding(padding), content = content)
}
