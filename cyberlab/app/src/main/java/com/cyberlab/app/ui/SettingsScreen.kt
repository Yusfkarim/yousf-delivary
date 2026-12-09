package com.cyberlab.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberlab.app.BuildConfig
import com.cyberlab.app.core.AppGraph
import com.cyberlab.app.core.ThemeMode
import com.cyberlab.app.core.Validate
import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.Lang
import com.cyberlab.app.i18n.LocalStrings

@Composable
fun SettingsScreen(
    graph: AppGraph,
    lang: Lang,
    theme: ThemeMode,
    onLanguage: (Lang) -> Unit,
    onTheme: (ThemeMode) -> Unit,
) {
    val s = LocalStrings.current
    val runtime by graph.runtime.status.collectAsState()
    val archive by graph.sessions.archive.collectAsState()
    var notice by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { SectionTitle(s[K.setTitle]) }

        // ---- language ------------------------------------------------------
        item {
            GlassPanel(accent = LocalAccent.current) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Emblem(size = 40.dp, primary = LocalAccent.current)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = s[K.appName],
                            color = Cyber.Text,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = s[K.appLatin] + " · " + s.f(K.setVersion, BuildConfig.VERSION_NAME),
                            color = Cyber.Dim,
                            fontSize = 10.sp,
                            fontFamily = CyberType.mono,
                        )
                    }
                    StatusBadge(
                        text = s.f(K.telSessionsShort, archive.size),
                        color = LocalAccent.current,
                        dot = false,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = s[K.setLanguage],
                    color = Cyber.Dim,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = CyberType.mono,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Lang.entries.forEach { option ->
                        OptionPill(
                            text = option.native,
                            active = option == lang,
                            onClick = { onLanguage(option) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                HintText(s[K.setLanguageHint], Cyber.Dim)
            }
        }

        // ---- theme ---------------------------------------------------------
        item {
            GlassPanel(accent = Cyber.Emerald) {
                Text(
                    text = s[K.setTheme],
                    color = Cyber.Dim,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = CyberType.mono,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptionPill(
                        text = s[K.themeVoid],
                        active = theme == ThemeMode.VOID,
                        onClick = { onTheme(ThemeMode.VOID) },
                        accent = Cyber.Cyan,
                    )
                    OptionPill(
                        text = s[K.themeNeon],
                        active = theme == ThemeMode.NEON,
                        onClick = { onTheme(ThemeMode.NEON) },
                        accent = Cyber.NeonCyan,
                    )
                }
                Spacer(Modifier.height(8.dp))
                HintText(s[K.setThemeHint], Cyber.Dim)
            }
        }

        // ---- runtime -------------------------------------------------------
        item {
            GlassPanel(accent = Cyber.Amber) {
                Text(
                    text = s[K.setRuntime],
                    color = Cyber.Text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = CyberType.mono,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = runtime.message(s),
                    color = Cyber.Muted,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    fontFamily = CyberType.mono,
                    maxLines = 3,
                )
                Spacer(Modifier.height(8.dp))
                HintText(s[K.setRuntimeHint], Cyber.Dim)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton(
                        text = s[K.setReset],
                        color = Cyber.Crimson,
                        compact = true,
                        onClick = {
                            graph.runtime.reset()
                            notice = s[K.bsResetDone]
                        },
                    )
                }
                notice?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "› $message",
                        color = Cyber.Amber,
                        fontSize = 10.5.sp,
                        fontFamily = CyberType.mono,
                    )
                }
            }
        }

        // ---- safety --------------------------------------------------------
        item {
            GlassPanel(accent = Cyber.Crimson) {
                Text(
                    text = s[K.setSafety],
                    color = Cyber.Text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = CyberType.mono,
                )
                Spacer(Modifier.height(6.dp))
                HintText(s[K.setSafetyBody], Cyber.Muted)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = s[K.setAllowList],
                    color = Cyber.Dim,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = CyberType.mono,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = Validate.ALLOWED_BINARIES.sorted().joinToString("  "),
                    color = Cyber.Muted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                    fontFamily = CyberType.mono,
                )
            }
        }

        // ---- about ---------------------------------------------------------
        item {
            GlassPanel(accent = Cyber.Cyan) {
                Text(
                    text = s[K.setAbout],
                    color = Cyber.Text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = CyberType.mono,
                )
                Spacer(Modifier.height(6.dp))
                HintText(s[K.setAboutBody], Cyber.Muted)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "${s[K.appLatin].lowercase()} ${BuildConfig.VERSION_NAME} · " +
                        "${Validate.ALLOWED_BINARIES.size} ${s[K.setAllowList].lowercase()}",
                    color = Cyber.Dim,
                    fontSize = 9.5.sp,
                    fontFamily = CyberType.mono,
                )
            }
        }
    }
}

@Composable
private fun OptionPill(
    text: String,
    active: Boolean,
    onClick: () -> Unit,
    accent: androidx.compose.ui.graphics.Color = LocalAccent.current,
) {
    Box(
        modifier = Modifier
            .clip(Cyber.Pill)
            .background(if (active) accent.copy(alpha = 0.18f) else Cyber.VoidDeep)
            .border(1.dp, if (active) accent.copy(alpha = 0.6f) else Cyber.Line, Cyber.Pill)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (active) accent else Cyber.Muted,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            fontFamily = CyberType.body,
            maxLines = 1,
        )
    }
}
