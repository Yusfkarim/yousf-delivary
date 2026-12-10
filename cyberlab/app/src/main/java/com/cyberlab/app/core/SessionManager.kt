package com.cyberlab.app.core

import android.content.Context
import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.Strings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class SessionState { RUNNING, DONE, FAILED, STOPPED, TIMEOUT }

enum class SessionKind { LINUX, ANALYSIS }

data class SessionLine(
    val text: String,
    val stream: LineStream,
    val at: Long = System.currentTimeMillis(),
)

data class SessionMeta(
    val id: String,
    val title: String,
    val command: String,
    val kind: SessionKind,
    val startedAt: Long,
    val endedAt: Long? = null,
    val state: SessionState = SessionState.RUNNING,
    val exitCode: Int? = null,
) {
    val durationMs: Long get() = (endedAt ?: System.currentTimeMillis()) - startedAt
}

/** One runnable session with a bounded, observable line buffer. */
class LiveSession(initial: SessionMeta) {

    val meta = MutableStateFlow(initial)

    private val _lines = MutableStateFlow<List<SessionLine>>(emptyList())
    val lines: StateFlow<List<SessionLine>> = _lines.asStateFlow()

    internal fun append(line: SessionLine) {
        val current = _lines.value
        val next = if (current.size >= MAX_LINES) {
            current.subList(current.size - MAX_LINES + 1, current.size).toMutableList().apply { add(line) }
        } else {
            current + line
        }
        _lines.value = next
    }

    internal fun appendAll(items: List<SessionLine>) {
        items.forEach { append(it) }
    }

    internal fun finish(state: SessionState, exitCode: Int?) {
        if (meta.value.state != SessionState.RUNNING) return
        meta.value = meta.value.copy(state = state, exitCode = exitCode, endedAt = System.currentTimeMillis())
    }

    internal fun markTimeout() {
        meta.value = meta.value.copy(state = SessionState.TIMEOUT)
    }

    companion object {
        const val MAX_LINES = 3000
        const val ARCHIVE_LIMIT = 6
    }
}

/**
 * Runs sessions one at a time, streams their output, enforces timeout/retry/rate
 * limits and keeps a small archive for reports.
 */
class SessionManager(
    private val context: Context,
    private val runtime: LinuxRuntime,
    private val paths: Storage,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _active = MutableStateFlow<LiveSession?>(null)
    val active: StateFlow<LiveSession?> = _active.asStateFlow()

    private val _archive = MutableStateFlow<List<LiveSession>>(emptyList())
    val archive: StateFlow<List<LiveSession>> = _archive.asStateFlow()

    private val _history = MutableStateFlow(loadHistory())
    val history: StateFlow<List<SessionMeta>> = _history.asStateFlow()

    private var process: ShellProcess? = null
    private var watchdog: Job? = null
    private var stopRequested = false
    private var lastStartAt = 0L

    // ------------------------------------------------------------------ runs

    /** Starts a Linux session. Returns null when it started, otherwise the reason. */
    fun runLinux(
        title: String,
        command: List<String>,
        timeoutSec: Int = 120,
        retries: Int = 0,
        minIntervalMs: Long = 1200L,
        s: Strings,
    ): VErr? {
        if (_active.value?.meta?.value?.state == SessionState.RUNNING) {
            return VErr(K.eSessionBusy)
        }
        val now = System.currentTimeMillis()
        val waitMs = minIntervalMs - (now - lastStartAt)
        if (waitMs > 0L) {
            return VErr(K.eRateLimit, (waitMs / 1000L + 1L).toInt())
        }
        lastStartAt = now
        stopRequested = false

        val session = LiveSession(
            SessionMeta(
                id = UUID.randomUUID().toString(),
                title = title,
                command = command.joinToString(" "),
                kind = SessionKind.LINUX,
                startedAt = now,
            ),
        )
        _active.value = session
        session.append(SessionLine("▸ $title · ${s[K.sysStarted]}", LineStream.SYS))
        session.append(SessionLine("▸ ${command.joinToString(" ")}", LineStream.SYS))

        launchAttempt(session, command, timeoutSec.coerceIn(5, 1800), retries.coerceIn(0, 3), attempt = 1, s = s)
        return null
    }

    /** Records a purely local analysis (hash/password/log) as a session. */
    fun runAnalysis(title: String, result: AnalysisResult): LiveSession {
        val session = LiveSession(
            SessionMeta(
                id = UUID.randomUUID().toString(),
                title = title,
                command = "local analysis",
                kind = SessionKind.ANALYSIS,
                startedAt = System.currentTimeMillis(),
            ),
        )
        session.append(SessionLine("▸ $title", LineStream.SYS))
        session.appendAll(
            result.findings.map { finding ->
                val tag = when (finding.severity) {
                    Severity.CRITICAL -> "!!"
                    Severity.WARN -> " !"
                    Severity.OK -> " ✓"
                    Severity.INFO -> " ·"
                }
                SessionLine("$tag ${finding.label}: ${finding.value}", LineStream.SYS)
            },
        )
        result.notes.forEach { note -> session.append(SessionLine("   $note", LineStream.OUT)) }
        session.finish(SessionState.DONE, 0)
        _active.value = session
        archive(session)
        return session
    }

    fun stop(s: Strings) {
        stopRequested = true
        val session = _active.value ?: return
        session.append(SessionLine("■ ${s[K.sysStopRequested]}", LineStream.SYS))
        val handle = process
        if (handle != null) {
            handle.terminate()
            val target = handle
            scope.launch {
                delay(2500)
                if (target.alive) {
                    target.forceKill()
                    session.append(SessionLine("■ ${s[K.sysSigkill]}", LineStream.SYS))
                }
            }
        } else {
            session.finish(SessionState.STOPPED, null)
        }
    }

    fun clearActive() {
        if (_active.value?.meta?.value?.state != SessionState.RUNNING) {
            _active.value = null
        }
    }

    fun clearHistory() {
        _history.value = emptyList()
        _archive.value = emptyList()
        runCatching { paths.history.delete() }
    }

    // ------------------------------------------------------------- internals

    private fun launchAttempt(
        session: LiveSession,
        command: List<String>,
        timeoutSec: Int,
        retries: Int,
        attempt: Int,
        s: Strings,
    ) {
        if (attempt > 1) {
            session.append(SessionLine("↻ ${s.f(K.sysRetry, attempt, retries + 1)}", LineStream.SYS))
        }
        val handle = runtime.launch(
            command = command,
            onLine = { stream, text -> session.append(SessionLine(text, stream)) },
            onExit = { code ->
                scope.launch {
                    val state = session.meta.value.state
                    val failed = code != 0
                    when {
                        state == SessionState.TIMEOUT || state == SessionState.STOPPED -> {
                            session.append(SessionLine("■ ${s.f(K.sysEndedCode, code)}", LineStream.SYS))
                            finish(session, if (stopRequested) SessionState.STOPPED else SessionState.TIMEOUT, code)
                        }
                        failed && attempt <= retries ->
                            launchAttempt(session, command, timeoutSec, retries, attempt + 1, s)
                        else -> {
                            session.append(
                                SessionLine(
                                    if (failed) "✗ ${s.f(K.sysFailedCode, code)}" else "✓ ${s[K.sysFinishedOk]}",
                                    LineStream.SYS,
                                ),
                            )
                            finish(session, if (failed) SessionState.FAILED else SessionState.DONE, code)
                        }
                    }
                }
            },
        )

        process = handle
        watchdog?.cancel()
        if (handle != null) {
            watchdog = scope.launch {
                delay(timeoutSec * 1000L)
                if (session.meta.value.state == SessionState.RUNNING) {
                    session.append(SessionLine("⏱ ${s.f(K.sysTimeout, timeoutSec)}", LineStream.SYS))
                    session.markTimeout()
                    handle.forceKill()
                }
            }
        }
    }

    private fun finish(session: LiveSession, state: SessionState, code: Int?) {
        watchdog?.cancel()
        watchdog = null
        session.finish(state, code)
        archive(session)
    }

    private fun archive(session: LiveSession) {
        val current = _archive.value
        _archive.value = (listOf(session) + current.filterNot { it.meta.value.id == session.meta.value.id })
            .take(LiveSession.ARCHIVE_LIMIT)
        persistHistory(session.meta.value)
    }

    // -------------------------------------------------------------- history

    private fun persistHistory(meta: SessionMeta) {
        val entries = (_history.value.filterNot { it.id == meta.id } + meta).takeLast(60)
        _history.value = entries
        runCatching {
            val array = JSONArray()
            entries.forEach { item ->
                array.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        put("command", item.command)
                        put("kind", item.kind.name)
                        put("startedAt", item.startedAt)
                        put("endedAt", item.endedAt ?: 0L)
                        put("state", item.state.name)
                        put("exitCode", item.exitCode ?: -999)
                    },
                )
            }
            paths.history.writeText(array.toString())
        }
    }

    private fun loadHistory(): List<SessionMeta> {
        return runCatching {
            if (!paths.history.exists()) return emptyList()
            val array = JSONArray(paths.history.readText())
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                SessionMeta(
                    id = item.optString("id"),
                    title = item.optString("title"),
                    command = item.optString("command"),
                    kind = runCatching { SessionKind.valueOf(item.optString("kind")) }.getOrDefault(SessionKind.LINUX),
                    startedAt = item.optLong("startedAt"),
                    endedAt = item.optLong("endedAt").takeIf { it > 0L },
                    state = runCatching { SessionState.valueOf(item.optString("state")) }.getOrDefault(SessionState.DONE),
                    exitCode = item.optInt("exitCode").takeIf { it != -999 },
                )
            }
        }.getOrDefault(emptyList())
    }
}
