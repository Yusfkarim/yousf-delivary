package com.cyberlab.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.Lang
import com.cyberlab.app.i18n.LocalStrings

/** Frosted obsidian slab with a hairline steel border and a faint accent edge. */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    accent: Color = LocalAccent.current,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val base = modifier
        .fillMaxWidth()
        .clip(Cyber.Card)
        .background(Cyber.panelBrush())
        .drawBehind {
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(accent.copy(alpha = 0.55f), Color.Transparent),
                ),
                start = Offset(0f, 0f),
                end = Offset(size.width * 0.5f, 0f),
                strokeWidth = 1.4.dp.toPx(),
            )
        }
        .border(1.dp, Cyber.Line, Cyber.Card)
    val interactive = if (onClick != null) base.clickable { onClick() } else base
    Column(interactive.padding(padding)) { content() }
}

@Composable
fun StatusBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    dot: Boolean = true,
) {
    Row(
        modifier = modifier
            .clip(Cyber.Pill)
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.35f), Cyber.Pill)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(Cyber.Pill)
                    .background(color),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            letterSpacing = 0.6.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = CyberType.mono,
            maxLines = 1,
        )
    }
}

@Composable
fun NeonButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = LocalAccent.current,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    val alpha = if (enabled) 1f else 0.35f
    Box(
        modifier = modifier
            .clip(Cyber.Pill)
            .background(
                Brush.verticalGradient(
                    listOf(color.copy(alpha = 0.22f * alpha), color.copy(alpha = 0.06f * alpha)),
                ),
            )
            .border(1.dp, color.copy(alpha = 0.55f * alpha), Cyber.Pill)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = if (compact) 11.dp else 18.dp, vertical = if (compact) 6.dp else 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = color.copy(alpha = alpha),
            fontSize = if (compact) 10.5.sp else 12.5.sp,
            letterSpacing = 0.4.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = CyberType.mono,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Cyber.Muted,
    compact: Boolean = false,
) {
    Box(
        modifier = modifier
            .clip(Cyber.Pill)
            .border(1.dp, Cyber.Line, Cyber.Pill)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = if (compact) 8.dp else 13.dp, vertical = if (compact) 5.dp else 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (enabled) color else color.copy(alpha = 0.4f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = CyberType.mono,
            maxLines = 1,
        )
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        color = Cyber.Dim,
        fontSize = 10.sp,
        letterSpacing = 1.2.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = CyberType.mono,
        modifier = modifier.padding(top = 14.dp, bottom = 8.dp, start = 2.dp),
    )
}

/** Labelled input used by presets, the bootstrap dialog and the terminal prompt. */
@Composable
fun CyberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    mono: Boolean = true,
    masked: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    Column(modifier.fillMaxWidth()) {
        Text(
            text = label.uppercase(),
            color = Cyber.Dim,
            fontSize = 9.5.sp,
            letterSpacing = 1.0.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = CyberType.mono,
            modifier = Modifier.padding(bottom = 5.dp),
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            textStyle = TextStyle(
                color = Cyber.Text,
                fontSize = if (mono) 12.5.sp else 13.sp,
                fontFamily = if (mono) CyberType.mono else CyberType.body,
            ),
            placeholder = {
                Text(
                    placeholder,
                    color = Cyber.Dim,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                )
            },
            visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            shape = Cyber.CardSmall,
            colors = fieldColors(),
        )
    }
}

@Composable
fun fieldColors() = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LocalAccent.current.copy(alpha = 0.7f),
    unfocusedBorderColor = Cyber.Line,
    cursorColor = LocalAccent.current,
    focusedContainerColor = Cyber.VoidDeep,
    unfocusedContainerColor = Cyber.VoidDeep,
    focusedTextColor = Cyber.Text,
    unfocusedTextColor = Cyber.Text,
)

/** key / value telemetry row. */
@Composable
fun KeyValueRow(key: String, value: String, valueColor: Color = Cyber.Text) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = key,
            color = Cyber.Dim,
            fontSize = 11.sp,
            fontFamily = CyberType.mono,
            modifier = Modifier.width(112.dp),
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            fontFamily = CyberType.mono,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Cyber.LineSoft),
    )
}

@Composable
fun SpacerSm() = Spacer(Modifier.height(8.dp))

@Composable
fun SpacerMd() = Spacer(Modifier.height(14.dp))

@Composable
fun HintText(text: String, color: Color = Cyber.Muted) {
    Text(
        text = text,
        color = color,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        fontFamily = CyberType.body,
    )
}

/** Row of evenly-spaced actions that never overflows 375dp. */
@Composable
fun ActionRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

/**
 * The brand mark: a shield traced around a terminal chevron. Drawn with vectors
 * so it stays crisp at 20dp in the header and at 96dp in SETUP.
 */
@Composable
fun Emblem(
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    primary: Color = LocalAccent.current,
    secondary: Color = Cyber.NeonEmerald,
) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.07f
        val shield = Path().apply {
            moveTo(w * 0.50f, h * 0.04f)
            lineTo(w * 0.93f, h * 0.24f)
            lineTo(w * 0.93f, h * 0.58f)
            quadraticBezierTo(w * 0.93f, h * 0.88f, w * 0.50f, h * 0.97f)
            quadraticBezierTo(w * 0.07f, h * 0.88f, w * 0.07f, h * 0.58f)
            lineTo(w * 0.07f, h * 0.24f)
            close()
        }
        drawPath(
            shield,
            Brush.linearGradient(listOf(primary.copy(alpha = 0.32f), secondary.copy(alpha = 0.10f))),
        )
        drawPath(shield, primary, style = Stroke(width = stroke, join = StrokeJoin.Round))

        val chevron = Path().apply {
            moveTo(w * 0.33f, h * 0.36f)
            lineTo(w * 0.50f, h * 0.50f)
            lineTo(w * 0.33f, h * 0.64f)
        }
        drawPath(
            chevron,
            secondary,
            style = Stroke(width = stroke * 0.95f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawLine(
            color = secondary,
            start = Offset(w * 0.57f, h * 0.64f),
            end = Offset(w * 0.71f, h * 0.64f),
            strokeWidth = stroke * 0.95f,
            cap = StrokeCap.Round,
        )
    }
}

/** EN · کوردی · العربية — always visible, always one tap away. */
@Composable
fun LangPills(
    current: Lang,
    onSelect: (Lang) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Lang.entries.forEach { lang ->
            val active = lang == current
            val tint = if (active) LocalAccent.current else Cyber.Dim
            Box(
                modifier = Modifier
                    .clip(Cyber.Pill)
                    .background(if (active) tint.copy(alpha = 0.16f) else Color.Transparent)
                    .border(1.dp, if (active) tint.copy(alpha = 0.55f) else Cyber.Line, Cyber.Pill)
                    .clickable { onSelect(lang) }
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = lang.native,
                    color = tint,
                    fontSize = 10.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    fontFamily = CyberType.body,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Copy affordance used by the terminal and the session list. */
@Composable
fun CopyChip(onCopy: () -> Unit, color: Color = Cyber.Muted, compact: Boolean = true) {
    val s = LocalStrings.current
    GhostButton(text = s[K.copy], onClick = onCopy, compact = compact, color = color)
}

/** Faint CRT scanlines; drawn over the void gradient, never over text contrast. */
fun Modifier.scanlines(color: Color = Cyber.NeonCyan, spacingDp: Float = 4f, alpha: Float = 0.045f): Modifier =
    drawBehind {
        val step = spacingDp * 3f
        var y = 0f
        while (y < size.height) {
            drawLine(
                color = color.copy(alpha = alpha),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1f,
            )
            y += step
        }
    }
