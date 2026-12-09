package com.cyberlab.app.core

import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.Strings

enum class Accent { CYAN, EMERALD, CRIMSON, AMBER }

enum class ActionKind { LINUX, ANALYSIS }

data class ArgSpec(
    val key: String,
    val label: K,
    val hint: String,
    val value: String = "",
    val filePicker: Boolean = false,
)

/**
 * The defensive action catalogue. Everything here is read-only or purely local:
 * no packets are crafted, no credentials are attacked, nothing leaves the device.
 */
data class ActionSpec(
    val id: String,
    val title: K,
    val subtitle: K,
    val accent: Accent,
    val kind: ActionKind,
    val args: List<ArgSpec> = emptyList(),
    val timeoutSec: Int = 120,
    val command: (Map<String, String>) -> List<String> = { emptyList() },
    val analyse: (Map<String, String>, Strings) -> AnalysisResult? = { _, _ -> null },
) {
    val needsRootfs: Boolean get() = kind == ActionKind.LINUX
}

object Actions {

    const val DEFAULT_PORTS = "22,80,443,445,3389,8080"

    fun all(): List<ActionSpec> = listOf(
        ActionSpec(
            id = "sysinfo",
            title = K.aSysinfoT,
            subtitle = K.aSysinfoS,
            accent = Accent.CYAN,
            kind = ActionKind.LINUX,
            timeoutSec = 60,
            command = {
                listOf("/bin/sh", "-lc", "echo '── system ──'; uname -a; echo; uptime 2>/dev/null; echo; " +
                    "echo '── identity ──'; id; echo; echo '── disk ──'; df -h / 2>/dev/null; echo; " +
                    "echo '── memory ──'; free -m 2>/dev/null || head -n 4 /proc/meminfo")
            },
        ),
        ActionSpec(
            id = "provision",
            title = K.aProvisionT,
            subtitle = K.aProvisionS,
            accent = Accent.AMBER,
            kind = ActionKind.LINUX,
            timeoutSec = 600,
            command = { listOf("/bin/bash", "/opt/cyberlab/provision.sh") },
        ),
        ActionSpec(
            id = "neighbours",
            title = K.aNeighbourT,
            subtitle = K.aNeighbourS,
            accent = Accent.EMERALD,
            kind = ActionKind.LINUX,
            timeoutSec = 45,
            command = { listOf("/bin/sh", "-lc", "ip -4 neigh show 2>/dev/null || cat /proc/net/arp") },
        ),
        ActionSpec(
            id = "portcheck",
            title = K.aPortT,
            subtitle = K.aPortS,
            accent = Accent.CRIMSON,
            kind = ActionKind.LINUX,
            args = listOf(
                ArgSpec("subnet", K.fSubnet, "192.168.1.0/24", ""),
                ArgSpec("ports", K.fPorts, DEFAULT_PORTS, DEFAULT_PORTS),
            ),
            timeoutSec = 180,
            command = { values ->
                val subnet = values["subnet"].orEmpty().trim()
                val ports = values["ports"].orEmpty().ifBlank { DEFAULT_PORTS }
                listOf("nmap", "-sT", "-Pn", "-T3", "--host-timeout", "20s", "-p", ports, subnet)
            },
        ),
        ActionSpec(
            id = "loggrep",
            title = K.aLoggrepT,
            subtitle = K.aLoggrepS,
            accent = Accent.AMBER,
            kind = ActionKind.LINUX,
            args = listOf(
                ArgSpec("pattern", K.fPattern, "error|denied|timeout", "error"),
                ArgSpec("file", K.fFile, "pick a log file", "", filePicker = true),
            ),
            timeoutSec = 90,
            command = { values ->
                val pattern = values["pattern"].orEmpty().ifBlank { "error" }
                val file = values["file"].orEmpty()
                listOf(
                    "/bin/sh", "-lc",
                    "grep -Ein -- ${ShellProcess.quote(pattern)} /exchange/${ShellProcess.quote(file)} | head -n 200",
                )
            },
        ),
        ActionSpec(
            id = "hashid",
            title = K.aHashT,
            subtitle = K.aHashS,
            accent = Accent.CYAN,
            kind = ActionKind.ANALYSIS,
            args = listOf(ArgSpec("hash", K.fHash, "paste a hash", "")),
            analyse = { values, s -> HashTools.identify(values["hash"].orEmpty(), s) },
        ),
        ActionSpec(
            id = "pwaudit",
            title = K.aPwT,
            subtitle = K.aPwS,
            accent = Accent.EMERALD,
            kind = ActionKind.ANALYSIS,
            args = listOf(ArgSpec("password", K.fPassword, "use a throwaway value", "")),
            analyse = { values, s -> PasswordAudit.audit(values["password"].orEmpty(), s) },
        ),
        ActionSpec(
            id = "logtriage",
            title = K.aLogTriageT,
            subtitle = K.aLogTriageS,
            accent = Accent.CRIMSON,
            kind = ActionKind.ANALYSIS,
            args = listOf(ArgSpec("file", K.fFile, "pick a log file", "", filePicker = true)),
            analyse = { values, s -> ActionRunner.exchangeFile(values["file"].orEmpty())?.let { LogTriage.triage(it, s) } },
        ),
    )

    fun byId(id: String): ActionSpec? = all().firstOrNull { it.id == id }
}
