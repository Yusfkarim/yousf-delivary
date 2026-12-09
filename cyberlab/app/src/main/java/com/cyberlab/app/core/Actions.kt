package com.cyberlab.app.core

enum class Accent { CYAN, EMERALD, CRIMSON, AMBER }

enum class ActionKind { LINUX, ANALYSIS }

data class ArgSpec(
    val key: String,
    val label: String,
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
    val title: String,
    val subtitle: String,
    val accent: Accent,
    val kind: ActionKind,
    val args: List<ArgSpec> = emptyList(),
    val timeoutSec: Int = 120,
    val command: (Map<String, String>) -> List<String> = { emptyList() },
    val analyse: (Map<String, String>) -> AnalysisResult? = { null },
) {
    val needsRootfs: Boolean get() = kind == ActionKind.LINUX
}

object Actions {

    const val DEFAULT_PORTS = "22,80,443,445,3389,8080"

    fun all(): List<ActionSpec> = listOf(
        ActionSpec(
            id = "sysinfo",
            title = "Linux health",
            subtitle = "uname · uptime · disk · memory · identity",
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
            title = "Install tooling",
            subtitle = "apt: nmap · iproute2 · procps · python3",
            accent = Accent.AMBER,
            kind = ActionKind.LINUX,
            timeoutSec = 600,
            command = { listOf("/bin/bash", "/opt/cyberlab/provision.sh") },
        ),
        ActionSpec(
            id = "neighbours",
            title = "Neighbour cache",
            subtitle = "Devices your phone has already talked to",
            accent = Accent.EMERALD,
            kind = ActionKind.LINUX,
            timeoutSec = 45,
            command = {
                listOf("/bin/sh", "-lc", "ip -4 neigh show 2>/dev/null || cat /proc/net/arp")
            },
        ),
        ActionSpec(
            id = "portcheck",
            title = "LAN port check",
            subtitle = "TCP connect check of your own subnet only",
            accent = Accent.CRIMSON,
            kind = ActionKind.LINUX,
            args = listOf(
                ArgSpec("subnet", "Subnet", "192.168.1.0/24", ""),
                ArgSpec("ports", "Ports", DEFAULT_PORTS, DEFAULT_PORTS),
            ),
            timeoutSec = 180,
            command = { values ->
                val subnet = values["subnet"].orEmpty().trim()
                val ports = values["ports"].orEmpty().ifBlank { DEFAULT_PORTS }
                listOf(
                    "nmap", "-sT", "-Pn", "-T3", "--host-timeout", "20s",
                    "-p", ports, subnet,
                )
            },
        ),
        ActionSpec(
            id = "loggrep",
            title = "Grep a log in Linux",
            subtitle = "Search the picked file inside the container",
            accent = Accent.AMBER,
            kind = ActionKind.LINUX,
            args = listOf(
                ArgSpec("pattern", "Pattern", "error|denied|timeout", "error"),
                ArgSpec("file", "File", "pick a log file", "", filePicker = true),
            ),
            timeoutSec = 90,
            command = { values ->
                val pattern = values["pattern"].orEmpty().ifBlank { "error" }
                val file = values["file"].orEmpty()
                listOf(
                    "/bin/sh", "-lc",
                    "grep -Ein -- ${ValidateToken.quote(pattern)} /exchange/${ValidateToken.quote(file)} | head -n 200",
                )
            },
        ),
        ActionSpec(
            id = "hashid",
            title = "Hash identify",
            subtitle = "Offline format detection, no lookups",
            accent = Accent.CYAN,
            kind = ActionKind.ANALYSIS,
            args = listOf(ArgSpec("hash", "Hash", "paste a hash", "")),
            analyse = { values -> HashTools.identify(values["hash"].orEmpty()) },
        ),
        ActionSpec(
            id = "pwaudit",
            title = "Password audit",
            subtitle = "Entropy + policy check, stays on the phone",
            accent = Accent.EMERALD,
            kind = ActionKind.ANALYSIS,
            args = listOf(ArgSpec("password", "Test password", "use a throwaway value", "")),
            analyse = { values -> PasswordAudit.audit(values["password"].orEmpty()) },
        ),
        ActionSpec(
            id = "logtriage",
            title = "Log triage",
            subtitle = "Errors, warnings, noisy hosts",
            accent = Accent.CRIMSON,
            kind = ActionKind.ANALYSIS,
            args = listOf(ArgSpec("file", "Log file", "pick a log file", "", filePicker = true)),
            analyse = { values ->
                val file = ActionRunner.exchangeFile(values["file"].orEmpty())
                file?.let { LogTriage.triage(it) }
            },
        ),
    )

    fun byId(id: String): ActionSpec? = all().firstOrNull { it.id == id }
}

/** Small helper so action builders and the UI quote identically. */
object ValidateToken {
    fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
