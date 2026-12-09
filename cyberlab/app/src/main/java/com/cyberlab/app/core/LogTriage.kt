package com.cyberlab.app.core

import java.io.File

/**
 * Local log triage: reads only the file the user picked, never uploads anything.
 * Produces counts, the worst offenders and a handful of representative lines.
 */
object LogTriage {

    private val ERROR = Regex(
        "(?i)\\b(fatal|critical|crit|error|err|fail(?:ed|ure)?|exception|denied|refused|timeout|panic|segfault|oom)\\b",
    )
    private val WARN = Regex("(?i)\\b(warn(?:ing)?|deprecated|retry|retrying|slow|throttl)\\b")
    private val IPV4 = Regex("\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b")
    private val TIMESTAMP = Regex("\\b\\d{4}-\\d{2}-\\d{2}[ T]\\d{2}:\\d{2}:\\d{2}\\b")
    private val NOISE = Regex("(0x[0-9a-fA-F]+|\\d{2,}|[0-9a-f]{8,}|\\s+)")

    fun triage(file: File, maxLines: Int = 20_000): AnalysisResult {
        if (!file.exists() || !file.canRead()) {
            return AnalysisResult(
                "Log triage",
                listOf(Finding("File", "unreadable", Severity.WARN)),
                listOf("Pick a file again — the exchange copy may have been cleaned up."),
            )
        }

        var total = 0
        var errors = 0
        var warnings = 0
        var truncated = false
        val samples = mutableListOf<String>()
        val templates = mutableMapOf<String, Int>()
        val ips = mutableMapOf<String, Int>()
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

                if (TIMESTAMP.containsMatchIn(line)) {
                    val stamp = TIMESTAMP.find(line)?.value
                    if (stamp != null) {
                        if (firstStamp == null) firstStamp = stamp
                        lastStamp = stamp
                    }
                }

                val isError = ERROR.containsMatchIn(line)
                val isWarn = !isError && WARN.containsMatchIn(line)
                if (isError) errors++ else if (isWarn) warnings++

                for (match in IPV4.findAll(line)) {
                    ips[match.value] = (ips[match.value] ?: 0) + 1
                }

                if (isError || isWarn) {
                    val template = NOISE.replace(line.trim(), " ").take(90)
                    templates[template] = (templates[template] ?: 0) + 1
                    if (samples.size < 12) samples += line.trim().take(180)
                }
            }
        }

        val findings = mutableListOf<Finding>()
        findings += Finding("Lines scanned", "$total" + if (truncated) " (capped)" else "")
        findings += Finding(
            "Errors / critical",
            errors.toString(),
            when {
                errors == 0 -> Severity.OK
                errors < 10 -> Severity.WARN
                else -> Severity.CRITICAL
            },
        )
        findings += Finding("Warnings", warnings.toString(), if (warnings > 0) Severity.WARN else Severity.OK)
        findings += Finding("Distinct IPv4 addresses", ips.size.toString(), Severity.INFO)
        if (firstStamp != null || lastStamp != null) {
            findings += Finding("Time window", "${firstStamp ?: "?"} → ${lastStamp ?: "?"}", Severity.INFO)
        }

        val notes = mutableListOf<String>()
        val hottest = templates.entries.sortedByDescending { it.value }.take(5)
        if (hottest.isNotEmpty()) {
            notes += "Top recurring messages:"
            hottest.forEach { (template, count) -> notes += "  ×$count  $template" }
        }
        val noisiestHosts = ips.entries.sortedByDescending { it.value }.take(5)
        if (noisiestHosts.isNotEmpty()) {
            notes += "Most mentioned hosts: " + noisiestHosts.joinToString(", ") { "${it.key} (${it.value})" }
        }
        if (samples.isNotEmpty()) {
            notes += "Representative lines:"
            notes += samples
        }
        if (truncated) notes += "Only the first $maxLines lines were analysed."

        return AnalysisResult("Log triage · ${file.name}", findings, notes)
    }
}
