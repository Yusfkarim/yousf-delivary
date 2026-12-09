package com.cyberlab.app.ui

import android.content.Intent
import android.os.Build
import android.provider.Settings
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberlab.app.core.AppGraph

/**
 * CVE-2023-45866 explained for the owner of the phone in your hand: what it is,
 * whether *this* device looks exposed, and how to close it. Information only —
 * CyberLab ships no injection code.
 */
@Composable
fun GuideScreen(graph: AppGraph) {

    val context = LocalContext.current
    val runtime by graph.runtime.status.collectAsState()
    val patch = if (Build.VERSION.SDK_INT >= 23) Build.VERSION.SECURITY_PATCH else "unknown"
    val release = Build.VERSION.RELEASE ?: "?"
    val sdk = Build.VERSION.SDK_INT
    val buildId = Build.DISPLAY ?: "?"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { SectionTitle("Bluetooth keystroke injection") }

        item {
            GlassPanel(accent = Cyber.Crimson) {
                Row {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "CVE-2023-45866",
                            color = Cyber.Text,
                            fontSize = 15.sp,
                            letterSpacing = 0.6.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = CyberType.mono,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "A Bluetooth HID authentication flaw: an attacker within radio range can " +
                                "pair a fake keyboard without confirmation and type into the device — " +
                                "zero clicks from you.",
                            color = Cyber.Muted,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusBadge(text = "ANDROID + iOS + LINUX", color = Cyber.Crimson, dot = false)
                }
            }
        }

        item { SectionTitle("This device") }

        item {
            GlassPanel(accent = Cyber.Cyan) {
                KeyValueRow("Android", "$release (API $sdk)")
                KeyValueRow("Security patch", patch)
                KeyValueRow("Build", buildId)
                KeyValueRow(
                    "Assessment",
                    "Patched releases carry a fix from Dec 2023 onwards. Compare your patch level, " +
                        "not the version name.",
                    Cyber.Muted,
                )
            }
        }

        item { SectionTitle("Exposure checklist") }

        item {
            GlassPanel(accent = Cyber.Amber) {
                ChecklistItem("Security patch level is December 2023 or newer")
                ChecklistItem("Bluetooth is off when you are not using a headset or car")
                ChecklistItem("“Pair new device” is not left open in Settings")
                ChecklistItem("Unknown keyboards/input devices are removed from paired devices")
                ChecklistItem("Vendor security bulletin for your exact model has been checked")
                Spacer(Modifier.height(12.dp))
                NeonButton(
                    text = "OPEN BLUETOOTH SETTINGS",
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

        item { SectionTitle("Mitigation") }

        item {
            GlassPanel(accent = Cyber.Emerald) {
                Step(1, "Update the OS. The fix shipped in the December 2023 Android and iOS security releases; " +
                    "carriers and OEMs back-port it, so check your patch string.")
                Step(2, "Turn Bluetooth off when idle, and disable “Bluetooth scanning” in Location settings.")
                Step(3, "Remove paired devices you do not recognise. An injected keyboard usually needs a " +
                    "fresh pairing entry.")
                Step(4, "Watch for unexpected app installs, accessibility toggles or OTP reads right after " +
                    "Bluetooth was on in public.")
                Step(5, "On managed devices, enforce a security patch policy — MDM can report the patch level " +
                    "for the whole fleet.")
            }
        }

        item { SectionTitle("Where CyberLab stops") }

        item {
            GlassPanel(accent = Cyber.Muted) {
                Text(
                    text = "This app contains no exploit, no HID injection, no payload runner. It helps you " +
                        "audit your own phone, your own logs and your own LAN — nothing else. Running " +
                        "offensive techniques against devices you do not own is a criminal offence in most " +
                        "jurisdictions, and it is not what this build does.",
                    color = Cyber.Muted,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
            }
        }

        item { SectionTitle("References") }

        item {
            GlassPanel(accent = Cyber.Cyan) {
                KeyValueRow("NVD", "nvd.nist.gov/vuln/detail/CVE-2023-45866")
                KeyValueRow("Analysis", "perditionsecurity.com/understanding-bluetooth-security-flaw-cve-2023-45866/")
                KeyValueRow("Android bulletin", "source.android.com/docs/security/bulletin/2023-12-01")
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            HintText(
                "Runbook tip: after any suspected injection, rotate the accounts the phone can reach, " +
                    "check installed apps and accessibility services, then update before re-enabling Bluetooth.",
                color = Cyber.Dim,
            )
        }

        item {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Linux runtime: ${runtime.phase.name}",
                color = Cyber.Dim,
                fontSize = 10.sp,
                fontFamily = CyberType.mono,
            )
        }
    }
}

@Composable
private fun ChecklistItem(text: String) {
    Row(modifier = Modifier.padding(vertical = 3.dp)) {
        Text(
            text = "▢",
            color = Cyber.Amber,
            fontSize = 12.sp,
            fontFamily = CyberType.mono,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = Cyber.Text,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
        )
    }
}

@Composable
private fun Step(number: Int, text: String) {
    Row(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(
            text = "$number.",
            color = Cyber.Emerald,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = CyberType.mono,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = Cyber.Text,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
        )
    }
}
