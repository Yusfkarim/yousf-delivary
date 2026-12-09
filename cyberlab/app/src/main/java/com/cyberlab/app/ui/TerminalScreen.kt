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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberlab.app.core.ActionRunner
import com.cyberlab.app.core.AppGraph
import com.cyberlab.app.core.LineStream
import com.cyberlab.app.core.LiveSession
import com.cyberlab.app.core.ReportFormat
import com.cyberlab.app.core.RuntimePhase
import com.cyberlab.app.core.SessionLine
import com.cyberlab.app.core.SessionState
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
fun TerminalScreen(graph: AppGraph) {

    val runtime by graph.runtime.status.collectAsState()
    val session by graph.sessions.active.collectAsState()

    val emptyLines = remember { MutableStateFlow<List<SessionLine>>(emptyList()) }
    val lines by (session?.lines ?: emptyLines).collectAsState()

    var filter by remember { mutableStateOf("") }
    var custom by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    var showBootstrap by remember { mutableStateOf(false) }
    var exportOpen by remember { mutableStateOf(false) }

    val visible = remember(lines, filter) {
        val query = filter.trim()
        if (query.isEmpty()) lines else lines.filter { it.text.contains(query, ignoreCase = true) }
    }

    val listState = rememberLazyListState()
    val atBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            last == null || last.index >= info.totalItemsCount - 2
        }
    }
    LaunchedEffect(visible.size) {
        if (visible.isNotEmpty() && atBottom) {
            listState.animateScrollToItem(visible.lastIndex)
        }
    }

    val ready = runtime.phase == RuntimePhase.READY
    val running = session?.meta?.value?.state == SessionState.RUNNING

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {

        RuntimeCard(
            runtime = runtime,
            ready = ready,
            onInitialise = { showBootstrap = true },
            onGuide = { notice = "Open the GUIDE tab for the CVE-2023-45866 self-check." },
        )

        Spacer(Modifier.height(10.dp))

        // ---- session header + controls ------------------------------------
        GlassPanel(accent = Cyber.Cyan, padding = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = session?.meta?.value?.title ?: "no session yet",
                        color = Cyber.Text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = CyberType.mono,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = session?.let { "${it.meta.value.command}" } ?: "run an action from the ACTIONS tab",
                        color = Cyber.Dim,
                        fontSize = 10.sp,
                        fontFamily = CyberType.mono,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusBadge(
                    text = session?.meta?.value?.state?.name ?: "IDLE",
                    color = when (session?.meta?.value?.state) {
                        SessionState.RUNNING -> Cyber.Cyan
                        SessionState.DONE -> Cyber.Emerald
                        SessionState.FAILED -> Cyber.Crimson
                        SessionState.TIMEOUT -> Cyber.Amber
                        SessionState.STOPPED -> Cyber.Muted
                        null -> Cyber.Dim
                    },
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton(
                    text = "STOP",
                    onClick = { graph.sessions.stop() },
                    color = Cyber.Crimson,
                    enabled = running,
                    compact = true,
                )
                GhostButton(
                    text = "CLEAR",
                    onClick = {
                        graph.sessions.clearActive()
                        notice = null
                    },
                    enabled = !running && session != null,
                )
                Box {
                    GhostButton(
                        text = "EXPORT",
                        onClick = { exportOpen = true },
                        enabled = session != null,
                    )
                    DropdownMenu(
                        expanded = exportOpen,
                        onDismissRequest = { exportOpen = false },
                    ) {
                        ReportFormat.entries.forEach { format ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = format.label,
                                        fontFamily = CyberType.mono,
                                        fontSize = 12.sp,
                                        color = Cyber.Text,
                                    )
                                },
                                onClick = {
                                    exportOpen = false
                                    val target = session
                                    if (target != null) {
                                        runCatching {
                                            val file = graph.reports.export(target, format)
                                            graph.reports.share(file)
                                            notice = "exported ${file.name}"
                                        }.onFailure { notice = it.message ?: "export failed" }
                                    }
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${visible.size} lines",
                    color = Cyber.Dim,
                    fontSize = 10.sp,
                    fontFamily = CyberType.mono,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // ---- filter -------------------------------------------------------
        CyberField(
            label = "Filter output",
            value = filter,
            onValueChange = { filter = it },
            placeholder = "grep inside the visible log…",
            mono = true,
        )

        Spacer(Modifier.height(10.dp))

        // ---- stream -------------------------------------------------------
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(Cyber.Card)
                .background(Cyber.VoidDeep)
                .border(1.dp, Cyber.Line, Cyber.Card),
        ) {
            if (visible.isEmpty()) {
                EmptyTerminal(running = running)
            } else {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Ltr,
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(visible.size) { index ->
                            TerminalRow(visible[index])
                        }
                    }
                }
            }
        }

        // ---- notice + prompt ----------------------------------------------
        notice?.let { message ->
            Text(
                text = "› $message",
                color = Cyber.Amber,
                fontSize = 11.sp,
                fontFamily = CyberType.mono,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$",
                color = Cyber.Emerald,
                fontSize = 14.sp,
                fontFamily = CyberType.mono,
                modifier = Modifier.padding(end = 8.dp),
            )
            Box(Modifier.weight(1f)) {
                CyberField(
                    label = "Allow-listed command",
                    value = custom,
                    onValueChange = { custom = it },
                    placeholder = if (ready) "nmap -sT -Pn 192.168.1.1" else "initialise Linux first",
                    mono = true,
                )
            }
            Spacer(Modifier.width(8.dp))
            NeonButton(
                text = "RUN",
                onClick = {
                    val problem = ActionRunner.runCustom(custom.trim(), graph.runtime, graph.sessions)
                    notice = problem ?: "session started"
                    if (problem == null) custom = ""
                },
                enabled = ready && custom.isNotBlank() && !running,
                compact = true,
            )
        }
    }

    if (showBootstrap) {
        BootstrapDialog(graph = graph, onDismiss = { showBootstrap = false })
    }
}

@Composable
private fun TerminalRow(line: SessionLine) {
    val color = when (line.stream) {
        LineStream.ERR -> Cyber.Crimson
        LineStream.SYS -> Cyber.Emerald
        LineStream.OUT -> Cyber.Text
    }
    Text(
        text = if (line.stream == LineStream.ERR) "! ${line.text}" else line.text,
        color = color,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        fontFamily = CyberType.mono,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun EmptyTerminal(running: Boolean) {
    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (running) "waiting for output…" else "no output yet",
            color = Cyber.Muted,
            fontSize = 12.sp,
            fontFamily = CyberType.mono,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Start with a preset in ACTIONS, or type an allow-listed command below.",
            color = Cyber.Dim,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontFamily = CyberType.body,
        )
    }
}

@Composable
fun RuntimeCard(
    runtime: com.cyberlab.app.core.RuntimeStatus,
    ready: Boolean,
    onInitialise: () -> Unit,
    onGuide: () -> Unit,
) {
    GlassPanel(accent = if (ready) Cyber.Emerald else Cyber.Amber, padding = 13.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(
                        text = when (runtime.phase) {
                            RuntimePhase.READY -> "LINUX READY"
                            RuntimePhase.WORKING -> "BOOTSTRAPPING"
                            RuntimePhase.FAILED -> "ATTENTION"
                            RuntimePhase.NOT_READY -> "NO ROOTFS"
                        },
                        color = when (runtime.phase) {
                            RuntimePhase.READY -> Cyber.Emerald
                            RuntimePhase.WORKING -> Cyber.Cyan
                            RuntimePhase.FAILED -> Cyber.Crimson
                            RuntimePhase.NOT_READY -> Cyber.Amber
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "proot · debian",
                        color = Cyber.Dim,
                        fontSize = 10.sp,
                        fontFamily = CyberType.mono,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = runtime.message,
                    color = Cyber.Muted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontFamily = CyberType.mono,
                    maxLines = 2,
                )
            }
        }
        if (runtime.phase == RuntimePhase.WORKING) {
            Spacer(Modifier.height(9.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Cyber.Line),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(runtime.progress.coerceIn(0f, 1f))
                        .height(3.dp)
                        .background(Cyber.Cyan),
                )
            }
        }
        if (!ready) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton(text = "INITIALISE LINUX", onClick = onInitialise, compact = true)
                GhostButton(text = "GUIDE", onClick = onGuide)
            }
        }
    }
}

/** Palette helper so the terminal keeps its own colours even in RTL. */
internal fun streamColor(stream: LineStream): Color = when (stream) {
    LineStream.ERR -> Cyber.Crimson
    LineStream.SYS -> Cyber.Emerald
    LineStream.OUT -> Cyber.Text
}

internal fun sessionColor(state: SessionState?): Color = when (state) {
    SessionState.RUNNING -> Cyber.Cyan
    SessionState.DONE -> Cyber.Emerald
    SessionState.FAILED -> Cyber.Crimson
    SessionState.TIMEOUT -> Cyber.Amber
    SessionState.STOPPED -> Cyber.Muted
    null -> Cyber.Dim
}
