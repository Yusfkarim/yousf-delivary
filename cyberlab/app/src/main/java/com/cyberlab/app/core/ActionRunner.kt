package com.cyberlab.app.core

import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.Strings
import java.io.File

/**
 * Validates, then executes an [ActionSpec]. One choke point decides what is
 * allowed to run, so no screen can bypass the rules by accident.
 */
object ActionRunner {

    private var storage: Storage? = null

    fun bind(storage: Storage) {
        this.storage = storage
    }

    fun exchangeFile(name: String): File? {
        val store = storage ?: return null
        val safe = name.trim()
        if (safe.isEmpty() || !Regex("^[A-Za-z0-9._-]{1,120}$").matches(safe)) return null
        return File(store.exchange, safe)
    }

    /** Returns null when the action may run, otherwise the reason. */
    fun validate(spec: ActionSpec, values: Map<String, String>): VErr? {
        for (arg in spec.args) {
            val value = values[arg.key].orEmpty()
            if (value.isBlank() && !arg.filePicker) return VErr(K.eFieldRequired, arg.key)
        }
        return when (spec.id) {
            "portcheck" -> Validate.subnetTarget(values["subnet"].orEmpty(), Validate.primaryNetwork())
                ?: Validate.ports(values["ports"].orEmpty())
            "loggrep" -> Validate.pattern(values["pattern"].orEmpty()) ?: fileCheck(values["file"].orEmpty())
            "logtriage" -> fileCheck(values["file"].orEmpty())
            "hashid" -> if (values["hash"].orEmpty().isBlank()) VErr(K.eHashRequired) else null
            "pwaudit" -> if (values["password"].orEmpty().isEmpty()) VErr(K.ePasswordRequired) else null
            else -> null
        }
    }

    /** Starts the action; null means it started, otherwise the reason it did not. */
    fun run(
        spec: ActionSpec,
        values: Map<String, String>,
        runtime: LinuxRuntime,
        sessions: SessionManager,
        s: Strings,
    ): VErr? {
        validate(spec, values)?.let { return it }

        return when (spec.kind) {
            ActionKind.ANALYSIS -> {
                val result = spec.analyse(values, s) ?: return VErr(K.eNothingAnalyse)
                sessions.runAnalysis(s[spec.title], result)
                null
            }
            ActionKind.LINUX -> {
                if (runtime.status.value.phase != RuntimePhase.READY) return VErr(K.eLinuxNotReady)
                val command = spec.command(values)
                if (command.isEmpty()) return VErr(K.eCmdEmpty)
                sessions.runLinux(s[spec.title], command, spec.timeoutSec, retries = 0, s = s)
            }
        }
    }

    /** Allow-listed custom command typed at the terminal prompt. */
    fun runCustom(line: String, runtime: LinuxRuntime, sessions: SessionManager, s: Strings): VErr? {
        val argv = Validate.splitCommand(line)
        if (argv.isEmpty()) return VErr(K.eCmdEmpty)
        Validate.command(argv)?.let { return it }
        if (runtime.status.value.phase != RuntimePhase.READY) return VErr(K.eLinuxNotReady)
        return sessions.runLinux(argv.first(), listOf("/bin/sh", "-lc", line), timeoutSec = 120, s = s)
    }

    private fun fileCheck(name: String): VErr? {
        Validate.fileName(name)?.let { return it }
        val file = exchangeFile(name) ?: return VErr(K.eBadFileName)
        if (!file.exists()) return VErr(K.eFileMissing)
        return null
    }
}
