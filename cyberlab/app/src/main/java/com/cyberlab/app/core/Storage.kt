package com.cyberlab.app.core

import android.content.Context
import java.io.File

/**
 * Every path the app owns lives under filesDir/cyberlab so it survives restarts,
 * app updates and re-installs with "keep data".
 *
 *  cyberlab/
 *    linux/
 *      debian/          <- proot Debian rootfs (HOME = /root inside it)
 *      exchange/        <- files the user picks, bound to /exchange inside proot
 *      downloads/       <- rootfs tarballs / caches
 *    reports/           <- exported JSON / MD / TXT / HTML
 *    sessions.json      <- session history (no secrets, no payloads)
 */
class Storage(context: Context) {

    val root: File = File(context.filesDir, "cyberlab").apply { mkdirs() }
    val linux: File = File(root, "linux").apply { mkdirs() }
    val rootfs: File = File(linux, "debian")
    val exchange: File = File(linux, "exchange").apply { mkdirs() }
    val downloads: File = File(linux, "downloads").apply { mkdirs() }
    val reports: File = File(root, "reports").apply { mkdirs() }
    val history: File = File(root, "sessions.json")

    /** The rootfs is considered installed when its shell exists. */
    fun rootfsInstalled(): Boolean = File(rootfs, "bin/sh").exists()

    fun newReportFile(extension: String, baseName: String): File {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(java.util.Date())
        val safe = baseName.replace(Regex("[^A-Za-z0-9._-]"), "-").take(48).ifBlank { "report" }
        return File(reports, "$safe-$stamp.$extension")
    }
}
