package com.cyberlab.app.core

/**
 * Where the Debian rootfs comes from.
 *
 * The APK ships no 40 MB image, and the user must never have to hunt for a
 * tarball URL: these are `termux/proot-distro` release assets — arm64 rootfs
 * tarballs built for exactly this purpose (proot-friendly, `/bin/sh`, apt,
 * merged-usr). They are tried in order, so one dead mirror is not fatal.
 *
 * A URL the user types by hand still wins over all of them.
 */
object RootfsSource {

    data class Source(val label: String, val url: String, val megabytes: Int)

    val SOURCES: List<Source> = listOf(
        Source(
            label = "Debian 12 (bookworm)",
            url = "https://github.com/termux/proot-distro/releases/download/" +
                "v4.17.3/debian-bookworm-aarch64-pd-v4.17.3.tar.xz",
            megabytes = 41,
        ),
        Source(
            label = "Debian 13 (trixie)",
            url = "https://github.com/termux/proot-distro/releases/download/" +
                "v4.26.0/debian-trixie-aarch64-pd-v4.26.0.tar.xz",
            megabytes = 34,
        ),
    )

    val primary: Source get() = SOURCES.first()

    fun urls(): List<String> = SOURCES.map { it.url }

    /**
     * An empty field, or the pre-filled default, means "use the built-in
     * sources and fall back automatically". Anything else is used verbatim.
     */
    fun resolve(typed: String): List<String> {
        val value = typed.trim()
        return when {
            value.isEmpty() -> urls()
            value == primary.url -> urls()
            else -> listOf(value)
        }
    }
}
