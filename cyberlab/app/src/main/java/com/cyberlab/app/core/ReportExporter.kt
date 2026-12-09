package com.cyberlab.app.core

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.cyberlab.app.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ReportFormat(val extension: String, val label: String, val mime: String) {
    JSON("json", "JSON", "application/json"),
    MARKDOWN("md", "Markdown", "text/markdown"),
    TEXT("txt", "TXT", "text/plain"),
    HTML("html", "HTML", "text/html"),
}

/**
 * Writes a session — command, timestamps, exit code and every output line — to a
 * self-contained file. HTML is print/PDF ready and loads nothing remote.
 */
class ReportExporter(private val context: Context, private val paths: Storage) {

    fun export(session: LiveSession, format: ReportFormat): File {
        val meta = session.meta.value
        val lines = session.lines.value
        val file = paths.newReportFile(format.extension, meta.title)
        val body = when (format) {
            ReportFormat.JSON -> json(meta, lines)
            ReportFormat.MARKDOWN -> markdown(meta, lines)
            ReportFormat.TEXT -> text(meta, lines)
            ReportFormat.HTML -> html(meta, lines)
        }
        file.writeText(body)
        return file
    }

    fun list(): List<File> =
        paths.reports.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun share(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = when (file.extension.lowercase(Locale.US)) {
                "json" -> "application/json"
                "md" -> "text/markdown"
                "html" -> "text/html"
                else -> "text/plain"
            }
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share report").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    // ------------------------------------------------------------- renderers

    private fun stamp(millis: Long?): String {
        if (millis == null || millis <= 0L) return "—"
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return format.format(Date(millis))
    }

    private fun duration(meta: SessionMeta): String {
        val end = meta.endedAt ?: return "running"
        val seconds = ((end - meta.startedAt) / 1000L).coerceAtLeast(0L)
        return "${seconds}s"
    }

    private fun json(meta: SessionMeta, lines: List<SessionLine>): String {
        val array = JSONArray()
        lines.forEach { line ->
            array.put(
                JSONObject().apply {
                    put("at", line.at)
                    put("stream", line.stream.name)
                    put("text", line.text)
                },
            )
        }
        return JSONObject().apply {
            put("app", "CyberLab")
            put("version", BuildConfig.VERSION_NAME)
            put("generatedAt", stamp(System.currentTimeMillis()))
            put(
                "session",
                JSONObject().apply {
                    put("id", meta.id)
                    put("title", meta.title)
                    put("command", meta.command)
                    put("kind", meta.kind.name)
                    put("startedAt", stamp(meta.startedAt))
                    put("endedAt", stamp(meta.endedAt))
                    put("duration", duration(meta))
                    put("state", meta.state.name)
                    put("exitCode", meta.exitCode ?: -1)
                },
            )
            put("output", array)
        }.toString(2)
    }

    private fun markdown(meta: SessionMeta, lines: List<SessionLine>): String = buildString {
        appendLine("# CyberLab report — ${meta.title}")
        appendLine()
        appendLine("| field | value |")
        appendLine("| --- | --- |")
        appendLine("| generated | ${stamp(System.currentTimeMillis())} |")
        appendLine("| session | `${meta.id}` |")
        appendLine("| kind | ${meta.kind.name} |")
        appendLine("| started | ${stamp(meta.startedAt)} |")
        appendLine("| ended | ${stamp(meta.endedAt)} |")
        appendLine("| duration | ${duration(meta)} |")
        appendLine("| state | **${meta.state.name}** |")
        appendLine("| exit code | ${meta.exitCode ?: "—"} |")
        appendLine()
        appendLine("## Command")
        appendLine()
        appendLine("```")
        appendLine(meta.command)
        appendLine("```")
        appendLine()
        appendLine("## Output")
        appendLine()
        appendLine("```")
        lines.forEach { line -> appendLine("[${line.stream.name}] ${line.text}") }
        appendLine("```")
        appendLine()
        appendLine("_Generated locally by CyberLab ${BuildConfig.VERSION_NAME}. No data left the device._")
    }

    private fun text(meta: SessionMeta, lines: List<SessionLine>): String = buildString {
        appendLine("CYBERLAB REPORT")
        appendLine("===============")
        appendLine("title     : ${meta.title}")
        appendLine("session   : ${meta.id}")
        appendLine("kind      : ${meta.kind.name}")
        appendLine("generated : ${stamp(System.currentTimeMillis())}")
        appendLine("started   : ${stamp(meta.startedAt)}")
        appendLine("ended     : ${stamp(meta.endedAt)}")
        appendLine("duration  : ${duration(meta)}")
        appendLine("state     : ${meta.state.name}")
        appendLine("exit code : ${meta.exitCode ?: -1}")
        appendLine()
        appendLine("COMMAND")
        appendLine(meta.command)
        appendLine()
        appendLine("OUTPUT")
        lines.forEach { line -> appendLine("[${line.stream.name}] ${line.text}") }
    }

    private fun html(meta: SessionMeta, lines: List<SessionLine>): String {
        val rows = buildString {
            lines.forEach { line ->
                val cls = when (line.stream) {
                    LineStream.ERR -> "err"
                    LineStream.SYS -> "sys"
                    LineStream.OUT -> "out"
                }
                append("<div class=\"line $cls\">[${line.stream.name}] ${escape(line.text)}</div>")
            }
        }
        return """
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>CyberLab — ${escape(meta.title)}</title>
<style>
  :root { color-scheme: dark; }
  body { margin:0; padding:24px; background:#05070A; color:#DCE7F3;
         font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
  h1 { font-size:20px; letter-spacing:.06em; color:#22D3EE; margin:0 0 4px; }
  .sub { color:#7C8CA0; font-size:12px; margin-bottom:18px; }
  .card { background:#0B1016; border:1px solid #1B2836; border-radius:14px; padding:16px; margin-bottom:16px; }
  table { border-collapse:collapse; font-size:12.5px; width:100%; }
  td { padding:4px 8px; border-bottom:1px solid #16202B; }
  td:first-child { color:#7C8CA0; width:130px; }
  pre { white-space:pre-wrap; word-break:break-word; font-size:12.5px; line-height:1.5; margin:0; }
  .line { white-space:pre-wrap; word-break:break-word; }
  .err { color:#FB7185; }
  .sys { color:#34D399; }
  .out { color:#DCE7F3; }
  .badge { display:inline-block; padding:2px 10px; border-radius:999px; background:#0E2A33;
           color:#22D3EE; font-size:11px; letter-spacing:.08em; }
  footer { color:#55647A; font-size:11px; margin-top:20px; }
</style>
</head>
<body>
<h1>CYBERLAB REPORT</h1>
<div class="sub">${escape(meta.title)} · <span class="badge">${meta.state.name}</span></div>
<div class="card">
<table>
  <tr><td>session</td><td>${escape(meta.id)}</td></tr>
  <tr><td>kind</td><td>${escape(meta.kind.name)}</td></tr>
  <tr><td>generated</td><td>${stamp(System.currentTimeMillis())}</td></tr>
  <tr><td>started</td><td>${stamp(meta.startedAt)}</td></tr>
  <tr><td>ended</td><td>${stamp(meta.endedAt)}</td></tr>
  <tr><td>duration</td><td>${duration(meta)}</td></tr>
  <tr><td>exit code</td><td>${meta.exitCode ?: -1}</td></tr>
</table>
</div>
<div class="card"><pre>${escape(meta.command)}</pre></div>
<div class="card"><pre>$rows</pre></div>
<footer>Generated locally by CyberLab ${BuildConfig.VERSION_NAME}. No data left the device.</footer>
</body>
</html>
        """.trimIndent()
    }

    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
