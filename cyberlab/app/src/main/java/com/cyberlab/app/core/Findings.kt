package com.cyberlab.app.core

/** Severity drives the badge colour in the UI and the report summary. */
enum class Severity { INFO, OK, WARN, CRITICAL }

/** [label] is already localised by the analyzer that produced it. */
data class Finding(
    val label: String,
    val value: String,
    val severity: Severity = Severity.INFO,
    val detail: String = "",
)

data class AnalysisResult(
    val title: String,
    val findings: List<Finding>,
    val notes: List<String> = emptyList(),
)
