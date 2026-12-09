package com.cyberlab.app.core

import java.net.Inet4Address
import java.net.NetworkInterface

/** The device's own IPv4 network, e.g. 192.168.1.24/24. */
data class LocalNetwork(val address: String, val prefix: Int) {
    val cidr: String get() = "$address/$prefix"
}

/**
 * Input validation for everything that ends up in a Linux command line.
 *
 * Rules, in order of importance:
 *  1. nothing containing shell metacharacters is ever accepted;
 *  2. network targets must be private RFC1918 space *and* inside the device's
 *     own subnet — CyberLab never scans a network the phone is not attached to;
 *  3. commands run through the custom runner must use an allow-listed binary.
 */
object Validate {

    private val SAFE_PATTERN = Regex("^[A-Za-z0-9 ._@:/-]{1,80}$")
    private val SAFE_TOKEN = Regex("^[A-Za-z0-9._:/@%+=,-]{1,140}$")
    private val PORTS = Regex("^\\d{1,5}(-\\d{1,5})?(,\\d{1,5}(-\\d{1,5})?){0,31}$")

    val ALLOWED_BINARIES = setOf(
        "nmap", "ip", "ss", "ping", "dig", "host", "getent",
        "grep", "egrep", "head", "tail", "wc", "sort", "uniq", "cut",
        "cat", "ls", "stat", "file", "df", "du", "free", "uname", "uptime",
        "id", "whoami", "ps", "env", "date", "ip", "arp", "netstat",
        "journalctl", "systemctl",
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

    /** True when [inner] sits completely inside [outer]. */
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

    /** Turns 192.168.1.24/24 into 192.168.1.0/24 for the subnet field. */
    fun networkCidr(net: LocalNetwork): String {
        val ip = parseIpv4(net.address) ?: return net.cidr
        val mask = (0xFFFFFFFFL shl (32 - net.prefix)) and 0xFFFFFFFFL
        val network = ip and mask
        val text = listOf(24, 16, 8, 0).joinToString(".") { shift -> ((network shr shift) and 0xFF).toString() }
        return "$text/${net.prefix}"
    }

    // -------------------------------------------------------------- validators

    /** Returns null when valid, otherwise a human readable reason. */
    fun subnetTarget(input: String, device: LocalNetwork?): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return "Subnet is required"
        if (!SAFE_TOKEN.matches(trimmed)) return "Only digits, dots, slashes and commas are allowed"
        val cidr = parseCidr(trimmed) ?: return "Not a valid IPv4 CIDR (e.g. 192.168.1.0/24)"
        if (!isPrivateIpv4(cidr.first)) return "Only private LAN ranges are allowed (10/8, 172.16/12, 192.168/16)"
        if (cidr.second < 22) return "Refusing /${cidr.second}: keep the sweep to a single /22 or smaller"
        if (device == null) return "No Wi-Fi/Ethernet network detected on this device"
        val own = parseCidr(device.cidr) ?: return "Cannot read the device subnet"
        if (!cidrInside(cidr, own)) {
            return "Target must be inside your own network (${device.cidr})"
        }
        return null
    }

    fun ports(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return "Ports are required (e.g. 22,80,443 or 1-1024)"
        if (!PORTS.matches(trimmed)) return "Use digits, dashes and commas only"
        for (chunk in trimmed.split(',')) {
            val bounds = chunk.split('-')
            for (bound in bounds) {
                val port = bound.toIntOrNull() ?: return "Invalid port: $bound"
                if (port !in 1..65535) return "Port out of range: $bound"
            }
        }
        return null
    }

    fun pattern(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return "A search pattern is required"
        if (!SAFE_PATTERN.matches(trimmed)) return "Letters, digits and . _ @ : / - only (no quotes or shell symbols)"
        return null
    }

    fun fileName(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return "Choose a file first"
        if (!Regex("^[A-Za-z0-9._-]{1,120}$").matches(trimmed)) return "Unsupported file name"
        return null
    }

    /** Allow-list check for the custom command runner. */
    fun command(argv: List<String>): String? {
        if (argv.isEmpty()) return "Command is empty"
        val binary = argv.first().substringAfterLast('/')
        if (binary !in ALLOWED_BINARIES) {
            return "\"$binary\" is not in the allow-list. Allowed: ${ALLOWED_BINARIES.sorted().joinToString(", ")}"
        }
        for (arg in argv.drop(1)) {
            if (!SAFE_TOKEN.matches(arg)) return "Unsafe argument rejected: $arg"
        }
        return null
    }

    fun splitCommand(line: String): List<String> =
        line.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
}
