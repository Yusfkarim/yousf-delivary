package com.cyberlab.app.core

import kotlin.math.ln
import kotlin.math.pow

/**
 * Local password/policy audit. Runs on the device, keeps nothing, prints nothing:
 * the plaintext is never echoed into findings, logs or reports.
 */
object PasswordAudit {

    private val COMMON = setOf(
        "password", "passw0rd", "123456", "12345678", "123456789", "qwerty", "qwerty123",
        "abc123", "letmein", "welcome", "admin", "administrator", "root", "toor", "iloveyou",
        "monkey", "dragon", "sunshine", "football", "princess", "master", "shadow", "superman",
        "trustno1", "changeme", "default", "test123", "temp123", "p@ssw0rd", "111111", "000000",
    )

    fun audit(password: String): AnalysisResult {
        if (password.isEmpty()) {
            return AnalysisResult("Password audit", listOf(Finding("Input", "empty", Severity.WARN)))
        }

        val findings = mutableListOf<Finding>()
        val notes = mutableListOf<String>()

        val length = password.length
        val classes = classify(password)
        val alphabet = alphabetSize(classes)
        val entropy = if (alphabet > 0) length * (ln(alphabet.toDouble()) / ln(2.0)) else 0.0

        findings += Finding("Length", "$length characters", if (length < 12) Severity.WARN else Severity.OK)
        findings += Finding("Character classes", classes.describe(), if (classes.count < 3) Severity.WARN else Severity.OK)
        findings += Finding(
            "Estimated entropy",
            "${entropy.toInt()} bits",
            when {
                entropy < 40 -> Severity.CRITICAL
                entropy < 60 -> Severity.WARN
                entropy < 80 -> Severity.OK
                else -> Severity.OK
            },
        )

        val lower = password.lowercase()
        val hits = mutableListOf<String>()
        if (lower in COMMON) hits += "appears in the common-password list"
        if (COMMON.any { it.length >= 5 && lower.contains(it) }) hits += "contains a well-known word"
        if (Regex("(.)\\1{2,}").containsMatchIn(password)) hits += "has a character repeated 3+ times"
        if (Regex("(0123|1234|2345|3456|4567|5678|6789|abcd|bcde|cdef|qwer|wert|asdf|sdfg|zxcv)").containsMatchIn(lower)) {
            hits += "contains a keyboard/alphabet sequence"
        }
        if (Regex("(19|20)\\d{2}").containsMatchIn(password)) hits += "contains a year"
        if (lower == lower.reversed() && length > 2) hits += "is a palindrome"

        if (hits.isEmpty()) {
            findings += Finding("Pattern scan", "no obvious pattern found", Severity.OK)
        } else {
            hits.forEachIndexed { index, hit -> findings += Finding("Pattern ${index + 1}", hit, Severity.WARN) }
        }

        val verdict = when {
            lower in COMMON || entropy < 40 -> Severity.CRITICAL to "weak — replace it"
            entropy < 60 || hits.isNotEmpty() -> Severity.WARN to "usable but improvable"
            else -> Severity.OK to "strong for a human-chosen secret"
        }
        findings += Finding("Verdict", verdict.second, verdict.first)

        notes += "Target ≥ 12 characters or a 4-word passphrase (≈ 80 bits)."
        notes += "Never reuse it: one breach should never open a second account."
        notes += "A password manager beats memorising; store the master phrase offline."
        if (classes.count < 3) notes += "Mix cases, digits and symbols, or simply make it longer."

        return AnalysisResult("Password audit", findings, notes)
    }

    private data class Classes(
        val lower: Boolean,
        val upper: Boolean,
        val digits: Boolean,
        val symbols: Boolean,
        val spaces: Boolean,
    ) {
        val count: Int get() = listOf(lower, upper, digits, symbols, spaces).count { it }
        fun describe(): String {
            val parts = mutableListOf<String>()
            if (lower) parts += "lower"
            if (upper) parts += "UPPER"
            if (digits) parts += "digits"
            if (symbols) parts += "symbols"
            if (spaces) parts += "spaces"
            return if (parts.isEmpty()) "none" else parts.joinToString(" · ")
        }
    }

    private fun classify(password: String): Classes = Classes(
        lower = password.any { it.isLowerCase() },
        upper = password.any { it.isUpperCase() },
        digits = password.any { it.isDigit() },
        symbols = password.any { !it.isLetterOrDigit() && !it.isWhitespace() },
        spaces = password.any { it.isWhitespace() },
    )

    /** Rough alphabet size, the classic NIST-style estimate. */
    private fun alphabetSize(classes: Classes): Int {
        var size = 0
        if (classes.lower) size += 26
        if (classes.upper) size += 26
        if (classes.digits) size += 10
        if (classes.symbols) size += 33
        if (classes.spaces) size += 1
        return size
    }

    /** Utility used by the UI to render a strength meter (0f..1f). */
    fun strength(password: String): Float {
        if (password.isEmpty()) return 0f
        val classes = classify(password)
        val bits = password.length * (ln(alphabetSize(classes).coerceAtLeast(2).toDouble()) / ln(2.0))
        return (bits / 100.0).toFloat().coerceIn(0f, 1f).let { it.pow(0.9f) }
    }
}
