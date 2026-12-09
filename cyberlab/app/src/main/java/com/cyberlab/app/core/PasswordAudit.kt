package com.cyberlab.app.core

import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.Strings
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

    fun audit(password: String, s: Strings): AnalysisResult {
        if (password.isEmpty()) {
            return AnalysisResult(s[K.aPwT], listOf(Finding(s[K.anInput], s[K.anEmpty], Severity.WARN)))
        }

        val findings = mutableListOf<Finding>()
        val notes = mutableListOf<String>()

        val length = password.length
        val classes = classify(password)
        val entropy = entropyBits(password)

        findings += Finding(
            s[K.anLength],
            "$length",
            if (length < 12) Severity.WARN else Severity.OK,
        )
        findings += Finding(
            s[K.anClasses],
            describe(classes, s),
            if (classes.count < 3) Severity.WARN else Severity.OK,
        )
        findings += Finding(
            s[K.anEntropy],
            "${entropy.toInt()} bit",
            when {
                entropy < 40.0 -> Severity.CRITICAL
                entropy < 60.0 -> Severity.WARN
                else -> Severity.OK
            },
        )

        val lower = password.lowercase()
        val hits = mutableListOf<String>()
        if (lower in COMMON) hits += s[K.vCommon]
        if (COMMON.any { it.length >= 5 && lower.contains(it) }) hits += s[K.vKnownWord]
        if (Regex("(.)\\1{2,}").containsMatchIn(password)) hits += s[K.vRepeat]
        if (Regex("(0123|1234|2345|3456|4567|5678|6789|abcd|bcde|cdef|qwer|wert|asdf|sdfg|zxcv)").containsMatchIn(lower)) {
            hits += s[K.vSequence]
        }
        if (Regex("(19|20)\\d{2}").containsMatchIn(password)) hits += s[K.vYear]
        if (lower == lower.reversed() && length > 2) hits += s[K.vPalindrome]

        if (hits.isEmpty()) {
            findings += Finding(s[K.anPatternScan], s[K.vNoPattern], Severity.OK)
        } else {
            hits.forEachIndexed { index, hit -> findings += Finding(s.f(K.vNPattern, index + 1), hit, Severity.WARN) }
        }

        val verdict = when {
            lower in COMMON || entropy < 40.0 -> Severity.CRITICAL to s[K.vReplace]
            entropy < 60.0 || hits.isNotEmpty() -> Severity.WARN to s[K.vImprovable]
            else -> Severity.OK to s[K.vStrong]
        }
        findings += Finding(s[K.anVerdict], verdict.second, verdict.first)

        notes += s[K.nTarget12]
        notes += s[K.nNoReuse]
        notes += s[K.nManager]
        if (classes.count < 3) notes += s[K.nMixClasses]

        return AnalysisResult(s[K.aPwT], findings, notes)
    }

    private data class Classes(
        val lower: Boolean,
        val upper: Boolean,
        val digits: Boolean,
        val symbols: Boolean,
        val spaces: Boolean,
    ) {
        val count: Int get() = listOf(lower, upper, digits, symbols, spaces).count { it }
    }

    private fun describe(classes: Classes, s: Strings): String {
        val parts = mutableListOf<String>()
        if (classes.lower) parts += s[K.csLower]
        if (classes.upper) parts += s[K.csUpper]
        if (classes.digits) parts += s[K.csDigits]
        if (classes.symbols) parts += s[K.csSymbols]
        if (classes.spaces) parts += s[K.csSpaces]
        return if (parts.isEmpty()) s[K.csNone] else parts.joinToString(" · ")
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

    private fun entropyBits(password: String): Double {
        val alphabet = alphabetSize(classify(password)).coerceAtLeast(2)
        return password.length * (ln(alphabet.toDouble()) / ln(2.0))
    }

    /** Utility used by the UI to render a strength meter (0f..1f). */
    fun strength(password: String): Float {
        if (password.isEmpty()) return 0f
        return (entropyBits(password) / 100.0).toFloat().coerceIn(0f, 1f).pow(0.9f)
    }
}
