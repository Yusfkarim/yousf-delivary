package com.cyberlab.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberlab.app.core.AppGraph
import com.cyberlab.app.core.RuntimePhase
import kotlinx.coroutines.launch

/**
 * Rootfs bootstrap. We never bundle a 300 MB image inside the APK: the user
 * pastes a trusted Debian tarball URL once, it is unpacked into app-private
 * storage and stays there.
 */
@Composable
fun BootstrapDialog(graph: AppGraph, onDismiss: () -> Unit) {

    val status by graph.runtime.status.collectAsState()
    val scope = rememberCoroutineScope()

    var url by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val busy = status.phase == RuntimePhase.WORKING
    val installed = status.installed

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = Cyber.Panel,
        shape = Cyber.Card,
        title = {
            Text(
                text = "INITIALISE LINUX",
                color = Cyber.Text,
                fontSize = 15.sp,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = CyberType.mono,
            )
        },
        text = {
            Column {
                HintText(
                    "Paste a Debian/Ubuntu rootfs tarball (.tar.xz or .tar.gz). " +
                        "It is unpacked into the app's private storage — HOME=/root, " +
                        "TMPDIR=/tmp and XDG_* live inside it and persist across restarts.",
                )
                Spacer(Modifier.height(12.dp))
                CyberField(
                    label = "Rootfs URL",
                    value = url,
                    onValueChange = { url = it },
                    placeholder = "https://…/debian-bookworm-aarch64.tar.xz",
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = status.message,
                    color = when (status.phase) {
                        RuntimePhase.READY -> Cyber.Emerald
                        RuntimePhase.FAILED -> Cyber.Crimson
                        RuntimePhase.WORKING -> Cyber.Cyan
                        RuntimePhase.NOT_READY -> Cyber.Muted
                    },
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontFamily = CyberType.mono,
                )
                error?.let { message ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "✗ $message",
                        color = Cyber.Crimson,
                        fontSize = 11.sp,
                        fontFamily = CyberType.mono,
                    )
                }
                Spacer(Modifier.height(10.dp))
                HintText(
                    "Good sources: termux/proot-distro release assets (aarch64) or your own " +
                        "`docker export | tar -czf` image. Only HTTP(S) URLs are accepted.",
                    color = Cyber.Dim,
                )
                if (installed) {
                    Spacer(Modifier.height(10.dp))
                    GhostButton(
                        text = "RESET ROOTFS",
                        onClick = {
                            graph.runtime.reset()
                            error = "rootfs removed"
                        },
                        enabled = !busy,
                        color = Cyber.Crimson,
                    )
                }
            }
        },
        confirmButton = {
            NeonButton(
                text = if (busy) "WORKING…" else "INSTALL",
                enabled = !busy,
                onClick = {
                    if (url.isBlank()) {
                        error = "Paste a rootfs URL first"
                        return@NeonButton
                    }
                    error = null
                    scope.launch {
                        val result = graph.runtime.bootstrap(url.trim())
                        if (result.isFailure) {
                            error = result.exceptionOrNull()?.message ?: "bootstrap failed"
                        }
                    }
                },
            )
        },
        dismissButton = {
            GhostButton(text = "CLOSE", onClick = onDismiss, enabled = !busy)
        },
    )
}
