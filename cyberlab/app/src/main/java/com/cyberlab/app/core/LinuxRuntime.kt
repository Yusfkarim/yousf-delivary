package com.cyberlab.app.core

import android.content.Context
import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.Strings
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

enum class RuntimePhase { NOT_READY, WORKING, READY, FAILED }

data class RuntimeStatus(
    val phase: RuntimePhase = RuntimePhase.NOT_READY,
    val messageKey: K = K.rtMissingRootfs,
    val messageArg: Any? = null,
    val progress: Float = 0f,
    val installed: Boolean = false,
) {
    fun message(s: Strings): String = if (messageArg == null) s[messageKey] else s.f(messageKey, messageArg)
}

/**
 * Owns the embedded Debian environment.
 *
 * Layout on device (all under `filesDir/cyberlab/linux`):
 *   debian/    proot rootfs, HOME=/root inside it (persists across restarts)
 *   exchange/  bound to /exchange so user-picked files are reachable
 *
 * `proot` itself is shipped inside the APK as a native library
 * (`lib/<abi>/libproot.so`) because Android 10+ forbids executing binaries that
 * live in writable app storage.
 */
class LinuxRuntime(private val context: Context, private val paths: Storage) {

    private val _status = MutableStateFlow(RuntimeStatus())
    val status: StateFlow<RuntimeStatus> = _status.asStateFlow()

    val prootBinary: File get() = File(context.applicationInfo.nativeLibraryDir, "libproot.so")

    init {
        refresh()
    }

    fun refresh() {
        val installed = paths.rootfsInstalled()
        val prootOk = prootBinary.exists()
        _status.value = when {
            !installed -> RuntimeStatus(
                phase = RuntimePhase.NOT_READY,
                messageKey = K.rtMissingRootfs,
                progress = 0f,
                installed = false,
            )
            !prootOk -> RuntimeStatus(
                phase = RuntimePhase.FAILED,
                messageKey = K.rtProotMissing,
                progress = 1f,
                installed = true,
            )
            else -> RuntimeStatus(
                phase = RuntimePhase.READY,
                messageKey = K.rtReadyMsg,
                messageArg = paths.rootfs.absolutePath,
                progress = 1f,
                installed = true,
            )
        }
    }

    /** Environment inside the container. Everything persists in the rootfs. */
    fun environment(): Map<String, String> = linkedMapOf(
        "HOME" to "/root",
        "PATH" to "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
        "TMPDIR" to "/tmp",
        "TMP" to "/tmp",
        "TEMP" to "/tmp",
        "LANG" to "C.UTF-8",
        "LC_ALL" to "C.UTF-8",
        "TERM" to "xterm-256color",
        "USER" to "root",
        "LOGNAME" to "root",
        "SHELL" to "/bin/bash",
        "PWD" to "/root",
        "XDG_CONFIG_HOME" to "/root/.config",
        "XDG_DATA_HOME" to "/root/.local/share",
        "XDG_CACHE_HOME" to "/root/.cache",
        "XDG_STATE_HOME" to "/root/.local/state",
        "PS1" to "\\[\\e[38;5;51m\\]cyberlab\\[\\e[0m\\]:\\w# ",
    )

    fun prootArgs(command: List<String>): List<String> {
        val args = mutableListOf(
            prootBinary.absolutePath,
            "--kill-on-exit",
            "-0",
            "--link2symlink",
            "-r", paths.rootfs.absolutePath,
            "-w", "/root",
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "-b", "${paths.exchange.absolutePath}:/exchange",
            "/usr/bin/env", "-i",
        )
        for ((key, value) in environment()) {
            args += "$key=$value"
        }
        args += command
        return args
    }

    /** /bin/sh -lc "…" inside the container. */
    fun sh(script: String): List<String> = listOf("/bin/sh", "-lc", script)

    fun launch(
        command: List<String>,
        onLine: (LineStream, String) -> Unit,
        onExit: (Int) -> Unit,
    ): ShellProcess? {
        if (!paths.rootfsInstalled()) {
            onLine(LineStream.SYS, "rootfs missing")
            onExit(-1)
            return null
        }
        if (!prootBinary.exists()) {
            onLine(LineStream.SYS, "libproot.so missing")
            onExit(-2)
            return null
        }
        return ShellProcess.start(
            args = prootArgs(command),
            env = emptyMap(),
            workDir = paths.linux,
            onLine = onLine,
            onExit = onExit,
        )
    }

    // ------------------------------------------------------------- bootstrap

    /** Tries the built-in sources in order; a single typed URL is used as-is. */
    suspend fun bootstrap(typed: String): Result<Unit> = bootstrap(RootfsSource.resolve(typed))

    suspend fun bootstrap(sources: List<String>): Result<Unit> = withContext(Dispatchers.IO) {
        val queue = sources.map { it.trim() }.filter { it.isNotEmpty() }
        if (queue.isEmpty()) {
            return@withContext fail(IllegalArgumentException("no rootfs source"))
        }
        var last: Throwable? = null
        for ((index, url) in queue.withIndex()) {
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                last = IllegalArgumentException("The rootfs URL must start with http:// or https://")
                continue
            }
            try {
                installFrom(url, index, queue.size)
                return@withContext Result.success(Unit)
            } catch (t: Throwable) {
                last = t
                runCatching { File(paths.downloads, "rootfs" + extensionOf(url)).delete() }
            }
        }
        fail(last ?: IllegalStateException("rootfs bootstrap failed"))
    }

    /** Download → unpack → helpers. Throws; the caller decides about fallbacks. */
    private fun installFrom(url: String, index: Int, total: Int) {
        val archive = File(paths.downloads, "rootfs" + extensionOf(url))

        if (total > 1) {
            update(RuntimePhase.WORKING, K.bsTrying, "${index + 1}/$total", 0.01f)
        }
        update(RuntimePhase.WORKING, K.rtDl, 0, 0.02f)
        download(url, archive) { fraction ->
            update(RuntimePhase.WORKING, K.rtDl, (fraction * 100).toInt(), 0.02f + fraction * 0.68f)
        }

        update(RuntimePhase.WORKING, K.rtUnpack, 0, 0.72f)
        paths.rootfs.deleteRecursively()
        paths.rootfs.mkdirs()
        var lastTick = 0L
        TarExtractor.extract(archive, paths.rootfs) { written ->
            val slot = written / (16L * 1024 * 1024)
            if (slot != lastTick) {
                lastTick = slot
                update(RuntimePhase.WORKING, K.rtUnpack, (written / (1024 * 1024)).toInt(), 0.72f)
            }
        }
        archive.delete()

        update(RuntimePhase.WORKING, K.rtHelpers, 0.94f)
        installHelpers()
        refresh()
        if (!paths.rootfsInstalled()) {
            throw IllegalStateException("the archive did not contain bin/sh")
        }
    }

    private fun fail(cause: Throwable): Result<Unit> {
        _status.value = RuntimeStatus(
            phase = RuntimePhase.FAILED,
            messageKey = K.bsFailed,
            messageArg = cause.message ?: cause.javaClass.simpleName,
            progress = 0f,
            installed = paths.rootfsInstalled(),
        )
        return Result.failure(cause)
    }

    fun reset() {
        paths.rootfs.deleteRecursively()
        refresh()
    }

    private fun update(phase: RuntimePhase, key: K, arg: Any?, progress: Float) {
        _status.value = RuntimeStatus(
            phase = phase,
            messageKey = key,
            messageArg = arg,
            progress = progress.coerceIn(0f, 1f),
            installed = paths.rootfsInstalled(),
        )
    }

    private fun update(phase: RuntimePhase, key: K, progress: Float) = update(phase, key, null, progress)

    /** Keeps the archive suffix so the extractor picks gzip/xz/plain. */
    private fun extensionOf(url: String): String {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            path.endsWith(".tar.xz") || path.endsWith(".txz") -> ".tar.xz"
            path.endsWith(".tar.gz") || path.endsWith(".tgz") -> ".tar.gz"
            path.endsWith(".tar") -> ".tar"
            else -> ".tar.gz"
        }
    }

    private fun download(url: String, target: File, onProgress: (Float) -> Unit) {
        target.parentFile?.mkdirs()
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "CyberLab/1.0 (Android)")
                connect()
            }
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${connection.responseCode} while downloading the rootfs")
            }
            val total = connection.contentLengthLong
            var copied = 0L
            connection.inputStream.use { input ->
                FileOutputStream(target).use { out ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        copied += n
                        if (total > 0) onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                    out.flush()
                }
            }
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    /** Copies the assets/linux helpers into /opt/cyberlab and wires DNS + bashrc. */
    private fun installHelpers() {
        val helperDir = File(paths.rootfs, "opt/cyberlab")
        helperDir.mkdirs()
        val names = runCatching { context.assets.list("linux")?.toList() ?: emptyList() }.getOrDefault(emptyList())
        for (name in names) {
            runCatching {
                val target = File(helperDir, name)
                context.assets.open("linux/$name").use { input ->
                    FileOutputStream(target).use { out -> input.copyTo(out) }
                }
                target.setReadable(true, false)
                target.setExecutable(true, false)
            }
        }

        // DNS: Android has no /etc/resolv.conf, so we write the live resolvers in.
        val servers = dnsServers()
        if (servers.isNotEmpty()) {
            val resolv = File(paths.rootfs, "etc/resolv.conf")
            resolv.parentFile?.mkdirs()
            runCatching {
                resolv.writeText(servers.joinToString("\n") { "nameserver $it" } + "\n")
            }
        }

        val bashrc = File(paths.rootfs, "root/.bashrc")
        if (!bashrc.exists()) {
            runCatching {
                bashrc.parentFile?.mkdirs()
                bashrc.writeText(
                    """
                    # CyberLab shell
                    export PS1='\[\e[38;5;51m\]cyberlab\[\e[0m\]:\w# '
                    export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
                    alias ll='ls -alF'
                    alias ports='ss -tulpn'
                    cd /root 2>/dev/null || true
                    """.trimIndent() + "\n",
                )
            }
        }
    }

    private fun dnsServers(): List<String> {
        return runCatching {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return emptyList()
            val network = manager.activeNetwork ?: return emptyList()
            val props = manager.getLinkProperties(network) ?: return emptyList()
            props.dnsServers.mapNotNull { it.hostAddress }
        }.getOrDefault(emptyList())
    }
}
