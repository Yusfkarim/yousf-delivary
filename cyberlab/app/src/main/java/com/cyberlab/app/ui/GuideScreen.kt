package com.cyberlab.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberlab.app.core.AppGraph
import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.LocalStrings

/**
 * CVE-2023-45866 explained for the owner of the phone in your hand: what it is,
 * whether *this* device looks exposed, and how to close it. Information only —
 * Yousf Cyber ships no injection code.
 */
@Composable
fun GuideScreen(graph: AppGraph) {

    val s = LocalStrings.current
    val context = LocalContext.current
    val runtime by graph.runtime.status.collectAsState()

    val patch = if (Build.VERSION.SDK_INT >= 23) Build.VERSION.SECURITY_PATCH.orEmpty() else ""
    val release = Build.VERSION.RELEASE ?: "?"
    val sdk = Build.VERSION.SDK_INT
    val buildId = Build.DISPLAY ?: "?"

    // The fix landed in the December 2023 security releases.
    val patchYearMonth = runCatching { patch.substring(0, 7) }.getOrDefault("")
    val verdictText: String
    val verdictColor = when {
        patchYearMonth >= "2023-12" && patchYearMonth.length == 7 -> {
            verdictText = s[K.cveSafe]
            Cyber.Emerald
        }
        patchYearMonth.length == 7 -> {
            verdictText = s[K.cveExposed]
            Cyber.Crimson
        }
        else -> {
            verdictText = s[K.cveUnknown]
            Cyber.Amber
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { SectionTitle(s[K.gSection]) }

        item {
            GlassPanel(accent = Cyber.Crimson) {
                Text(
                    text = s[K.cveTitle],
                    color = Cyber.Text,
                    fontSize = 15.sp,
                    letterSpacing = 0.6.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = CyberType.mono,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = s[K.cveBody],
                    color = Cyber.Muted,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusBadge(text = "ANDROID · iOS · LINUX", color = Cyber.Crimson, dot = false)
                }
            }
        }

        item { SectionTitle(s[K.gDevice]) }

        item {
            GlassPanel(accent = verdictColor) {
                KeyValueRow(s[K.gAndroid], "$release (API $sdk)")
                KeyValueRow(s[K.gPatch], patch.ifBlank { "—" })
                KeyValueRow(s[K.gBuild], buildId)
                KeyValueRow(s[K.gAssessmentL], verdictText, verdictColor)
                Spacer(Modifier.height(8.dp))
                HintText(s[K.gAssessment], Cyber.Dim)
            }
        }

        item { SectionTitle(s[K.gChecklist]) }

        item {
            GlassPanel(accent = Cyber.Amber) {
                ChecklistItem(s[K.chk1])
                ChecklistItem(s[K.chk2])
                ChecklistItem(s[K.chk3])
                ChecklistItem(s[K.chk4])
                ChecklistItem(s[K.chk5])
                Spacer(Modifier.height(12.dp))
                NeonButton(
                    text = s[K.gOpenBt],
                    color = Cyber.Amber,
                    compact = true,
                    onClick = {
                        val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { context.startActivity(intent) }
                    },
                )
            }
        }

        item { SectionTitle(s[K.gMitigation]) }

        item {
            GlassPanel(accent = Cyber.Emerald) {
                StepItem(1, s[K.step1])
                StepItem(2, s[K.step2])
                StepItem(3, s[K.step3])
                StepItem(4, s[K.step4])
                StepItem(5, s[K.step5])
            }
        }

        item { SectionTitle(s[K.gStops]) }

        item {
            GlassPanel(accent = Cyber.Cyan) {
                HintText(s[K.gStopsBody], Cyber.Muted)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = s.f(K.gRuntime, runtime.phase.name),
                    color = Cyber.Dim,
                    fontSize = 10.sp,
                    fontFamily = CyberType.mono,
                )
                Spacer(Modifier.height(6.dp))
                HintText(s[K.gTip], Cyber.Dim)
            }
        }

        item { SectionTitle(s[K.gRefs]) }

        item {
            GlassPanel(accent = Cyber.Cyan, padding = 12.dp) {
                RefRow(s[K.gRefNvd], "https://nvd.nist.gov/vuln/detail/CVE-2023-45866", context)
                RefRow(
                    s[K.gRefAnalysis],
                    "https://github.com/0xbitx/DEDSEC_BKIF",
                    context,
                )
                RefRow(
                    s[K.gRefBulletin],
                    "https://source.android.com/docs/security/bulletin",
                    context,
                )
            }
        }
    }
}

@Composable
private fun ChecklistItem(key: K) {
    val s = LocalStrings.current
    Row(
        modifier = Modifier.padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "▸",
            color = Cyber.Emerald,
            fontSize = 11.sp,
            fontFamily = CyberType.mono,
            modifier = Modifier.width(16.dp),
        )
        Text(
            text = s[key],
            color = Cyber.Text,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
        )
    }
}

@Composable
private fun StepItem(index: Int, text: String) {
    Row(
        modifier = Modifier.padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = index.toString(),
            color = Cyber.Emerald,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = CyberType.mono,
            modifier = Modifier.width(18.dp),
        )
        Text(
            text = text,
            color = Cyber.Muted,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
        )
    }
}

@Composable
private fun RefRow(label: String, url: String, context: android.content.Context) {
    Row(
        modifier = Modifier
            .padding(vertical = 3.dp)
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                color = Cyber.Text,
                fontSize = 11.5.sp,
                fontFamily = CyberType.mono,
            )
            Text(
                text = url,
                color = Cyber.Dim,
                fontSize = 9.5.sp,
                fontFamily = CyberType.mono,
                maxLines = 1,
            )
        }
        GhostButton(
            text = "↗",
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
            compact = true,
            color = Cyber.Cyan,
        )
    }
}
