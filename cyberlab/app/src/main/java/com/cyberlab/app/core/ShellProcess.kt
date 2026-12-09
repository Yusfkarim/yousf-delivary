package com.cyberlab.app.core

import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

/** Which stream a terminal line came from, so the UI can colour it. */
enum class LineStream { OUT, ERR, SYS }

/**
 * A child process launched through /system/bin/sh with a *known* pid.
 *
 * The pid matters: `exec` replaces the shell, so what we started is exactly what
 * we later signal. Every stop/restart path in CyberLab goes through [terminate]
 * or [forceKill], and proot is additionally started with `--kill-on-exit`, so no
 * traced children survive the parent. That is how we avoid zombies.
 */
class ShellProcess internal constructor(
    private val process: Process,
    internal val threads: MutableList<Thread>,
) {

    @Volatile
    var pid: Long = -1L
        internal set

    val alive: Boolean get() = process.isAlive

    val exitCode: Int? get() = if (process.isAlive) null else runCatching { process.exitValue() }.getOrNull()

    /** Graceful stop: SIGTERM to the pid, its process group and its children. */
    fun terminate() {
        signal("-TERM")
        runCatching { process.destroy() }
    }

    /** Last resort for a wedged session (SIGKILL). */
    fun forceKill() {
        signal("-KILL")
        runCatching { process.destroyForcibly() }
    }

    private fun signal(name: String) {
        val target = pid
        if (target <= 0L) return
        quiet(
            "/system/bin/sh",
            "-c",
            "kill $name $target 2>/dev/null; " +
                "kill $name -$target 2>/dev/null; " +
                "pkill $name -P $target 2>/dev/null; " +
                "exit 0",
        )
    }

    companion object {

        /** Fire-and-forget helper that never throws and never leaks a descriptor. */
        fun quiet(vararg command: String) {
            runCatching {
                val p = ProcessBuilder(*command).redirectErrorStream(true).start()
                runCatching { p.inputStream.close() }
            }
        }

        /** POSIX single-quote escaping; the only quoting the shell sees. */
        fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

        /**
         * Starts [args] with [env] in [workDir].
         *
         * @param onLine receives every output line (and system notes) as it arrives.
         * @param onExit receives the exit code once the process is gone.
         */
        fun start(
            args: List<String>,
            env: Map<String, String>,
            workDir: File,
            onLine: (LineStream, String) -> Unit,
            onExit: (Int) -> Unit,
        ): ShellProcess {
            val script = buildString {
                append("echo CYBERLAB_PID:\$\$")
                append("; exec")
                for (arg in args) {
                    append(' ')
                    append(quote(arg))
                }
            }

            val builder = ProcessBuilder("/system/bin/sh", "-c", script)
            builder.directory(workDir)
            builder.environment().putAll(env)
            val process = builder.start()

            val handle = ShellProcess(process, mutableListOf())
            val out = Thread({ pump(process.inputStream.bufferedReader(), LineStream.OUT, handle, onLine) }, "cyberlab-out")
            val err = Thread({ pump(process.errorStream.bufferedReader(), LineStream.ERR, handle, onLine) }, "cyberlab-err")
            out.isDaemon = true
            err.isDaemon = true
            handle.threads += out
            handle.threads += err
            out.start()
            err.start()

            val waiter = Thread({
                val code = runCatching { process.waitFor() }.getOrDefault(-1)
                // Give the readers a moment to drain the last lines.
                runCatching { out.join(1500L) }
                runCatching { err.join(1500L) }
                onExit(code)
            }, "cyberlab-wait")
            waiter.isDaemon = true
            waiter.start()

            return handle
        }

        private fun pump(
            reader: BufferedReader,
            stream: LineStream,
            handle: ShellProcess,
            onLine: (LineStream, String) -> Unit,
        ) {
            reader.use { input ->
                while (true) {
                    val line = runCatching { input.readLine() }.getOrNull() ?: break
                    if (line.startsWith("CYBERLAB_PID:")) {
                        handle.pid = line.removePrefix("CYBERLAB_PID:").trim().toLongOrNull() ?: -1L
                        continue
                    }
                    onLine(stream, line)
                }
            }
        }
    }
}
