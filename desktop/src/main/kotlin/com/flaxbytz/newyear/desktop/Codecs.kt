package com.flaxbytz.newyear.desktop

import java.io.File

/**
 * Video hitung mundur memakai AV1. Windows butuh AV1 Video Extension dari Microsoft Store;
 * Fedora butuh dekoder dav1d untuk GStreamer (ada di repo resmi, tanpa RPM Fusion).
 */
internal object Codecs {

    private const val STORE_URI = "ms-windows-store://pdp/?ProductId=9MVZQVXJBQ9V"

    // libav (ffmpeg-free bawaan Fedora) dipakai untuk audio AAC.
    private val fedoraPackages = listOf(
        "gstreamer1-plugins-base",
        "gstreamer1-plugins-good",
        "gstreamer1-plugin-dav1d",
        "gstreamer1-plugin-libav",
    )

    val installSummary = fedoraPackages.joinToString(", ")

    fun isFedora(osRelease: String): Boolean =
        osRelease.lineSequence().any { it.trim().replace("\"", "") == "ID=fedora" }

    fun isMissing(installed: (String) -> Boolean): Boolean = fedoraPackages.any { !installed(it) }

    fun needsInstall(): Boolean = when {
        isWindows -> windowsMissing()
        isLinux -> fedoraMissing()
        else -> false
    }

    /** Hanya dianggap belum ada bila Windows jelas menjawab NO; pengecekan yang gagal tidak menghalangi aplikasi. */
    private fun windowsMissing(): Boolean {
        val result = runCommand(
            "powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
            "if (Get-AppxPackage -Name Microsoft.AV1VideoExtension) { 'YES' } else { 'NO' }",
        )
        return result.ok && result.output.lineSequence().any { it.trim() == "NO" }
    }

    private fun fedoraMissing(): Boolean {
        // rpm-ostree (Silverblue dan turunannya) punya cara pasang lain, jadi tidak ditangani di sini.
        val release = runCatching { File("/etc/os-release").readText() }.getOrDefault("")
        if (!isFedora(release) || File("/run/ostree-booted").exists()) return false
        return isMissing { runCommand("rpm", "-q", it).ok }
    }

    /** Windows: buka halaman Store; pengguna menekan "Dapatkan" di sana. */
    fun openStore(): CommandResult = runCommand("explorer.exe", STORE_URI)

    /** pkexec menampilkan dialog kata sandi milik sistem; aplikasi tidak pernah melihat kata sandinya. */
    fun install(): CommandResult = runCommand(
        "pkexec", "dnf", "install", "-y", *fedoraPackages.toTypedArray(),
        timeoutSeconds = 1_800,
    )
}
