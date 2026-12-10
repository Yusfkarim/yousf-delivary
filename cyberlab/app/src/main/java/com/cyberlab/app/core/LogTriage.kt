package com.cyberlab.app.core

import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.Strings
import java.io.File

/**
 * Local log triage: reads only the file the user picked, never uploads anything.
 * Produces counts, the worst offenders, error bursts and representative lines.
 */
object LogTriage {

    private val ERROR = Regex(
        "(?i)\\b(fatal|critical|crit|error|err|fail(?:ed|ure)?|exception|denied|refused|timeout|panic|segfault|oom)\\b",
    )
    private val WARN = Regex("(?i)\\b(warn(?:ing)?|deprecated|retry|retrying|slow|throttl)\\b")
    private val IPV4 = Regex("\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b")
    private val TIMESTAMP = Regex("\\b\\d{4}-\\d{2}-\\d{2}[ T]\\d{2}:\\d{2}:\\d{2}\\b")
    private val MINUTE = Regex("\\b\\d{4}-\\d{2}-\\d{2}[ T]\\d{2}:\\d{2}\\b")
    private val NOISE = Regex("(0x[0-9a-fA-F]+|\\d{2,}|[0-9a-f]{8,}|\\s+)")

    fun triage(file: File, s: Strings, maxLines: Int = 20_000): AnalysisResult {
        if (!file.exists() || !file.canRead()) {
            return AnalysisResult(
                s[K.aLogTriageT],
                listOf(Finding(s[K.anFile], s[K.eFileMissing], Severity.WARN)),
                listOf(s[K.eFileMissing]),
            )
        }

        var total = 0
        var errors = 0
        var warnings = 0
        var truncated = false
        val samples = mutableListOf<String>()
        val templates = mutableMapOf<String, Int>()
        val ips = mutableMapOf<String, Int>()
        val burst = mutableMapOf<String, Int>()
        var firstStamp: String? = null
        var lastStamp: String? = null

        file.bufferedReader().useLines { lines ->
            for (line in lines) {
                if (total >= maxLines) {
                    truncated = true
                    break
                }
                total++
                if (line.isBlank()) continue

                TIMESTAMP.find(line)?.value?.let { stamp ->
                    if (firstStamp == null) firstStamp = stamp
                    lastStamp = stamp
                }

                val isError = ERROR.containsMatchIn(line)
                val isWarn = !isError && WARN.containsMatchIn(line)
                if (isError) errors++ else if (isWarn) warnings++

                if (isError) {
                    MINUTE.find(line)?.value?.let { minute ->
                        burst[minute] = (burst[minute] ?: 0) + 1
                    }
                }

                if (isError || isWarn) {
                    for (match in IPV4.findAll(line)) {
                        ips[match.value] = (ips[match.value] ?: 0) + 1
                    }
                    val template = NOISE.replace(line.trim(), " ").take(90)
                    templates[template] = (templates[template] ?: 0) + 1
                    if (samples.size < 12) samples += line.trim().take(180)
                }
            }
        }

        val findings = mutableListOf<Finding>()
        findings += Finding(
            s[K.anLines],
            total.toString() + if (truncated) " ${s[K.anCapped]}" else "",
        )
        findings += Finding(
            s[K.anErrors],
            errors.toString(),
            when {
                errors == 0 -> Severity.OK
                errors < 10 -> Severity.WARN
                else -> Severity.CRITICAL
            },
        )
        findings += Finding(s[K.anWarnings], warnings.toString(), if (warnings > 0) Severity.WARN else Severity.OK)
        findings += Finding(s[K.anHosts], ips.size.toString(), Severity.INFO)
        if (firstStamp != null || lastStamp != null) {
            findings += Finding(s[K.anWindow], "${firstStamp ?: "?"} → ${lastStamp ?: "?"}", Severity.INFO)
        }

        val worstBurst = burst.entries.maxByOrNull { it.value }
        if (worstBurst != null && worstBurst.value >= 5) {
            findings += Finding(
                s.f(K.anBurst, worstBurst.value),
                worstBurst.key,
                if (worstBurst.value >= 20) Severity.CRITICAL else Severity.WARN,
            )
        } else {
            findings += Finding(s[K.anQuiet], "-", Severity.OK)
        }

        val notes = mutableListOf<String>()
        val hottest = templates.entries.sortedByDescending { it.value }.take(5)
        if (hottest.isNotEmpty()) {
            notes += s[K.anTopMessages]
            notes += hottest.map { (template, count) -> "  ×$count  $template" }
        }
        val noisiestHosts = ips.entries.sortedByDescending { it.value }.take(5)
        if (noisiestHosts.isNotEmpty()) {
            notes += s[K.anTopHosts]
            notes += noisiestHosts.map { (host, count) -> "  $host (×$count)" }
        }
        if (samples.isNotEmpty()) {
            notes += s[K.anSamples]
            notes += samples.map { "  $it" }
        }
        if (truncated) notes += s.f(K.anTruncated, maxLines)

        return AnalysisResult("${s[K.aLogTriageT]} · ${file.name}", findings, notes)
    }
}
