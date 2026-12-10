package com.cyberlab.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberlab.app.core.Accent
import com.cyberlab.app.core.Severity
import com.cyberlab.app.core.ThemeMode

/** The whole visual language in one place: obsidian void, hairline steel, neon accents. */
object Cyber {
    val Void = Color(0xFF05070A)
    val VoidDeep = Color(0xFF020405)
    val Panel = Color(0xFF0B1016)
    val PanelHigh = Color(0xFF111A24)
    val Line = Color(0xFF1B2836)
    val LineSoft = Color(0xFF141E28)
    val Text = Color(0xFFDCE7F3)
    val Muted = Color(0xFF7C8CA0)
    val Dim = Color(0xFF55647A)

    val Cyan = Color(0xFF22D3EE)
    val Emerald = Color(0xFF34D399)
    val Crimson = Color(0xFFFB7185)
    val Amber = Color(0xFFFBBF24)

    /** The brighter neon pair used by the NEON skin, the icon and the emblem. */
    val NeonCyan = Color(0xFF00F0FF)
    val NeonEmerald = Color(0xFF00FF9D)

    val Card = RoundedCornerShape(18.dp)
    val CardSmall = RoundedCornerShape(12.dp)
    val Pill = RoundedCornerShape(50)

    val background = Brush.verticalGradient(listOf(Void, VoidDeep, Void))

    fun background(mode: ThemeMode): Brush = when (mode) {
        ThemeMode.VOID -> Brush.verticalGradient(listOf(Void, VoidDeep, Void))
        ThemeMode.NEON -> Brush.verticalGradient(
            listOf(Color(0xFF06121A), VoidDeep, Color(0xFF04121A)),
        )
    }

    fun panelBrush(): Brush = Brush.verticalGradient(listOf(PanelHigh, Panel))
}

/** Skin-dependent accent, provided at the root; components read it by default. */
val LocalAccent = staticCompositionLocalOf { Cyber.Cyan }
val LocalThemeMode = staticCompositionLocalOf { ThemeMode.VOID }

fun accentFor(mode: ThemeMode): Color = when (mode) {
    ThemeMode.VOID -> Cyber.Cyan
    ThemeMode.NEON -> Cyber.NeonCyan
}

fun secondaryFor(mode: ThemeMode): Color = when (mode) {
    ThemeMode.VOID -> Cyber.Emerald
    ThemeMode.NEON -> Cyber.NeonEmerald
}

fun Accent.tint(): Color = when (this) {
    Accent.CYAN -> Cyber.Cyan
    Accent.EMERALD -> Cyber.Emerald
    Accent.CRIMSON -> Cyber.Crimson
    Accent.AMBER -> Cyber.Amber
}

fun Severity.tint(): Color = when (this) {
    Severity.INFO -> Cyber.Muted
    Severity.OK -> Cyber.Emerald
    Severity.WARN -> Cyber.Amber
    Severity.CRITICAL -> Cyber.Crimson
}

/** Fixed technical tags: never translated, always LTR. */
fun Severity.label(): String = when (this) {
    Severity.INFO -> "INFO"
    Severity.OK -> "OK"
    Severity.WARN -> "WARN"
    Severity.CRITICAL -> "CRIT"
}

/** Telemetry is monospace, body copy is the platform sans; both tuned for 375dp width. */
object CyberType {
    val mono = androidx.compose.ui.text.font.FontFamily.Monospace
    val body = androidx.compose.ui.text.font.FontFamily.SansSerif
    val titleSize = 19.sp
    val sectionSize = 12.sp
    val monoSize = 11.5.sp
    val bodySize = 13.sp
}

@Composable
fun CyberLabTheme(content: @Composable () -> Unit) {
    content()
}
