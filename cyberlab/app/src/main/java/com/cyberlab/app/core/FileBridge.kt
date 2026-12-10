package com.cyberlab.app.core

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

/**
 * Copies a user-picked document into `exchange/`, which is bind-mounted at
 * /exchange inside proot. We copy instead of passing the SAF uri around because
 * the container cannot see Android's content provider namespace.
 */
object FileBridge {

    private val ALLOWED = Regex("[^A-Za-z0-9._-]")

    fun copyToExchange(context: Context, uri: Uri, storage: Storage): File? {
        val display = displayName(context, uri) ?: "picked.txt"
        val cleaned = ALLOWED.replace(display, "-").takeLast(90).ifBlank { "picked.txt" }
        val stamp = System.currentTimeMillis()
        val target = File(storage.exchange, "$stamp-$cleaned")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { out -> input.copyTo(out) }
            } ?: return null
            target.setReadable(true, false)
            target
        }.getOrNull()
    }

    private fun displayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }
}
