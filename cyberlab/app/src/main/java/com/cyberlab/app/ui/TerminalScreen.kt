package com.cyberlab.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberlab.app.core.ActionRunner
import com.cyberlab.app.core.AppGraph
import com.cyberlab.app.core.Fmt
import com.cyberlab.app.core.LineStream
import com.cyberlab.app.core.ReportFormat
import com.cyberlab.app.core.RuntimePhase
import com.cyberlab.app.core.RuntimeStatus
import com.cyberlab.app.core.SessionLine
import com.cyberlab.app.core.SessionState
import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.LocalLang
import com.cyberlab.app.i18n.LocalStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
fun TerminalScreen(graph: AppGraph, onOpenGuide: () -> Unit) {

    val s = LocalStrings.current
    val lang = LocalLang.current
    val accent = LocalAccent.current
    val clipboard = LocalClipboardManager.current

    val runtime by graph.runtime.status.collectAsState()
    val session by graph.sessions.active.collectAsState()

    val emptyLines = remember { MutableStateFlow<List<SessionLine>>(emptyList()) }
    val lines by (session?.lines ?: emptyLines).collectAsState()

    var filter by remember { mutableStateOf("") }
    var custom by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    var showBootstrap by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<String?>(null) }
    var exportOpen by remember { mutableStateOf(false) }

    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            now = System.currentTimeMillis()
        }
    }

    val query = filter.trim()
    val visible = remember(lines, query) {
        if (query.isEmpty()) lines else lines.filter { it.text.contains(query, ignoreCase = true) }
    }

    val listState = rememberLazyListState()
    val atBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= info.totalItemsCount - 2
        }
    }
    LaunchedEffect(visible.size) {
        if (visible.isNotEmpty() && atBottom) listState.animateScrollToItem(visible.size - 1)
    }

    val ready = runtime.phase == RuntimePhase.READY
    val running = session?.meta?.value?.state == SessionState.RUNNING
    val meta = session?.meta?.value

    // A command typed before Linux exists is never dropped: it is queued, the
    // bootstrap dialog opens, and it starts by itself the moment the rootfs is
    // unpacked. RUN is therefore always tappable — it always answers.
    val start: (String) -> Unit = { line ->
        val text = line.trim()
        when {
            text.isEmpty() -> Unit
            !ready -> {
                pending = text
                notice = s[K.termNeedInstall]
                showBootstrap = true
            }
            else -> {
                val problem = ActionRunner.runCustom(text, graph.runtime, graph.sessions, s)
                notice = problem?.msg(s) ?: s[K.termNoticeStarted]
                if (problem == null) {
                    custom = ""
                    pending = null
                }
            }
        }
    }

    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        val queued = pending ?: return@LaunchedEffect
        pending = null
        val problem = ActionRunner.runCustom(queued, graph.runtime, graph.sessions, s)
        notice = problem?.msg(s) ?: s[K.termNoticeStarted]
        if (problem == null) custom = ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
    ) {
        Spacer(Modifier.height(10.dp))

        RuntimeCard(
            runtime = runtime,
            ready = ready,
            onInitialise = { showBootstrap = true },
            onGuide = onOpenGuide,
        )

        Spacer(Modifier.height(10.dp))

        // ---- session bar ---------------------------------------------------
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = meta?.title ?: s[K.termNoSession],
                    color = Cyber.Text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = CyberType.mono,
                    maxLines = 1,
                )
                Text(
                    text = buildString {
                        append(if (meta == null) s[K.stIdle] else Fmt.state(meta.state, s))
                        if (meta != null) {
                            append(" · ")
                            append(s.f(K.termLines, visible.size))
                            append(" · ")
                            append(Fmt.duration((meta.endedAt ?: now) - meta.startedAt))
                        } else {
                            append(" · ")
                            append(s[K.termFromActions])
                        }
                    },
                    color = Cyber.Dim,
                    fontSize = 9.5.sp,
                    fontFamily = CyberType.mono,
                    maxLines = 1,
                )
            }
            sessionColor(meta?.state).let { tint ->
                StatusBadge(
                    text = if (meta == null) s[K.stIdle] else Fmt.state(meta.state, s),
                    color = tint,
                    dot = true,
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (running) {
                NeonButton(
                    text = s[K.termStop],
                    onClick = { graph.sessions.stop(s) },
                    color = Cyber.Crimson,
                    compact = true,
                )
            } else {
                GhostButton(
                    text = s[K.termClear],
                    onClick = {
                        graph.sessions.clearActive()
                        filter = ""
                        notice = null
                    },
                    enabled = session != null,
                    compact = true,
                )
            }
            GhostButton(
                text = s[K.copy],
                onClick = {
                    val payload = lines.joinToString("\n") { it.text }
                    if (payload.isNotBlank()) {
                        clipboard.setText(AnnotatedString(payload))
                        notice = s[K.repCopied]
                    }
                },
                enabled = lines.isNotEmpty(),
                compact = true,
            )
            Box {
                GhostButton(
                    text = s[K.termExport],
                    onClick = { exportOpen = true },
                    enabled = session != null,
                    compact = true,
                )
                DropdownMenu(expanded = exportOpen, onDismissRequest = { exportOpen = false }) {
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
                                        val file = graph.reports.export(target, format, lang, s)
                                        graph.reports.share(file, s)
                                        notice = s.f(K.repExported, file.name)
                                    }.onFailure { notice = it.message ?: s[K.repFailed] }
                                }
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        CyberField(
            label = s[K.termFilter],
            value = filter,
            onValueChange = { filter = it },
            placeholder = s[K.termFilterHint],
            mono = true,
        )

        Spacer(Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(Cyber.Card)
                .background(Cyber.VoidDeep)
                .border(1.dp, Cyber.Line, Cyber.Card),
        ) {
            if (visible.isEmpty()) {
                EmptyTerminal(
                    running = running,
                    ready = ready,
                    onInstall = { showBootstrap = true },
                )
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
                            TerminalRow(visible[index], query, accent)
                        }
                    }
                }
            }
        }

        notice?.let { message ->
            Text(
                text = "› $message",
                color = Cyber.Amber,
                fontSize = 11.sp,
                fontFamily = CyberType.mono,
                modifier = Modifier.padding(top = 6.dp),
                maxLines = 2,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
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
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Ltr,
                ) {
                    CyberField(
                        label = s[K.termCmdLabel],
                        value = custom,
                        onValueChange = { custom = it },
                        placeholder = if (ready) s[K.termCmdHintReady] else s[K.termCmdHintNo],
                        mono = true,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            NeonButton(
                text = s[K.termRun],
                onClick = { start(custom) },
                enabled = custom.isNotBlank() && !running,
                compact = true,
            )
        }
    }

    if (showBootstrap) {
        BootstrapDialog(graph = graph, onDismiss = { showBootstrap = false })
    }
}

/** One stream line, with the active search term highlighted (never cropped). */
@Composable
private fun TerminalRow(line: SessionLine, query: String, accent: Color) {
    val color = streamColor(line.stream)
    Text(
        text = highlight(
            text = if (line.stream == LineStream.ERR) "! ${line.text}" else line.text,
            query = query,
            background = accent,
        ),
        color = color,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontFamily = CyberType.mono,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun highlight(text: String, query: String, background: Color): AnnotatedString {
    if (query.isEmpty()) return AnnotatedString(text)
    val builder = AnnotatedString.Builder(text)
    var index = text.indexOf(query, 0, ignoreCase = true)
    var guard = 0
    while (index >= 0 && guard < 200) {
        builder.addStyle(
            SpanStyle(
                background = background.copy(alpha = 0.28f),
                color = Cyber.VoidDeep,
                fontWeight = FontWeight.Bold,
            ),
            index,
            index + query.length,
        )
        index = text.indexOf(query, index + query.length, ignoreCase = true)
        guard++
    }
    return builder.toAnnotatedString()
}

@Composable
private fun EmptyTerminal(running: Boolean, ready: Boolean, onInstall: () -> Unit) {
    val s = LocalStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Emblem(size = 44.dp, primary = LocalAccent.current)
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (running) s[K.termEmptyWaiting] else s[K.termEmptyTitle],
            color = Cyber.Muted,
            fontSize = 12.sp,
            fontFamily = CyberType.mono,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = s[K.termEmptyHint],
            color = Cyber.Dim,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontFamily = CyberType.body,
        )
        if (!ready) {
            Spacer(Modifier.height(14.dp))
            NeonButton(text = s[K.termInstallNow], onClick = onInstall, compact = true)
        }
    }
}

@Composable
fun RuntimeCard(
    runtime: RuntimeStatus,
    ready: Boolean,
    onInitialise: () -> Unit,
    onGuide: () -> Unit,
) {
    val s = LocalStrings.current
    GlassPanel(accent = if (ready) Cyber.Emerald else Cyber.Amber, padding = 13.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(
                        text = when (runtime.phase) {
                            RuntimePhase.READY -> s[K.stReady]
                            RuntimePhase.WORKING -> s[K.stWorking]
                            RuntimePhase.FAILED -> s[K.stFailed]
                            RuntimePhase.NOT_READY -> s[K.stNotReady]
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
                        text = s[K.rtProotLabel],
                        color = Cyber.Dim,
                        fontSize = 10.sp,
                        fontFamily = CyberType.mono,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = runtime.message(s),
                    color = Cyber.Muted,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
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
                NeonButton(text = s[K.rtInit], onClick = onInitialise, compact = true)
                GhostButton(text = s[K.tabGuide], onClick = onGuide, compact = true)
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
