package com.cyberlab.app.core

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.cyberlab.app.BuildConfig
import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.Lang
import com.cyberlab.app.i18n.Strings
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
 * Labels follow the in-app language; command and output stay LTR.
 */
class ReportExporter(private val context: Context, private val paths: Storage) {

    fun export(session: LiveSession, format: ReportFormat, lang: Lang, s: Strings): File {
        val meta = session.meta.value
        val lines = session.lines.value
        val file = paths.newReportFile(format.extension, meta.title)
        val body = when (format) {
            ReportFormat.JSON -> json(meta, lines, lang.code, s)
            ReportFormat.MARKDOWN -> markdown(meta, lines, lang, s)
            ReportFormat.TEXT -> text(meta, lines, lang, s)
            ReportFormat.HTML -> html(meta, lines, lang, s)
        }
        file.writeText(body)
        return file
    }

    fun list(): List<File> =
        paths.reports.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun share(file: File, s: Strings) {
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
        val chooser = Intent.createChooser(intent, s[K.repShare]).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    // ------------------------------------------------------------- renderers

    private fun stamp(millis: Long?): String {
        if (millis == null || millis <= 0L) return "—"
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(millis))
    }

    private fun duration(meta: SessionMeta, s: Strings): String =
        if (meta.endedAt == null) s[K.stRunning] else Fmt.duration(meta.durationMs)

    private fun json(meta: SessionMeta, lines: List<SessionLine>, lang: String, s: Strings): String {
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
            put("app", s[K.appLatin])
            put("appLocalised", s[K.appName])
            put("version", BuildConfig.VERSION_NAME)
            put("language", lang)
            put("title", s[K.repTitle])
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
                    put("duration", duration(meta, s))
                    put("state", meta.state.name)
                    put("stateLabel", Fmt.state(meta.state, s))
                    put("exitCode", meta.exitCode ?: -1)
                },
            )
            put("output", array)
        }.toString(2)
    }

    private fun markdown(meta: SessionMeta, lines: List<SessionLine>, lang: Lang, s: Strings): String = buildString {
        appendLine("# ${s[K.repTitle]} — ${meta.title}")
        appendLine()
        appendLine("| ${s[K.anInput]} | ${s[K.repSession]} |")
        appendLine("| --- | --- |")
        appendLine("| ${s[K.repGenerated]} | ${stamp(System.currentTimeMillis())} |")
        appendLine("| ${s[K.repSession]} | `${meta.id}` |")
        appendLine("| ${s[K.repKind]} | ${meta.kind.name} |")
        appendLine("| ${s[K.repStarted]} | ${stamp(meta.startedAt)} |")
        appendLine("| ${s[K.repEnded]} | ${stamp(meta.endedAt)} |")
        appendLine("| ${s[K.repDuration]} | ${duration(meta, s)} |")
        appendLine("| ${s[K.repState]} | **${Fmt.state(meta.state, s)}** |")
        appendLine("| ${s[K.repExit]} | ${meta.exitCode ?: "—"} |")
        appendLine()
        appendLine("## ${s[K.repCommand]}")
        appendLine()
        appendLine("```")
        appendLine(meta.command)
        appendLine("```")
        appendLine()
        appendLine("## ${s[K.repOutput]}")
        appendLine()
        appendLine("```")
        lines.forEach { line -> appendLine("[${line.stream.name}] ${line.text}") }
        appendLine("```")
        appendLine()
        appendLine("_${s[K.repFooter]}_")
    }

    private fun text(meta: SessionMeta, lines: List<SessionLine>, lang: Lang, s: Strings): String = buildString {
        appendLine("${s[K.appLatin].uppercase(Locale.US)} — ${s[K.repTitle]}")
        appendLine("=".repeat(30))
        appendLine("${s[K.repSession].padEnd(12)}: ${meta.title}")
        appendLine("id          : ${meta.id}")
        appendLine("${s[K.repKind].padEnd(12)}: ${meta.kind.name}")
        appendLine("${s[K.repGenerated].padEnd(12)}: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
        appendLine("${s[K.repStarted].padEnd(12)}: ${stamp(meta.startedAt)}")
        appendLine("${s[K.repEnded].padEnd(12)}: ${stamp(meta.endedAt)}")
        appendLine("${s[K.repDuration].padEnd(12)}: ${duration(meta, s)}")
        appendLine("${s[K.repState].padEnd(12)}: ${Fmt.state(meta.state, s)}")
        appendLine("${s[K.repExit].padEnd(12)}: ${meta.exitCode ?: -1}")
        appendLine()
        appendLine(s[K.repCommand].uppercase(Locale.US))
        appendLine(meta.command)
        appendLine()
        appendLine(s[K.repOutput].uppercase(Locale.US))
        lines.forEach { line -> appendLine("[${line.stream.name}] ${line.text}") }
        appendLine()
        appendLine(s[K.repFooter])
        appendLine("lang: ${lang.code}")
    }

    private fun html(meta: SessionMeta, lines: List<SessionLine>, lang: Lang, s: Strings): String {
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
        val dir = if (lang.isRtl) "rtl" else "ltr"
        val align = if (lang.isRtl) "right" else "left"
        return """
<!doctype html>
<html lang="${lang.code}" dir="$dir">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${escape(s[K.repTitle])} — ${escape(meta.title)}</title>
<style>
  :root { color-scheme: dark; }
  body { margin:0; padding:24px; background:#05070A; color:#DCE7F3;
         font-family: ui-monospace, SFMono-Regular, Menlo, monospace; text-align:$align; }
  h1 { font-size:20px; letter-spacing:.06em; color:#00F0FF; margin:0 0 4px; }
  .sub { color:#7C8CA0; font-size:12px; margin-bottom:18px; }
  .card { background:#0B1016; border:1px solid #1B2836; border-radius:14px; padding:16px; margin-bottom:16px; }
  table { border-collapse:collapse; font-size:12.5px; width:100%; }
  td { padding:4px 8px; border-bottom:1px solid #16202B; }
  td:first-child { color:#7C8CA0; width:150px; }
  pre { white-space:pre-wrap; word-break:break-word; font-size:12.5px; line-height:1.5; margin:0;
        direction:ltr; text-align:left; }
  .line { white-space:pre-wrap; word-break:break-word; direction:ltr; text-align:left; }
  .err { color:#FB7185; }
  .sys { color:#00FF9D; }
  .out { color:#DCE7F3; }
  .badge { display:inline-block; padding:2px 10px; border-radius:999px; background:#0E2A33;
           color:#00F0FF; font-size:11px; letter-spacing:.08em; }
  footer { color:#55647A; font-size:11px; margin-top:20px; }
</style>
</head>
<body>
<h1>${escape(s[K.repTitle])}</h1>
<div class="sub">${escape(meta.title)} · <span class="badge">${escape(Fmt.state(meta.state, s))}</span></div>
<div class="card">
<table>
  <tr><td>${s[K.repSession]}</td><td>${escape(meta.id)}</td></tr>
  <tr><td>${s[K.repKind]}</td><td>${escape(meta.kind.name)}</td></tr>
  <tr><td>${s[K.repGenerated]}</td><td>${stamp(System.currentTimeMillis())}</td></tr>
  <tr><td>${s[K.repStarted]}</td><td>${stamp(meta.startedAt)}</td></tr>
  <tr><td>${s[K.repEnded]}</td><td>${stamp(meta.endedAt)}</td></tr>
  <tr><td>${s[K.repDuration]}</td><td>${duration(meta, s)}</td></tr>
  <tr><td>${s[K.repExit]}</td><td>${meta.exitCode ?: -1}</td></tr>
</table>
</div>
<div class="card"><pre>${escape(meta.command)}</pre></div>
<div class="card"><pre>$rows</pre></div>
<footer>${escape(s[K.repFooter])} · ${s[K.appLatin]} ${BuildConfig.VERSION_NAME}</footer>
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
