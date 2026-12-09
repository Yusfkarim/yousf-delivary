package com.cyberlab.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberlab.app.core.AppGraph
import com.cyberlab.app.core.LiveSession
import com.cyberlab.app.core.ReportFormat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReportsScreen(graph: AppGraph) {

    val archive by graph.sessions.archive.collectAsState()
    var tick by remember { mutableStateOf(0) }
    val files = remember(tick) { graph.reports.list() }
    var notice by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { SectionTitle("Sessions in this run") }

        if (archive.isEmpty()) {
            item {
                GlassPanel(accent = Cyber.Muted) {
                    HintText("Nothing to export yet — run an action, then come back.")
                }
            }
        }

        items(archive) { session ->
            SessionReportCard(
                session = session,
                onExport = { format ->
                    runCatching {
                        val file = graph.reports.export(session, format)
                        graph.reports.share(file)
                        notice = "exported ${file.name}"
                        tick++
                    }.onFailure { notice = it.message ?: "export failed" }
                },
            )
        }

        item { SectionTitle("Exported files") }

        if (files.isEmpty()) {
            item { HintText("No files yet. Reports land in the app's private folder and never touch the network.", Cyber.Dim) }
        }

        items(files) { file ->
            GlassPanel(accent = Cyber.Cyan, padding = 12.dp, onClick = {
                runCatching { graph.reports.share(file) }
                    .onFailure { notice = "cannot share ${file.name}" }
            }) {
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
                            text = "${humanSize(file.length())} · ${stamp(file.lastModified())}",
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

        item {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(
                    text = "CLEAR HISTORY",
                    onClick = {
                        graph.sessions.clearHistory()
                        notice = "history cleared"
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
private fun SessionReportCard(session: LiveSession, onExport: (ReportFormat) -> Unit) {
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
                    text = "${stamp(meta.startedAt)} · ${session.lines.value.size} lines",
                    color = Cyber.Dim,
                    fontSize = 10.sp,
                    fontFamily = CyberType.mono,
                )
            }
            StatusBadge(text = meta.state.name, color = tint, dot = false)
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
        }
    }
}

private fun stamp(millis: Long): String =
    SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(millis))

internal fun humanSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

internal fun shareFile(graph: AppGraph, file: File) {
    runCatching { graph.reports.share(file) }
}
