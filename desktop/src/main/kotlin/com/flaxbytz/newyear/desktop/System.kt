package com.flaxbytz.newyear.desktop

import java.io.File
import java.net.URI
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private val osName = System.getProperty("os.name").orEmpty().lowercase()
internal val isWindows = osName.startsWith("windows")
internal val isLinux = osName.startsWith("linux")

internal data class CommandResult(val code: Int, val output: String) {
    val ok: Boolean get() = code == 0
}

/** Jalankan perintah tanpa shell; kode -1 berarti gagal dijalankan atau melewati batas waktu. */
internal fun runCommand(vararg command: String, timeoutSeconds: Long = 15): CommandResult {
    // Keluaran dialihkan ke berkas supaya proses tidak macet karena pipa penuh.
    val log = File.createTempFile("newyear-cmd", ".log")
    return try {
        val process = ProcessBuilder(*command).redirectErrorStream(true).redirectOutput(log).start()
        if (process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
            CommandResult(process.exitValue(), log.readText())
        } else {
            process.destroyForcibly()
            CommandResult(-1, log.readText())
        }
    } catch (e: Exception) {
        CommandResult(-1, e.message.orEmpty())
    } finally {
        log.delete()
    }
}

/** Aksi ke sistem operasi: volume, layar tetap menyala, tautan, dan penghapusan aplikasi. */
internal object SystemControl {

    // Satu thread tetap: SetThreadExecutionState milik Windows berlaku per thread.
    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "newyear-system").apply { isDaemon = true }
    }
    private var awake = false
    private var inhibitor: Process? = null

    fun setVolumePercent(percent: Int) {
        worker.execute {
            runCatching {
                if (isWindows) WindowsApi.setVolumePercent(percent) else if (isLinux) setLinuxVolume(percent)
            }.onFailure { System.err.println("Volume tidak bisa diatur: $it") }
        }
    }

    private fun setLinuxVolume(percent: Int) {
        // PipeWire (wpctl) lebih dulu, PulseAudio (pactl) sebagai cadangan.
        val sink = "@DEFAULT_AUDIO_SINK@"
        if (runCommand("wpctl", "set-volume", sink, "$percent%").ok) {
            if (percent > 0) runCommand("wpctl", "set-mute", sink, "0")
        } else if (runCommand("pactl", "set-sink-volume", "@DEFAULT_SINK@", "$percent%").ok) {
            if (percent > 0) runCommand("pactl", "set-sink-mute", "@DEFAULT_SINK@", "0")
        }
    }

    fun setKeepAwake(enabled: Boolean) {
        worker.execute {
            if (enabled == awake) return@execute
            awake = enabled
            runCatching {
                if (isWindows) WindowsApi.keepAwake(enabled) else if (isLinux) inhibitLinux(enabled)
            }
        }
    }

    private fun inhibitLinux(enabled: Boolean) {
        stopInhibitor()
        if (!enabled) return
        val commands = listOf(
            // GNOME hanya mematikan layar bila inhibitor-nya lewat session manager.
            listOf("gnome-session-inhibit", "--inhibit", "idle", "--reason", "Hitung mundur", "sleep", "infinity"),
            listOf(
                "systemd-inhibit", "--what=idle:sleep", "--who=NewYear", "--why=Hitung mundur",
                "sleep", "infinity",
            ),
        )
        for (command in commands) {
            val process = runCatching { ProcessBuilder(command).start() }.getOrNull() ?: continue
            if (!process.waitFor(500, TimeUnit.MILLISECONDS)) {
                inhibitor = process
                return
            }
        }
    }

    private fun stopInhibitor() {
        inhibitor?.let { process ->
            process.descendants().forEach { it.destroy() }
            process.destroy()
        }
        inhibitor = null
    }

    /** Dipanggil saat aplikasi ditutup supaya inhibitor tidak tertinggal. */
    fun release() {
        runCatching {
            worker.submit {
                if (isLinux) stopInhibitor() else if (isWindows && awake) WindowsApi.keepAwake(false)
                awake = false
            }.get(3, TimeUnit.SECONDS)
        }
    }

    fun openUrl(url: String) {
        worker.execute {
            val opened = isLinux && runCommand("xdg-open", url).ok
            if (!opened) {
                runCatching { java.awt.Desktop.getDesktop().browse(URI(url)) }.onFailure {
                    if (isWindows) runCommand("rundll32", "url.dll,FileProtocolHandler", url)
                }
            }
        }
    }

    /**
     * Minta sistem menghapus aplikasi, dengan konfirmasi milik sistem. True berarti aplikasi harus
     * keluar (uninstaller sudah berjalan atau paket sudah terhapus). Memblokir; panggil di luar UI.
     */
    fun uninstall(): Boolean = runCatching {
        when {
            isWindows -> WindowsApi.startUninstaller()
            isLinux -> removeLinuxPackage()
            else -> false
        }
    }.getOrDefault(false)

    /** Selain Arch dianggap distro berbasis RPM, seperti sebelumnya. */
    private fun removeLinuxPackage(): Boolean {
        val distro = if (Codecs.distro == Distro.ARCH) Distro.ARCH else Distro.FEDORA
        return runCommand(*(distro.query + "newyear").toTypedArray()).ok &&
            runCommand("pkexec", *(distro.remove + "newyear").toTypedArray(), timeoutSeconds = 600).ok
    }
}
