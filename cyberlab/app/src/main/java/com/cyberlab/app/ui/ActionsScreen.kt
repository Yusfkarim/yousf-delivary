package com.cyberlab.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberlab.app.core.ActionKind
import com.cyberlab.app.core.ActionRunner
import com.cyberlab.app.core.ActionSpec
import com.cyberlab.app.core.Actions
import com.cyberlab.app.core.AppGraph
import com.cyberlab.app.core.FileBridge
import com.cyberlab.app.core.Validate
import com.cyberlab.app.core.VErr
import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.LocalStrings

@Composable
fun ActionsScreen(
    graph: AppGraph,
    onOpenTerminal: () -> Unit,
    onOpenGuide: () -> Unit,
) {
    val s = LocalStrings.current
    val specs = remember { Actions.all() }
    var open by remember { mutableStateOf<ActionSpec?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { SectionTitle(s[K.actTitle]) }
        item {
            GlassPanel(accent = Cyber.Crimson, padding = 14.dp, onClick = onOpenGuide) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = s[K.actCveTitle],
                            color = Cyber.Text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = CyberType.mono,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = s[K.actCveSub],
                            color = Cyber.Muted,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    StatusBadge(text = s[K.tabGuide], color = Cyber.Crimson, dot = false)
                }
            }
        }
        item { SectionTitle(s[K.termRun]) }
        items(specs) { spec -> ActionCard(spec, s[spec.title], s[spec.subtitle]) { open = spec } }
        item {
            Spacer(Modifier.height(4.dp))
            HintText(s[K.actNote], color = Cyber.Dim)
        }
    }

    open?.let { spec ->
        ActionDialog(
            graph = graph,
            spec = spec,
            onDismiss = { open = null },
            onStarted = {
                open = null
                onOpenTerminal()
            },
        )
    }
}

@Composable
private fun ActionCard(spec: ActionSpec, title: String, subtitle: String, onClick: () -> Unit) {
    val s = LocalStrings.current
    val tint = spec.accent.tint()
    GlassPanel(accent = tint, padding = 14.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Cyber.Text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = if (spec.kind == ActionKind.LINUX) CyberType.mono else CyberType.body,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = Cyber.Muted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                StatusBadge(
                    text = if (spec.kind == ActionKind.LINUX) s[K.actRootfs] else s[K.actLocal],
                    color = if (spec.kind == ActionKind.LINUX) Cyber.Cyan else Cyber.Emerald,
                    dot = false,
                )
                if (spec.kind == ActionKind.LINUX) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = s.f(K.actSeconds, spec.timeoutSec),
                        color = Cyber.Dim,
                        fontSize = 9.5.sp,
                        fontFamily = CyberType.mono,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionDialog(
    graph: AppGraph,
    spec: ActionSpec,
    onDismiss: () -> Unit,
    onStarted: () -> Unit,
) {
    val s = LocalStrings.current
    val context = LocalContext.current

    var values by remember(spec.id) {
        val device = Validate.primaryNetwork()
        val initial = spec.args.associate { arg ->
            val prefill = when {
                arg.key == "subnet" && arg.value.isBlank() && device != null -> Validate.networkCidr(device)
                else -> arg.value
            }
            arg.key to prefill
        }
        mutableStateOf(initial)
    }
    var error by remember(spec.id) { mutableStateOf<VErr?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val copied = FileBridge.copyToExchange(context, uri, graph.storage)
        if (copied == null) {
            error = VErr(K.actFileUnreadable)
        } else {
            val key = spec.args.firstOrNull { it.filePicker }?.key
            if (key != null) values = values + (key to copied.name)
            error = null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Cyber.Panel,
        shape = Cyber.Card,
        title = {
            Text(
                text = s[spec.title],
                color = Cyber.Text,
                fontSize = 14.sp,
                letterSpacing = 0.6.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = CyberType.mono,
            )
        },
        text = {
            Column {
                HintText(s[spec.subtitle], color = Cyber.Muted)
                Spacer(Modifier.height(12.dp))
                spec.args.forEach { arg ->
                    if (arg.filePicker) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = s[arg.label],
                                    color = Cyber.Dim,
                                    fontSize = 9.5.sp,
                                    letterSpacing = 0.8.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = CyberType.mono,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = values[arg.key].orEmpty().ifBlank { arg.hint },
                                    color = if (values[arg.key].isNullOrBlank()) Cyber.Dim else Cyber.Text,
                                    fontSize = 11.5.sp,
                                    fontFamily = CyberType.mono,
                                    maxLines = 1,
                                )
                            }
                            GhostButton(
                                text = s[K.actPick],
                                onClick = { picker.launch(arrayOf("*/*")) },
                                color = Cyber.Cyan,
                                compact = true,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    } else {
                        androidx.compose.runtime.CompositionLocalProvider(
                            LocalLayoutDirection provides LayoutDirection.Ltr,
                        ) {
                            CyberField(
                                label = s[arg.label],
                                value = values[arg.key].orEmpty(),
                                onValueChange = { newValue -> values = values + (arg.key to newValue) },
                                placeholder = arg.hint,
                                masked = arg.key == "password",
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }
                error?.let { problem ->
                    Text(
                        text = "✗ " + problem.msg(s),
                        color = Cyber.Crimson,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        fontFamily = CyberType.mono,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                HintText(s[K.actDialogNote], color = Cyber.Dim)
            }
        },
        confirmButton = {
            NeonButton(
                text = s[K.actRun],
                onClick = {
                    val problem = ActionRunner.run(spec, values, graph.runtime, graph.sessions, s)
                    if (problem != null) error = problem else onStarted()
                },
            )
        },
        dismissButton = {
            GhostButton(text = s[K.actCancel], onClick = onDismiss)
        },
    )
}
