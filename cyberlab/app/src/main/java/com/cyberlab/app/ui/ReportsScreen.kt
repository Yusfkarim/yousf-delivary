package com.cyberlab.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberlab.app.core.AppGraph
import com.cyberlab.app.core.Fmt
import com.cyberlab.app.core.LiveSession
import com.cyberlab.app.core.ReportFormat
import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.LocalLang
import com.cyberlab.app.i18n.LocalStrings
import java.io.File
import java.util.Locale

@Composable
fun ReportsScreen(graph: AppGraph) {

    val s = LocalStrings.current
    val lang = LocalLang.current
    val clipboard = LocalClipboardManager.current

    val archive by graph.sessions.archive.collectAsState()
    val history by graph.sessions.history.collectAsState()
    var tick by remember { mutableStateOf(0) }
    val files = remember(tick) { graph.reports.list() }
    var notice by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { SectionTitle(s[K.repSessions]) }

        if (archive.isEmpty()) {
            item {
                GlassPanel(accent = Cyber.Muted) {
                    HintText(s[K.repNothing])
                }
            }
        }

        items(archive) { session ->
            SessionReportCard(
                session = session,
                onExport = { format ->
                    runCatching {
                        val file = graph.reports.export(session, format, lang, s)
                        graph.reports.share(file, s)
                        notice = s.f(K.repExported, file.name)
                        tick++
                    }.onFailure { notice = it.message ?: s[K.repFailed] }
                },
                onCopy = {
                    val payload = session.lines.value.joinToString("\n") { it.text }
                    if (payload.isNotBlank()) {
                        clipboard.setText(AnnotatedString(payload))
                        notice = s[K.repCopied]
                    }
                },
            )
        }

        if (history.isNotEmpty()) {
            item { SectionTitle(s[K.secHistory] + " · " + history.size) }
            items(history) { entry ->
                GlassPanel(accent = sessionColor(entry.state), padding = 10.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                color = Cyber.Muted,
                                fontSize = 11.sp,
                                fontFamily = CyberType.mono,
                                maxLines = 1,
                            )
                            Text(
                                text = Fmt.day(entry.startedAt) + " · " + Fmt.duration(entry.durationMs),
                                color = Cyber.Dim,
                                fontSize = 9.5.sp,
                                fontFamily = CyberType.mono,
                            )
                        }
                        StatusBadge(text = Fmt.state(entry.state, s), color = sessionColor(entry.state), dot = false)
                    }
                }
            }
        }

        item { SectionTitle(s[K.repFiles]) }

        if (files.isEmpty()) {
            item { HintText(s[K.repNoFiles], Cyber.Dim) }
        }

        items(files) { file ->
            FileRow(
                file = file,
                onShare = {
                    runCatching { graph.reports.share(file, s) }
                        .onFailure { notice = s.f(K.repCannotShare, file.name) }
                },
            )
        }

        item {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(
                    text = s[K.repClearHistory],
                    onClick = {
                        graph.sessions.clearHistory()
                        tick++
                        notice = s[K.repCleared]
                    },
                    color = Cyber.Crimson,
                )
            }
            notice?.let { message ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "› $message",
                    color = Cyber.Amber,
                    fontSize = 11.sp,
                    fontFamily = CyberType.mono,
                )
            }
        }
    }
}

@Composable
private fun SessionReportCard(session: LiveSession, onExport: (ReportFormat) -> Unit, onCopy: () -> Unit) {
    val s = LocalStrings.current
    val meta = session.meta.value
    val tint = sessionColor(meta.state)
    GlassPanel(accent = tint, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = meta.title,
                    color = Cyber.Text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = CyberType.mono,
                    maxLines = 1,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${Fmt.clock(meta.startedAt)} · ${Fmt.duration(meta.durationMs)} · " +
                        s.f(K.termLines, session.lines.value.size),
                    color = Cyber.Dim,
                    fontSize = 10.sp,
                    fontFamily = CyberType.mono,
                )
            }
            Spacer(Modifier.width(6.dp))
            StatusBadge(text = Fmt.state(meta.state, s), color = tint, dot = false)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReportFormat.entries.forEach { format ->
                GhostButton(
                    text = format.label.uppercase(Locale.US),
                    onClick = { onExport(format) },
                    compact = true,
                )
            }
            CopyChip(onCopy = onCopy, color = Cyber.Cyan)
        }
    }
}

@Composable
private fun FileRow(file: File, onShare: () -> Unit) {
    GlassPanel(accent = Cyber.Cyan, padding = 12.dp, onClick = onShare) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    color = Cyber.Text,
                    fontSize = 11.5.sp,
                    fontFamily = CyberType.mono,
                    maxLines = 1,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${Fmt.bytes(file.length())} · ${Fmt.day(file.lastModified())}",
                    color = Cyber.Dim,
                    fontSize = 10.sp,
                    fontFamily = CyberType.mono,
                )
            }
            Spacer(Modifier.width(6.dp))
            StatusBadge(text = file.extension.uppercase(Locale.US), color = Cyber.Cyan, dot = false)
        }
    }
}
