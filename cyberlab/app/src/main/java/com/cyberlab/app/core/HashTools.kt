package com.cyberlab.app.core

import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.Strings

/**
 * Offline hash identification. Pure heuristics — no lookup service, no network,
 * nothing about the user's data leaves the device.
 */
object HashTools {

    private val HEX = Regex("^[0-9a-fA-F]+$")

    fun identify(raw: String, s: Strings): AnalysisResult {
        val hash = raw.trim()
        if (hash.isEmpty()) {
            return AnalysisResult(s[K.aHashT], listOf(Finding(s[K.anInput], s[K.anEmpty], Severity.WARN)))
        }

        val findings = mutableListOf<Finding>()
        val notes = mutableListOf<String>()

        findings += Finding(s[K.anLength], "${hash.length}")
        findings += Finding(s[K.anCharset], if (HEX.matches(hash)) s[K.csHex] else s[K.csPrefixed])

        when {
            hash.startsWith("\$2a\$") || hash.startsWith("\$2b\$") || hash.startsWith("\$2y\$") -> {
                val cost = hash.split('$').getOrNull(2)?.toIntOrNull()
                findings += Finding(s[K.anAlgorithm], "bcrypt (Blowfish-crypt)", Severity.OK)
                findings += Finding(
                    s[K.anCost],
                    cost?.toString() ?: s[K.vUnknown],
                    if ((cost ?: 10) < 10) Severity.WARN else Severity.OK,
                )
                notes += s[K.nBcrypt]
            }
            hash.startsWith("\$argon2id\$") || hash.startsWith("\$argon2i\$") || hash.startsWith("\$argon2d\$") -> {
                findings += Finding(s[K.anAlgorithm], "Argon2", Severity.OK)
                notes += s[K.nArgon2]
            }
            hash.startsWith("\$scrypt\$") -> findings += Finding(s[K.anAlgorithm], "scrypt", Severity.OK)
            hash.startsWith("\$pbkdf2") -> findings += Finding(s[K.anAlgorithm], "PBKDF2", Severity.OK)
            hash.startsWith("\$1\$") -> findings += Finding(s[K.anAlgorithm], "MD5-crypt (Unix)", Severity.CRITICAL)
            hash.startsWith("\$5\$") -> findings += Finding(s[K.anAlgorithm], "SHA-256-crypt (Unix)", Severity.WARN)
            hash.startsWith("\$6\$") -> findings += Finding(s[K.anAlgorithm], "SHA-512-crypt (Unix)", Severity.OK)
            hash.startsWith("\$apr1\$") -> findings += Finding(s[K.anAlgorithm], "Apache apr1 (MD5)", Severity.CRITICAL)
            hash.startsWith("{SSHA}") || hash.startsWith("{SHA}") || hash.startsWith("{MD5}") -> {
                findings += Finding(s[K.anAlgorithm], "LDAP/LDIF scheme", Severity.WARN)
            }
            HEX.matches(hash) -> identifyHex(hash, findings, notes, s)
            else -> {
                findings += Finding(s[K.anAlgorithm], s[K.vUnknown], Severity.WARN)
                notes += s[K.nUnknownFormat]
            }
        }

        val weak = findings.any { it.severity == Severity.CRITICAL }
        findings += Finding(
            s[K.anVerdict],
            if (weak) s[K.vWeak] else s[K.vPlausible],
            if (weak) Severity.CRITICAL else Severity.OK,
        )
        return AnalysisResult(s[K.aHashT], findings, notes)
    }

    private fun identifyHex(
        hash: String,
        findings: MutableList<Finding>,
        notes: MutableList<String>,
        s: Strings,
    ) {
        val length = hash.length
        val candidates = when (length) {
            16 -> listOf("MySQL323 / DES crypt half", "truncated digest")
            32 -> listOf("MD5", "NTLM (same length as MD5)")
            40 -> listOf("SHA-1", "MySQL 4.1+ old password", "RIPEMD-160")
            56 -> listOf("SHA-224")
            64 -> listOf("SHA-256", "SHA3-256 / Keccak-256", "BLAKE2s-256")
            96 -> listOf("SHA-384", "SHA3-384")
            128 -> listOf("SHA-512", "SHA3-512", "Whirlpool")
            else -> emptyList()
        }
        if (candidates.isEmpty()) {
            findings += Finding(s[K.anAlgorithm], s.f(K.vUnrecognised, length), Severity.WARN)
            return
        }
        findings += Finding(s[K.anLikely], candidates.joinToString(" / "), Severity.INFO)
        if (length == 32 || length == 40) {
            findings += Finding(s[K.anConfidence], s[K.vHighFormat], Severity.WARN)
            notes += s[K.nUnsalted]
        } else if (length == 64 || length == 128) {
            notes += s[K.nSha2]
        }
    }
}
