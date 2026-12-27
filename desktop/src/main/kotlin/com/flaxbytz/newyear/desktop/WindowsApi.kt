package com.flaxbytz.newyear.desktop

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.Guid
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.WinReg
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import java.io.File
import com.sun.jna.Function as NativeFunction

/** Panggilan Win32 lewat JNA: Core Audio, status daya, dan uninstaller MSI. */
internal object WindowsApi {

    private interface Power : StdCallLibrary {
        fun SetThreadExecutionState(flags: Int): Int
    }

    private val power by lazy { Native.load("kernel32", Power::class.java) }

    private const val ES_CONTINUOUS = 0x80000000.toInt()
    private const val ES_SYSTEM_REQUIRED = 0x00000001
    private const val ES_DISPLAY_REQUIRED = 0x00000002
    private const val CLSCTX_ALL = 23

    fun keepAwake(enabled: Boolean) {
        val extra = if (enabled) ES_SYSTEM_REQUIRED or ES_DISPLAY_REQUIRED else 0
        power.SetThreadExecutionState(ES_CONTINUOUS or extra)
    }

    /** Atur volume perangkat keluaran utama lewat IAudioEndpointVolume. */
    fun setVolumePercent(percent: Int) {
        val initialized = Ole32.INSTANCE.CoInitializeEx(null, Ole32.COINIT_MULTITHREADED).toInt() >= 0
        try {
            val enumerator = PointerByReference()
            val created = Ole32.INSTANCE.CoCreateInstance(
                Guid.CLSID("{BCDE0395-E52F-467C-8E3D-C4579291692E}"),
                null,
                CLSCTX_ALL,
                Guid.IID("{A95664D2-9614-4F35-A746-DE8DB63617E6}"),
                enumerator,
            )
            check(created.toInt() >= 0) { "MMDeviceEnumerator: $created" }
            val device = PointerByReference()
            // IMMDeviceEnumerator::GetDefaultAudioEndpoint(eRender, eMultimedia)
            call(enumerator.value, 4, 0, 1, device)
            val endpoint = PointerByReference()
            // IMMDevice::Activate(IAudioEndpointVolume)
            call(device.value, 3, Guid.IID("{5CDF2C82-841E-4546-9722-0CF74078229A}"), CLSCTX_ALL, null, endpoint)
            // IAudioEndpointVolume::SetMasterVolumeLevelScalar, lalu SetMute(false)
            call(endpoint.value, 7, percent.coerceIn(0, 100) / 100f, null)
            if (percent > 0) call(endpoint.value, 14, 0, null)
            listOf(endpoint.value, device.value, enumerator.value).forEach(::release)
        } finally {
            if (initialized) Ole32.INSTANCE.CoUninitialize()
        }
    }

    /** Panggil metode COM ke-[index] pada vtable [instance]. */
    private fun call(instance: Pointer, index: Int, vararg arguments: Any?) {
        val result = method(instance, index).invokeInt(arrayOf<Any?>(instance, *arguments))
        check(result >= 0) { "COM #$index gagal: 0x${Integer.toHexString(result)}" }
    }

    private fun release(instance: Pointer) {
        method(instance, 2).invokeInt(arrayOf<Any?>(instance))
    }

    private fun method(instance: Pointer, index: Int): NativeFunction = NativeFunction.getFunction(
        instance.getPointer(0).getPointer(index.toLong() * Native.POINTER_SIZE),
        NativeFunction.ALT_CONVENTION,
    )

    /** Jalankan "msiexec /x" untuk paket NewYear; Windows Installer sendiri yang meminta konfirmasi. */
    fun startUninstaller(): Boolean {
        val product = findProductCode() ?: return false
        // Shortcut Start Menu ini dibuat aplikasi (bukan installer), jadi dihapus sendiri.
        System.getenv("APPDATA")?.let {
            File(it, "Microsoft/Windows/Start Menu/Programs/NewYear.lnk").delete()
        }
        ProcessBuilder("msiexec", "/x", product).start()
        return true
    }

    private fun findProductCode(): String? {
        val path = "Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall"
        for (root in listOf(WinReg.HKEY_CURRENT_USER, WinReg.HKEY_LOCAL_MACHINE)) {
            if (!Advapi32Util.registryKeyExists(root, path)) continue
            val found = Advapi32Util.registryGetKeys(root, path).firstOrNull { key ->
                key.startsWith("{") && runCatching {
                    Advapi32Util.registryGetStringValue(root, "$path\\$key", "DisplayName") == "NewYear"
                }.getOrDefault(false)
            }
            if (found != null) return found
        }
        return null
    }
}
