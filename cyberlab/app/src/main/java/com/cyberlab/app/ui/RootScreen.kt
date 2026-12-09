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
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberlab.app.core.AppGraph
import com.cyberlab.app.core.RuntimePhase

private data class NavEntry(val label: String, val icon: ImageVector)

@Composable
fun RootScreen(graph: AppGraph) {

    var tab by rememberSaveable { mutableStateOf(0) }
    val runtime by graph.runtime.status.collectAsState()

    val entries = remember {
        listOf(
            NavEntry("TERM", Icons.Filled.PlayArrow),
            NavEntry("ACTIONS", Icons.Filled.Menu),
            NavEntry("REPORT", Icons.Filled.Share),
            NavEntry("GUIDE", Icons.Filled.Warning),
        )
    }

    Scaffold(
        containerColor = Cyber.Void,
        bottomBar = {
            CyberNavBar(
                entries = entries,
                selected = tab,
                onSelect = { tab = it },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Cyber.background)
                .padding(padding),
        ) {
            TopStrip(phase = runtime.phase)
            Box(Modifier.fillMaxSize()) {
                when (tab) {
                    0 -> TerminalScreen(graph)
                    1 -> ActionsScreen(
                        graph = graph,
                        onOpenTerminal = { tab = 0 },
                        onOpenGuide = { tab = 3 },
                    )
                    2 -> ReportsScreen(graph)
                    else -> GuideScreen(graph)
                }
            }
        }
    }
}

/** Thin telemetry strip: brand, runtime led, and the build tag. */
@Composable
private fun TopStrip(phase: RuntimePhase) {
    val runtime = phase.scale
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(9.dp)
                .clip(Cyber.Pill)
                .background(runtime.color),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "CYBERLAB",
            color = Cyber.Text,
            fontSize = 13.sp,
            letterSpacing = 2.4.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = CyberType.mono,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "· v1.0",
            color = Cyber.Dim,
            fontSize = 10.sp,
            fontFamily = CyberType.mono,
        )
        Spacer(Modifier.weight(1f))
        StatusBadge(text = runtime.label, color = runtime.color, dot = false)
    }
}

/** Maps the runtime phase onto one colour + one label for the strip and nav. */
private data class RuntimeScale(val color: androidx.compose.ui.graphics.Color, val label: String)

private val RuntimePhase.scale: RuntimeScale
    get() = when (this) {
        RuntimePhase.READY -> RuntimeScale(Cyber.Emerald, "LINUX UP")
        RuntimePhase.WORKING -> RuntimeScale(Cyber.Cyan, "BOOTING")
        RuntimePhase.FAILED -> RuntimeScale(Cyber.Crimson, "ATTENTION")
        RuntimePhase.NOT_READY -> RuntimeScale(Cyber.Amber, "NO ROOTFS")
    }

@Composable
private fun CyberNavBar(
    entries: List<NavEntry>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Cyber.Void)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        entries.forEachIndexed { index, entry ->
            val active = index == selected
            val tint = if (active) Cyber.Cyan else Cyber.Dim
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(Cyber.CardSmall)
                    .background(
                        if (active) Brush.verticalGradient(
                            listOf(Cyber.Cyan.copy(alpha = 0.14f), Cyber.Cyan.copy(alpha = 0.02f)),
                        ) else Brush.verticalGradient(listOf(Cyber.Panel, Cyber.Panel)),
                    )
                    .border(
                        1.dp,
                        if (active) Cyber.Cyan.copy(alpha = 0.45f) else Cyber.Line,
                        Cyber.CardSmall,
                    )
                    .clickable { onSelect(index) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = entry.icon,
                    contentDescription = entry.label,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = entry.label,
                    color = tint,
                    fontSize = 9.sp,
                    letterSpacing = 0.8.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    fontFamily = CyberType.mono,
                    maxLines = 1,
                )
            }
        }
    }
}
