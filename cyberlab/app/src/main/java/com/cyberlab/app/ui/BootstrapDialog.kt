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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberlab.app.core.AppGraph
import com.cyberlab.app.core.RootfsSource
import com.cyberlab.app.core.RuntimePhase
import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.LocalStrings
import kotlinx.coroutines.launch

/**
 * Rootfs bootstrap. We never bundle a 300 MB image inside the APK: the user
 * pastes a trusted Debian tarball URL once, it is unpacked into app-private
 * storage and stays there.
 */
@Composable
fun BootstrapDialog(graph: AppGraph, onDismiss: () -> Unit) {

    val s = LocalStrings.current
    val status by graph.runtime.status.collectAsState()
    val scope = rememberCoroutineScope()

    var url by remember { mutableStateOf(RootfsSource.primary.url) }
    var error by remember { mutableStateOf<String?>(null) }

    val busy = status.phase == RuntimePhase.WORKING
    val installed = status.installed

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = Cyber.Panel,
        shape = Cyber.Card,
        title = {
            Text(
                text = s[K.bsTitle],
                color = Cyber.Text,
                fontSize = 15.sp,
                letterSpacing = 0.6.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = CyberType.mono,
            )
        },
        text = {
            Column {
                HintText(s[K.bsHelp])
                Spacer(Modifier.height(8.dp))
                HintText(s[K.bsBuiltIn], color = Cyber.Emerald)
                Spacer(Modifier.height(12.dp))
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Ltr,
                ) {
                    CyberField(
                        label = s[K.bsUrl],
                        value = url,
                        onValueChange = { url = it },
                        placeholder = s[K.bsUrlHint],
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = status.message(s),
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
                HintText(s[K.bsSourceHint], color = Cyber.Dim)
                if (installed) {
                    Spacer(Modifier.height(10.dp))
                    GhostButton(
                        text = s[K.bsReset],
                        onClick = {
                            graph.runtime.reset()
                            error = s[K.bsResetDone]
                        },
                        enabled = !busy,
                        color = Cyber.Crimson,
                    )
                }
            }
        },
        confirmButton = {
            NeonButton(
                text = if (busy) s[K.bsWorking] else s[K.bsInstall],
                enabled = !busy,
                onClick = {
                    val typed = url.trim()
                    val single = typed.isNotEmpty() && typed != RootfsSource.primary.url
                    if (single && !typed.startsWith("http://") && !typed.startsWith("https://")) {
                        error = s[K.bsUrlRequired]
                        return@NeonButton
                    }
                    error = null
                    scope.launch {
                        val result = graph.runtime.bootstrap(RootfsSource.resolve(typed))
                        if (result.isFailure) {
                            error = result.exceptionOrNull()?.message ?: s[K.bsFailed]
                        }
                    }
                },
            )
        },
        dismissButton = {
            GhostButton(text = s[K.bsClose], onClick = onDismiss, enabled = !busy)
        },
    )
}
