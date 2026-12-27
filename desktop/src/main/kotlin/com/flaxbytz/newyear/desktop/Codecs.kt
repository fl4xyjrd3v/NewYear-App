package com.flaxbytz.newyear.desktop

import java.io.File

/** Fedora tidak menyertakan dekoder H.264; video baru bisa diputar setelah codec RPM Fusion terpasang. */
internal object Codecs {

    private val basePackages = listOf(
        "gstreamer1-plugins-base",
        "gstreamer1-plugins-good",
        "gstreamer1-plugin-libav",
    )

    val installSummary = "repo RPM Fusion Free, lalu libavcodec-freeworld, gstreamer1-plugin-libav, " +
        "gstreamer1-plugins-base, -good, -bad-free, dan -bad-freeworld"

    // rpm-ostree (Silverblue dan turunannya) punya cara pasang lain, jadi tidak ditangani di sini.
    private val installScript = """
        set -e
        rpm -q rpmfusion-free-release || dnf install -y "https://mirrors.rpmfusion.org/free/fedora/rpmfusion-free-release-${'$'}(rpm -E %fedora).noarch.rpm"
        dnf install -y gstreamer1-plugins-base gstreamer1-plugins-good gstreamer1-plugins-bad-free gstreamer1-plugins-bad-freeworld gstreamer1-plugin-libav
        rpm -q ffmpeg-libs || dnf install -y libavcodec-freeworld
    """.trimIndent()

    fun isFedora(osRelease: String): Boolean =
        osRelease.lineSequence().any { it.trim().replace("\"", "") == "ID=fedora" }

    /** ffmpeg-libs (ffmpeg penuh dari RPM Fusion) setara dengan libavcodec-freeworld. */
    fun isMissing(installed: (String) -> Boolean): Boolean =
        basePackages.any { !installed(it) } || (!installed("libavcodec-freeworld") && !installed("ffmpeg-libs"))

    fun needsInstall(): Boolean {
        if (!isLinux) return false
        val release = runCatching { File("/etc/os-release").readText() }.getOrDefault("")
        if (!isFedora(release) || File("/run/ostree-booted").exists()) return false
        return isMissing { runCommand("rpm", "-q", it).ok }
    }

    /** pkexec menampilkan dialog kata sandi milik sistem; aplikasi tidak pernah melihat kata sandinya. */
    fun install(): CommandResult = runCommand("pkexec", "sh", "-c", installScript, timeoutSeconds = 1_800)
}
