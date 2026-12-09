package com.cyberlab.app.core

import java.io.File

/**
 * Validates, then executes an [ActionSpec]. One place decides what is allowed to
 * run, so the UI never has to.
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

    /** Returns null when the action may run, otherwise a human readable reason. */
    fun validate(spec: ActionSpec, values: Map<String, String>): String? {
        for (arg in spec.args) {
            val value = values[arg.key].orEmpty()
            if (value.isBlank() && !arg.filePicker) return "${arg.label} is required"
        }
        return when (spec.id) {
            "portcheck" -> {
                Validate.subnetTarget(values["subnet"].orEmpty(), Validate.primaryNetwork())
                    ?: Validate.ports(values["ports"].orEmpty())
            }
            "loggrep" -> Validate.pattern(values["pattern"].orEmpty()) ?: fileCheck(values["file"].orEmpty())
            "logtriage" -> fileCheck(values["file"].orEmpty())
            "hashid" -> if (values["hash"].orEmpty().isBlank()) "Paste a hash first" else null
            "pwaudit" -> if (values["password"].orEmpty().isEmpty()) "Enter a throwaway password" else null
            else -> null
        }
    }

    /** Starts the action; returns an error message or null when it started. */
    fun run(
        spec: ActionSpec,
        values: Map<String, String>,
        runtime: LinuxRuntime,
        sessions: SessionManager,
    ): String? {
        val problem = validate(spec, values)
        if (problem != null) return problem

        return when (spec.kind) {
            ActionKind.ANALYSIS -> {
                val result = spec.analyse(values) ?: return "Nothing to analyse"
                sessions.runAnalysis(spec.title, result)
                null
            }
            ActionKind.LINUX -> {
                if (runtime.status.value.phase != RuntimePhase.READY) {
                    return "Linux is not ready — initialise the rootfs first"
                }
                val command = spec.command(values)
                if (command.isEmpty()) return "Nothing to run"
                sessions.runLinux(spec.title, command, spec.timeoutSec)
            }
        }
    }

    /** Allow-listed custom command from the terminal prompt. */
    fun runCustom(line: String, runtime: LinuxRuntime, sessions: SessionManager): String? {
        val argv = Validate.splitCommand(line)
        if (argv.isEmpty()) return "Type a command"
        val problem = Validate.command(argv)
        if (problem != null) return problem
        if (runtime.status.value.phase != RuntimePhase.READY) {
            return "Linux is not ready — initialise the rootfs first"
        }
        return sessions.runLinux(argv.first(), listOf("/bin/sh", "-lc", line), timeoutSec = 120)
    }

    private fun fileCheck(name: String): String? {
        Validate.fileName(name)?.let { return it }
        val file = exchangeFile(name) ?: return "Unsupported file name"
        if (!file.exists()) return "That file is not in the exchange folder any more"
        return null
    }
}
