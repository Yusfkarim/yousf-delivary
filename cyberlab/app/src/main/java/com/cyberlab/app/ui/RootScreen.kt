package com.cyberlab.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberlab.app.BuildConfig
import com.cyberlab.app.core.AppGraph
import com.cyberlab.app.core.Fmt
import com.cyberlab.app.core.RuntimePhase
import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.Lang
import com.cyberlab.app.i18n.LocalLang
import com.cyberlab.app.i18n.LocalStrings
import com.cyberlab.app.i18n.stringsFor
import kotlinx.coroutines.delay

private data class NavEntry(val key: K, val icon: ImageVector)

@Composable
fun RootScreen(graph: AppGraph) {

    var lang by remember { mutableStateOf(graph.settings.loadLang()) }
    var theme by remember { mutableStateOf(graph.settings.loadTheme()) }
    val s = remember(lang) { stringsFor(lang) }
    var tab by rememberSaveable { mutableStateOf(0) }

    val runtime by graph.runtime.status.collectAsState()
    val archive by graph.sessions.archive.collectAsState()
    val launchedAt = remember { System.currentTimeMillis() }

    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            now = System.currentTimeMillis()
        }
    }

    val entries = remember {
        listOf(
            NavEntry(K.tabTerm, Icons.Filled.PlayArrow),
            NavEntry(K.tabActions, Icons.Filled.Menu),
            NavEntry(K.tabReports, Icons.Filled.Share),
            NavEntry(K.tabGuide, Icons.Filled.Warning),
            NavEntry(K.tabSettings, Icons.Filled.Settings),
        )
    }

    CompositionLocalProvider(
        LocalLang provides lang,
        LocalStrings provides s,
        LocalAccent provides accentFor(theme),
        LocalThemeMode provides theme,
        LocalLayoutDirection provides if (lang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
    ) {
        Scaffold(
            containerColor = Cyber.Void,
            bottomBar = {
                CyberNavBar(entries = entries, selected = tab, onSelect = { tab = it })
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Cyber.background(theme))
                    .scanlines(alpha = if (theme == com.cyberlab.app.core.ThemeMode.NEON) 0.06f else 0.035f)
                    .padding(padding),
            ) {
                TopStrip(
                    phase = runtime.phase,
                    language = lang,
                    onLanguage = { picked ->
                        if (picked != lang) {
                            lang = picked
                            graph.settings.saveLang(picked)
                        }
                    },
                    sessions = archive.size,
                    elapsed = Fmt.duration(now - launchedAt),
                )
                Box(Modifier.fillMaxSize()) {
                    when (tab) {
                        0 -> TerminalScreen(
                            graph = graph,
                            onOpenGuide = { tab = 3 },
                        )
                        1 -> ActionsScreen(
                            graph = graph,
                            onOpenTerminal = { tab = 0 },
                            onOpenGuide = { tab = 3 },
                        )
                        2 -> ReportsScreen(graph)
                        3 -> GuideScreen(graph)
                        else -> SettingsScreen(
                            graph = graph,
                            lang = lang,
                            theme = theme,
                            onLanguage = { picked ->
                                lang = picked
                                graph.settings.saveLang(picked)
                            },
                            onTheme = { picked ->
                                theme = picked
                                graph.settings.saveTheme(picked)
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Brand row: emblem, localised name, runtime led, and the live telemetry line. */
@Composable
private fun TopStrip(
    phase: RuntimePhase,
    language: Lang,
    onLanguage: (Lang) -> Unit,
    sessions: Int,
    elapsed: String,
) {
    val s = LocalStrings.current
    val accent = LocalAccent.current
    val (led, label) = when (phase) {
        RuntimePhase.READY -> Cyber.Emerald to s[K.stReady]
        RuntimePhase.WORKING -> Cyber.Cyan to s[K.stWorking]
        RuntimePhase.FAILED -> Cyber.Crimson to s[K.stFailed]
        RuntimePhase.NOT_READY -> Cyber.Amber to s[K.stNotReady]
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Emblem(size = 26.dp, primary = accent)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = s[K.appName],
                    color = Cyber.Text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.2.sp,
                    maxLines = 1,
                )
                Text(
                    text = s[K.brandTagline] + " · " + s[K.versionPrefix] + BuildConfig.VERSION_NAME,
                    color = Cyber.Dim,
                    fontSize = 8.5.sp,
                    fontFamily = CyberType.mono,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(6.dp))
            StatusBadge(text = label, color = led, dot = true)
        }

        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            LangPills(current = language, onSelect = onLanguage)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(5.dp)
                    .clip(Cyber.Pill)
                    .background(led),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = s.f(K.telSessions, sessions) + " · " + elapsed,
                color = Cyber.Dim,
                fontSize = 9.sp,
                fontFamily = CyberType.mono,
                maxLines = 1,
            )
        }
    }
    Hairline()
}

@Composable
private fun CyberNavBar(
    entries: List<NavEntry>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val s = LocalStrings.current
    val accent = LocalAccent.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Cyber.Void)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        entries.forEachIndexed { index, entry ->
            val active = index == selected
            val tint: Color = if (active) accent else Cyber.Dim
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(Cyber.CardSmall)
                    .background(
                        if (active) Brush.verticalGradient(
                            listOf(accent.copy(alpha = 0.16f), accent.copy(alpha = 0.02f)),
                        ) else Brush.verticalGradient(listOf(Cyber.Panel, Cyber.Panel)),
                    )
                    .border(
                        1.dp,
                        if (active) accent.copy(alpha = 0.45f) else Cyber.Line,
                        Cyber.CardSmall,
                    )
                    .clickable { onSelect(index) }
                    .padding(vertical = 7.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = entry.icon,
                    contentDescription = s[entry.key],
                    tint = tint,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = s[entry.key],
                    color = tint,
                    fontSize = 8.5.sp,
                    letterSpacing = 0.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    fontFamily = CyberType.mono,
                    maxLines = 1,
                )
            }
        }
    }
}
