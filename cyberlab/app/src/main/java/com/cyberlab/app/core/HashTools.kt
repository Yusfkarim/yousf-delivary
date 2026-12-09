package com.cyberlab.app.core

/**
 * Offline hash identification. Pure heuristics — no lookup service, no network,
 * nothing about the user's data leaves the device.
 */
object HashTools {

    private val HEX = Regex("^[0-9a-fA-F]+$")

    fun identify(raw: String): AnalysisResult {
        val hash = raw.trim()
        if (hash.isEmpty()) {
            return AnalysisResult("Hash identify", listOf(Finding("Input", "empty", Severity.WARN)))
        }

        val findings = mutableListOf<Finding>()
        val notes = mutableListOf<String>()

        findings += Finding("Length", "${hash.length} chars")
        findings += Finding("Charset", if (HEX.matches(hash)) "hexadecimal" else "prefixed / base64-ish")

        when {
            hash.startsWith("\$2a\$") || hash.startsWith("\$2b\$") || hash.startsWith("\$2y\$") -> {
                val cost = hash.split('$').getOrNull(2)?.toIntOrNull()
                findings += Finding("Algorithm", "bcrypt (Blowfish-crypt)", Severity.OK)
                findings += Finding("Cost", cost?.toString() ?: "unknown", if ((cost ?: 10) < 10) Severity.WARN else Severity.OK)
                notes += "bcrypt is intentionally slow; a cost of 10–12 is the current norm."
            }
            hash.startsWith("\$argon2id\$") || hash.startsWith("\$argon2i\$") || hash.startsWith("\$argon2d\$") -> {
                findings += Finding("Algorithm", "Argon2", Severity.OK)
                notes += "Argon2id with strong parameters is the modern recommendation (OWASP)."
            }
            hash.startsWith("\$scrypt\$") -> findings += Finding("Algorithm", "scrypt", Severity.OK)
            hash.startsWith("\$pbkdf2") -> findings += Finding("Algorithm", "PBKDF2", Severity.OK)
            hash.startsWith("\$1\$") -> findings += Finding("Algorithm", "MD5-crypt (Unix)", Severity.CRITICAL)
            hash.startsWith("\$5\$") -> findings += Finding("Algorithm", "SHA-256-crypt (Unix)", Severity.WARN)
            hash.startsWith("\$6\$") -> findings += Finding("Algorithm", "SHA-512-crypt (Unix)", Severity.OK)
            hash.startsWith("\$apr1\$") -> findings += Finding("Algorithm", "Apache apr1 (MD5)", Severity.CRITICAL)
            hash.startsWith("{SSHA}") || hash.startsWith("{SHA}") || hash.startsWith("{MD5}") -> {
                findings += Finding("Algorithm", "LDAP/LDIF scheme", Severity.WARN)
            }
            HEX.matches(hash) -> identifyHex(hash, findings, notes)
            else -> {
                findings += Finding("Algorithm", "unknown", Severity.WARN)
                notes += "Not a recognised hex or modular-crypt format. Copy the exact string, including any \$ prefixes."
            }
        }

        val weak = findings.any { it.severity == Severity.CRITICAL }
        findings += Finding(
            "Verdict",
            if (weak) "weak / legacy — rehash with Argon2id or bcrypt" else "plausible modern format",
            if (weak) Severity.CRITICAL else Severity.OK,
        )
        return AnalysisResult("Hash identify", findings, notes)
    }

    private fun identifyHex(hash: String, findings: MutableList<Finding>, notes: MutableList<String>) {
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
            findings += Finding("Algorithm", "unrecognised hex length ($length)", Severity.WARN)
            return
        }
        findings += Finding("Likely", candidates.joinToString(" / "), Severity.INFO)
        if (length == 32 || length == 40) {
            findings += Finding("Confidence", "high on format, ambiguous on algorithm", Severity.WARN)
            notes += "A bare MD5/SHA-1 digest is unsalted and fast to attack — treat it as compromised if it comes from a real credential store."
        } else if (length == 64 || length == 128) {
            notes += "Unsalted SHA-2 digests are fast to brute-force; they are fine for file checksums, not for passwords."
        }
    }
}
