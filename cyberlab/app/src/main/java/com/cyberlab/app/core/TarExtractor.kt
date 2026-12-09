package com.cyberlab.app.core

import android.system.Os
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

/**
 * Minimal, dependency-free tar reader (ustar + GNU long names + pax extended
 * headers) used to unpack the Debian rootfs inside the app data directory.
 *
 * Android has no guaranteed `tar` binary on older releases and `Runtime.exec` on
 * a downloaded file is not allowed anyway, so extraction happens in-process.
 */
object TarExtractor {

    private const val BLOCK = 512

    fun extract(archive: File, dest: File, onBytes: (Long) -> Unit = {}) {
        val name = archive.name.lowercase()
        val raw: InputStream = java.io.BufferedInputStream(FileInputStream(archive), 64 * 1024)
        val stream: InputStream = when {
            name.endsWith(".xz") -> org.tukaani.xz.XZInputStream(raw)
            name.endsWith(".gz") || name.endsWith(".tgz") -> GZIPInputStream(raw, 64 * 1024)
            else -> raw
        }
        stream.use { input -> extractStream(input, dest, onBytes) }
    }

    fun extractStream(input: InputStream, dest: File, onBytes: (Long) -> Unit = {}) {
        dest.mkdirs()
        var written = 0L

        run {
            val header = ByteArray(BLOCK)
            var nextName: String? = null
            var nextLink: String? = null

            while (true) {
                if (!readBlock(input, header)) break
                if (header.all { it == 0.toByte() }) break

                val size = parseOctal(header, 124, 12)
                val mode = parseOctal(header, 100, 8)
                val type = header[156].toInt().toChar()
                val rawName = readString(header, 0, 100)
                val prefix = readString(header, 345, 155)
                val rawLink = readString(header, 157, 100)

                if (type == 'x' || type == 'X') {
                    val data = readData(input, size)
                    nextName = paxValue(data, "path") ?: nextName
                    nextLink = paxValue(data, "linkpath") ?: nextLink
                    continue
                }
                if (type == 'g') {
                    readData(input, size)
                    continue
                }
                if (type == 'L') {
                    nextName = readData(input, size).toString(Charsets.UTF_8).trim('\u0000', '\n')
                    continue
                }
                if (type == 'K') {
                    nextLink = readData(input, size).toString(Charsets.UTF_8).trim('\u0000', '\n')
                    continue
                }

                val name = (nextName ?: if (prefix.isNotEmpty()) "$prefix/$rawName" else rawName)
                val link = nextLink ?: rawLink
                nextName = null
                nextLink = null

                val target = resolve(dest, name)
                if (target == null) {
                    skipData(input, size)
                    continue
                }

                when (type) {
                    '0', '\u0000', '7' -> {
                        target.parentFile?.mkdirs()
                        if (target.exists() && target.isDirectory) target.deleteRecursively()
                        FileOutputStream(target).use { out ->
                            copyExact(input, out, size)
                        }
                        if (mode and 0b001001001L != 0L) target.setExecutable(true, false)
                        written += size
                        onBytes(written)
                    }
                    '5' -> {
                        target.delete()
                        target.mkdirs()
                        skipData(input, size)
                    }
                    '2' -> {
                        skipData(input, size)
                        target.parentFile?.mkdirs()
                        runCatching {
                            target.delete()
                            Os.symlink(link, target.absolutePath)
                        }
                    }
                    '1' -> {
                        skipData(input, size)
                        target.parentFile?.mkdirs()
                        val source = resolve(dest, link)
                        runCatching {
                            if (source != null && source.isFile) {
                                source.copyTo(target, overwrite = true)
                                target.setExecutable(source.canExecute(), false)
                            }
                        }
                    }
                    else -> skipData(input, size)
                }
            }
        }
    }

    /** Blocks path traversal: nothing may escape [root]. */
    private fun resolve(root: File, name: String): File? {
        val cleaned = name.replace('\\', '/').trimStart('/')
        if (cleaned.isEmpty()) return null
        if (cleaned.split('/').any { it == ".." }) return null
        val file = File(root, cleaned)
        val rootPath = root.absolutePath.trimEnd('/') + "/"
        val filePath = file.absolutePath
        if (!filePath.startsWith(rootPath)) return null
        return file
    }

    private fun readBlock(input: InputStream, buffer: ByteArray): Boolean {
        var read = 0
        while (read < BLOCK) {
            val n = input.read(buffer, read, BLOCK - read)
            if (n < 0) return false
            read += n
        }
        return true
    }

    private fun readString(header: ByteArray, offset: Int, length: Int): String {
        var end = offset
        val limit = minOf(offset + length, header.size)
        while (end < limit && header[end] != 0.toByte()) end++
        return String(header, offset, end - offset, Charsets.UTF_8).trim()
    }

    private fun parseOctal(header: ByteArray, offset: Int, length: Int): Long {
        var value = 0L
        var seen = false
        for (i in offset until offset + length) {
            val c = header[i].toInt() and 0xFF
            if (c == 0 || c == ' '.code) {
                if (seen) break else continue
            }
            val digit = Character.digit(c.toChar(), 8)
            if (digit < 0) break
            seen = true
            value = value * 8 + digit
        }
        return value
    }

    private fun readData(input: InputStream, size: Long): ByteArray {
        if (size <= 0L || size > 8L * 1024 * 1024) {
            skipData(input, size)
            return ByteArray(0)
        }
        val buffer = ByteArray(size.toInt())
        var read = 0
        while (read < buffer.size) {
            val n = input.read(buffer, read, buffer.size - read)
            if (n < 0) break
            read += n
        }
        skipPadding(input, size)
        return buffer
    }

    private fun copyExact(input: InputStream, out: FileOutputStream, size: Long) {
        val buffer = ByteArray(64 * 1024)
        var remaining = size
        while (remaining > 0) {
            val want = minOf(remaining, buffer.size.toLong()).toInt()
            val n = input.read(buffer, 0, want)
            if (n < 0) break
            out.write(buffer, 0, n)
            remaining -= n
        }
        skipPadding(input, size)
    }

    private fun skipData(input: InputStream, size: Long) {
        var remaining = size
        val buffer = ByteArray(8 * 1024)
        while (remaining > 0) {
            val want = minOf(remaining, buffer.size.toLong()).toInt()
            val n = input.read(buffer, 0, want)
            if (n < 0) break
            remaining -= n
        }
        skipPadding(input, size)
    }

    private fun skipPadding(input: InputStream, size: Long) {
        val padding = ((BLOCK - (size % BLOCK)) % BLOCK).toInt()
        var skip = padding.toLong()
        while (skip > 0) {
            val n = input.skip(skip)
            if (n <= 0) break
            skip -= n
        }
    }

    private fun paxValue(data: ByteArray, key: String): String? {
        if (data.isEmpty()) return null
        var index = 0
        while (index < data.size) {
            var space = index
            while (space < data.size && data[space] != ' '.code.toByte()) space++
            if (space >= data.size) break
            val length = String(data, index, space - index, Charsets.UTF_8).trim().toIntOrNull() ?: break
            if (length <= 0 || index + length > data.size) break
            val record = String(data, space + 1, index + length - space - 2, Charsets.UTF_8)
            val eq = record.indexOf('=')
            if (eq > 0 && record.substring(0, eq) == key) {
                return record.substring(eq + 1).trimEnd('\u0000', '\n')
            }
            index += length
        }
        return null
    }
}
