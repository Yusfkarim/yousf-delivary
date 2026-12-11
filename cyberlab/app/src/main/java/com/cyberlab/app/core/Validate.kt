package com.cyberlab.app.core

import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.Strings
import java.net.Inet4Address
import java.net.NetworkInterface

/** The device's own IPv4 network, e.g. 192.168.1.24/24. */
data class LocalNetwork(val address: String, val prefix: Int) {
    val cidr: String get() = "$address/$prefix"
}

/**
 * A validation failure as *data*, so the same rule can be shown in English,
 * Kurdish or Arabic without duplicating logic.
 */
data class VErr(val key: K, val arg: Any? = null) {
    fun msg(s: Strings): String = if (arg == null) s[key] else s.f(key, arg)
}

/**
 * Input validation for everything that ends up in a Linux command line.
 *
 *  1. nothing containing shell metacharacters is ever accepted;
 *  2. network targets must be private RFC1918 space *and* inside the device's
 *     own subnet — Yousf Cyber never touches a network the phone is not on;
 *  3. the custom runner only accepts allow-listed binaries.
 */
object Validate {

    private val SAFE_PATTERN = Regex("^[A-Za-z0-9 ._@:/|,-]{1,80}$")
    private val SAFE_TOKEN = Regex("^[A-Za-z0-9._:/@%+=,-]{1,140}$")
    private val PORTS = Regex("^\\d{1,5}(-\\d{1,5})?(,\\d{1,5}(-\\d{1,5})?){0,31}$")
    private val FILE_NAME = Regex("^[A-Za-z0-9._-]{1,120}$")

    val ALLOWED_BINARIES = setOf(
        // diagnostics
        "nmap", "ip", "ss", "ping", "dig", "host", "getent",
        "arp", "netstat", "uptime", "free", "df", "du", "uname", "ps", "id", "whoami",
        // text and file reading
        "grep", "egrep", "head", "tail", "wc", "sort", "uniq", "cut", "tr", "sed", "awk",
        "cat", "ls", "stat", "file", "env", "date",
        // services inside the container only
        "journalctl", "systemctl",
        // package management inside the container (apt update / apt install …)
        "apt", "apt-get", "apt-cache", "dpkg", "dpkg-query", "lsb_release",
        // shell basics people expect in a terminal
        "echo", "printf", "pwd", "which", "type", "clear",
        "mkdir", "touch", "ln", "cp", "mv", "rm", "chmod", "tee",
    )

    // ---------------------------------------------------------------- networks

    fun parseIpv4(text: String): Long? {
        val parts = text.trim().split('.')
        if (parts.size != 4) return null
        var value = 0L
        for (part in parts) {
            val octet = part.toIntOrNull() ?: return null
            if (octet !in 0..255) return null
            value = (value shl 8) or octet.toLong()
        }
        return value
    }

    fun isPrivateIpv4(value: Long): Boolean {
        val a = (value shr 24) and 0xFF
        val b = (value shr 16) and 0xFF
        return when {
            a == 10L -> true
            a == 172L && b in 16L..31L -> true
            a == 192L && b == 168L -> true
            a == 169L && b == 254L -> true // link-local
            a == 100L && b in 64L..127L -> true // carrier-grade NAT
            else -> false
        }
    }

    fun parseCidr(text: String): Pair<Long, Int>? {
        val raw = text.trim()
        val slash = raw.indexOf('/')
        val ipPart = if (slash >= 0) raw.substring(0, slash) else raw
        val prefix = if (slash >= 0) raw.substring(slash + 1).toIntOrNull() ?: return null else 32
        if (prefix !in 8..32) return null
        val ip = parseIpv4(ipPart) ?: return null
        val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        return (ip and mask) to prefix
    }

    fun cidrInside(inner: Pair<Long, Int>, outer: Pair<Long, Int>): Boolean {
        if (inner.second < outer.second) return false
        val outerMask = if (outer.second == 0) 0L else (0xFFFFFFFFL shl (32 - outer.second)) and 0xFFFFFFFFL
        return (inner.first and outerMask) == (outer.first and outerMask)
    }

    /** Detects the phone's own IPv4 LAN without any permission. */
    fun localNetworks(): List<LocalNetwork> {
        val found = mutableListOf<LocalNetwork>()
        runCatching {
            for (nic in NetworkInterface.getNetworkInterfaces()) {
                if (!nic.isUp || nic.isLoopback) continue
                for (address in nic.interfaceAddresses) {
                    val ip = address.address
                    if (ip !is Inet4Address) continue
                    val text = ip.hostAddress ?: continue
                    val value = parseIpv4(text) ?: continue
                    if (!isPrivateIpv4(value)) continue
                    val prefix = address.networkPrefixLength.toInt().let { if (it in 8..32) it else 24 }
                    if (found.none { it.cidr == "$text/$prefix" }) {
                        found += LocalNetwork(text, prefix)
                    }
                }
            }
        }
        return found
    }

    fun primaryNetwork(): LocalNetwork? = localNetworks().firstOrNull()

    /** 192.168.1.24/24 → 192.168.1.0/24, for prefilling the subnet field. */
    fun networkCidr(net: LocalNetwork): String {
        val ip = parseIpv4(net.address) ?: return net.cidr
        val mask = (0xFFFFFFFFL shl (32 - net.prefix)) and 0xFFFFFFFFL
        val network = ip and mask
        val text = listOf(24, 16, 8, 0).joinToString(".") { shift -> ((network shr shift) and 0xFF).toString() }
        return "$text/${net.prefix}"
    }

    // -------------------------------------------------------------- validators

    fun subnetTarget(input: String, device: LocalNetwork?): VErr? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return VErr(K.eTargetRequired)
        if (!SAFE_TOKEN.matches(trimmed)) return VErr(K.eTargetCharset)
        val cidr = parseCidr(trimmed) ?: return VErr(K.eInvalidCidr)
        if (!isPrivateIpv4(cidr.first)) return VErr(K.ePrivateOnly)
        if (cidr.second < 22) return VErr(K.eTooWide, cidr.second)
        if (device == null) return VErr(K.eNoNetwork)
        val own = parseCidr(device.cidr) ?: return VErr(K.eBadSubnet)
        if (!cidrInside(cidr, own)) return VErr(K.eOutsideSubnet, device.cidr)
        return null
    }

    fun ports(input: String): VErr? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return VErr(K.ePortsRequired)
        if (!PORTS.matches(trimmed)) return VErr(K.ePortsFormat)
        for (chunk in trimmed.split(',')) {
            for (bound in chunk.split('-')) {
                val port = bound.toIntOrNull() ?: return VErr(K.ePortRange, bound)
                if (port !in 1..65535) return VErr(K.ePortRange, bound)
            }
        }
        return null
    }

    fun pattern(input: String): VErr? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return VErr(K.ePatternRequired)
        if (!SAFE_PATTERN.matches(trimmed)) return VErr(K.ePatternCharset)
        return null
    }

    fun fileName(input: String): VErr? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return VErr(K.eFileRequired)
        if (!FILE_NAME.matches(trimmed)) return VErr(K.eBadFileName)
        return null
    }

    fun command(argv: List<String>): VErr? {
        if (argv.isEmpty()) return VErr(K.eCmdEmpty)
        val binary = argv.first().substringAfterLast('/')
        if (binary !in ALLOWED_BINARIES) return VErr(K.eBinaryNotAllowed, binary)
        for (arg in argv.drop(1)) {
            if (!SAFE_TOKEN.matches(arg)) return VErr(K.eUnsafeArg, arg)
        }
        return null
    }

    fun splitCommand(line: String): List<String> =
        line.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
}
