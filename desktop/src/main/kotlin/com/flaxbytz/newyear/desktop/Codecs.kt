package com.flaxbytz.newyear.desktop

import java.io.File

/**
 * Distro Linux yang codec-nya bisa dipasang aplikasi. Semua paket ada di repo resmi.
 * libav (ffmpeg) dipakai untuk audio AAC, dav1d untuk video AV1.
 */
internal enum class Distro(
    val codecPackages: List<String>,
    val query: List<String>,
    val add: List<String>,
    val remove: List<String>,
) {
    FEDORA(
        codecPackages = listOf(
            "gstreamer1-plugins-base",
            "gstreamer1-plugins-good",
            "gstreamer1-plugin-dav1d",
            "gstreamer1-plugin-libav",
        ),
        query = listOf("rpm", "-q"),
        add = listOf("dnf", "install", "-y"),
        remove = listOf("dnf", "remove", "-y"),
    ),
    ARCH(
        codecPackages = listOf("gst-plugins-base", "gst-plugins-good", "gst-plugin-dav1d", "gst-libav"),
        query = listOf("pacman", "-Q"),
        add = listOf("pacman", "-S", "--needed", "--noconfirm"),
        remove = listOf("pacman", "-R", "--noconfirm"),
    );

    companion object {
        /** Turunan Arch (Manjaro, EndeavourOS, CachyOS) dikenali dari ID_LIKE. */
        fun detect(osRelease: String): Distro? {
            val fields = osRelease.lineSequence()
                .mapNotNull { line -> line.split('=', limit = 2).takeIf { it.size == 2 } }
                .associate { (key, value) -> key.trim() to value.trim().trim('"', '\'') }
            val like = fields["ID_LIKE"].orEmpty().split(' ')
            return when {
                fields["ID"] == "fedora" -> FEDORA
                fields["ID"] == "arch" || "arch" in like -> ARCH
                else -> null
            }
        }
    }
}

/**
 * Video hitung mundur memakai AV1. Windows butuh AV1 Video Extension dari Microsoft Store;
 * Linux butuh dekoder dav1d untuk GStreamer.
 */
internal object Codecs {

    private const val STORE_URI = "ms-windows-store://pdp/?ProductId=9MVZQVXJBQ9V"
    private const val STORE_WEB = "https://apps.microsoft.com/detail/9mvzqvxjbq9v"

    val distro: Distro? by lazy {
        Distro.detect(runCatching { File("/etc/os-release").readText() }.getOrDefault(""))
    }

    val installSummary: String get() = distro?.codecPackages?.joinToString(", ").orEmpty()

    fun needsInstall(): Boolean = when {
        isWindows -> windowsMissing()
        isLinux -> linuxMissing()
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

    private fun linuxMissing(): Boolean {
        // rpm-ostree (Silverblue dan turunannya) punya cara pasang lain, jadi tidak ditangani di sini.
        val current = distro ?: return false
        if (File("/run/ostree-booted").exists()) return false
        return current.codecPackages.any { !runCommand(*(current.query + it).toTypedArray()).ok }
    }

    /**
     * Windows: buka halaman Store; pengguna menekan "Dapatkan" di sana. Tanpa aplikasi Store, buka halaman webnya.
     * Jangan memakai explorer.exe: tanda "=" di alamat dianggap pemisah argumen sehingga yang terbuka File Explorer.
     */
    fun openStore(): CommandResult = runCommand(
        "powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
        "if (Get-AppxPackage -Name Microsoft.WindowsStore) { Start-Process '$STORE_URI' } " +
            "else { Start-Process '$STORE_WEB' }",
    )

    /** pkexec menampilkan dialog kata sandi milik sistem; aplikasi tidak pernah melihat kata sandinya. */
    fun install(): CommandResult {
        val current = distro ?: return CommandResult(-1, "Distro ini belum didukung.")
        return runCommand(
            "pkexec", *(current.add + current.codecPackages).toTypedArray(),
            timeoutSeconds = 1_800,
        )
    }
}
