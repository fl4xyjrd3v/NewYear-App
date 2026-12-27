package com.flaxbytz.newyear.desktop

import com.flaxbytz.newyear.Notices
import dev.nucleusframework.freedesktop.icons.FreedesktopIcon
import dev.nucleusframework.notification.linux.LinuxNotificationCenter
import dev.nucleusframework.notification.linux.LinuxNotificationListener
import dev.nucleusframework.notification.linux.Notification
import dev.nucleusframework.notification.linux.NotificationAction
import dev.nucleusframework.notification.linux.NotificationHints
import dev.nucleusframework.notification.windows.AdaptiveImageCrop
import dev.nucleusframework.notification.windows.DismissalReason
import dev.nucleusframework.notification.windows.ShortcutPolicy
import dev.nucleusframework.notification.windows.ToastNotificationListener
import dev.nucleusframework.notification.windows.WindowsNotificationCenter
import dev.nucleusframework.notification.windows.toast
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.swing.SwingUtilities

/** Kejadian dari notifikasi; selalu dipanggil di thread UI. */
internal interface NoticeEvents {
    fun onNoticeAction(index: Int, key: String, reply: String)
    fun onNoticeOpened()

    /** Desktop Linux tidak punya kolom balasan di notifikasi, jadi aplikasi yang menanyakannya. */
    fun onReplyRequested(index: Int)
}

/** Notifikasi asli sistem operasi: toast Windows atau D-Bus Linux. */
internal interface Notifier {
    fun show(state: Notices.State)
    fun reminder(title: String, text: String)
    fun remove(index: Int)
    fun dispose()

    companion object {
        fun create(directory: File, events: NoticeEvents): Notifier {
            val images = NoticeImages(File(directory, "avatars"))
            val notifier = runCatching {
                when {
                    isWindows -> WindowsNotifier(images, events)
                    isLinux -> LinuxNotifier(images, events)
                    else -> null
                }
            }.onFailure { System.err.println("Notifikasi tidak tersedia: $it") }.getOrNull()
            return notifier ?: NoNotifier
        }
    }
}

private object NoNotifier : Notifier {
    override fun show(state: Notices.State) = Unit
    override fun reminder(title: String, text: String) = Unit
    override fun remove(index: Int) = Unit
    override fun dispose() = Unit
}

/** Avatar bulat berisi huruf awal pengirim, disimpan sebagai PNG untuk dipakai notifikasi. */
private class NoticeImages(private val directory: File) {
    fun avatar(label: String, color: Long): File {
        val initial = (label.firstOrNull { it.isLetterOrDigit() } ?: 'N').uppercaseChar()
        val file = File(directory, "${initial.code}-${java.lang.Long.toHexString(color)}.png")
        if (file.isFile) return file
        val size = 128
        val image = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        graphics.color = Color(color.toInt(), true)
        graphics.fillOval(0, 0, size, size)
        graphics.color = Color.WHITE
        graphics.font = Font(Font.SANS_SERIF, Font.BOLD, size / 2)
        val metrics = graphics.fontMetrics
        val text = initial.toString()
        graphics.drawString(
            text,
            (size - metrics.stringWidth(text)) / 2,
            (size - metrics.height) / 2 + metrics.ascent,
        )
        graphics.dispose()
        directory.mkdirs()
        ImageIO.write(image, "png", file)
        return file
    }
}

private const val GROUP = "newyear"
private const val REPLY_INPUT = "reply"
private const val OPEN_ARGUMENT = "open"

private class WindowsNotifier(
    private val images: NoticeImages,
    private val events: NoticeEvents,
) : Notifier, ToastNotificationListener {

    init {
        // Pustaka membuat shortcut Start Menu ber-AUMID; tanpa itu Windows tidak menampilkan toast.
        check(
            WindowsNotificationCenter.isAvailable && WindowsNotificationCenter.initialize(
                aumid = "Flaxbytz.NewYear",
                appName = "NewYear",
                shortcutPolicy = ShortcutPolicy.REQUIRE_CREATE,
            ),
        ) { "Windows toast tidak bisa disiapkan" }
        WindowsNotificationCenter.addListener(this)
    }

    override fun show(state: Notices.State) {
        val notice = Notices.notice(state.index, state.name, state.year)
        val buttons = Notices.visibleActions(state)
        val lines = listOf(notice.body) +
            if (notice.conversation) state.replies.map { "Anda: $it" } else state.lines
        val content = toast {
            launch = OPEN_ARGUMENT
            visual {
                text(notice.groupTitle?.let { "${notice.sender} • $it" } ?: notice.sender)
                text(lines.joinToString("\n"))
                appLogo(
                    images.avatar(notice.sender, notice.color).toURI().toString(),
                    crop = AdaptiveImageCrop.CIRCLE,
                )
                attribution(listOfNotNull(notice.platform, "Dibaca".takeIf { state.read }).joinToString(" • "))
            }
            if (buttons.isNotEmpty()) {
                actions {
                    buttons.forEach { action ->
                        if (action.kind == Notices.Kind.REPLY) {
                            textBox(REPLY_INPUT, placeholder = action.title)
                            button(action.title, action.key, inputId = REPLY_INPUT)
                        } else {
                            button(action.title, action.key)
                        }
                    }
                }
            }
            silentAudio()
        }
        WindowsNotificationCenter.show(content, tag = "n${state.index}", group = GROUP)
    }

    override fun reminder(title: String, text: String) {
        val content = toast {
            launch = OPEN_ARGUMENT
            visual {
                text(title)
                text(text)
            }
        }
        WindowsNotificationCenter.show(content, tag = "reminder", group = GROUP)
    }

    override fun remove(index: Int) {
        WindowsNotificationCenter.remove("n$index", GROUP)
    }

    override fun dispose() {
        WindowsNotificationCenter.removeListener(this)
        WindowsNotificationCenter.uninitialize()
    }

    override fun onActivated(tag: String, group: String, arguments: String, userInputs: Map<String, String>) {
        val index = tag.removePrefix("n").toIntOrNull()
        val reply = userInputs[REPLY_INPUT].orEmpty()
        SwingUtilities.invokeLater {
            if (index == null || arguments == OPEN_ARGUMENT) {
                events.onNoticeOpened()
            } else {
                events.onNoticeAction(index, arguments, reply)
            }
        }
    }

    override fun onDismissed(tag: String, group: String, reason: DismissalReason) = Unit

    override fun onFailed(tag: String, group: String, errorCode: Int) {
        System.err.println("Toast $tag gagal: $errorCode")
    }
}

private class LinuxNotifier(
    private val images: NoticeImages,
    private val events: NoticeEvents,
) : Notifier, LinuxNotificationListener {

    /** Nomor notifikasi D-Bus per indeks, supaya pembaruan mengganti yang lama. */
    private val ids = HashMap<Int, Int>()
    private val markup: Boolean
    private val icon: FreedesktopIcon

    init {
        check(LinuxNotificationCenter.isAvailable) { "Layanan notifikasi D-Bus tidak ada" }
        LinuxNotificationCenter.addListener(this)
        markup = "body-markup" in LinuxNotificationCenter.getCapabilities()
        icon = FreedesktopIcon.Custom(images.avatar("NewYear", 0xFFE0A82EL).toURI().toString())
    }

    override fun show(state: Notices.State) {
        val notice = Notices.notice(state.index, state.name, state.year)
        val lines = listOf(notice.body) +
            if (notice.conversation) state.replies.map { "Anda: $it" } else state.lines
        val title = notice.groupTitle?.let { "${notice.sender} • $it" } ?: notice.sender
        val suffix = listOfNotNull(
            notice.platform.takeIf { it != notice.sender },
            "Dibaca".takeIf { state.read },
        ).joinToString(" • ")
        ids[state.index] = send(
            replaces = ids[state.index] ?: 0,
            title = if (suffix.isEmpty()) title else "$title — $suffix",
            body = lines.joinToString("\n"),
            actions = listOf(NotificationAction(NotificationAction.DEFAULT_KEY, "Buka")) +
                Notices.visibleActions(state).map { NotificationAction(it.key, it.title) },
            image = images.avatar(notice.sender, notice.color),
            silent = true,
        )
    }

    override fun reminder(title: String, text: String) {
        send(0, title, text, emptyList(), images.avatar("NewYear", 0xFFE0A82EL), silent = false)
    }

    private fun send(
        replaces: Int,
        title: String,
        body: String,
        actions: List<NotificationAction>,
        image: File,
        silent: Boolean,
    ): Int = LinuxNotificationCenter.notify(
        Notification(
            appName = "NewYear",
            replacesId = replaces,
            appIcon = icon,
            summary = title,
            // Server yang membaca markup akan salah mengartikan <, >, dan & bila tidak diloloskan.
            body = if (markup) body.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") else body,
            actions = actions,
            hints = NotificationHints(
                imagePath = FreedesktopIcon.Custom(image.toURI().toString()),
                suppressSound = silent,
            ),
        ),
    )

    override fun remove(index: Int) {
        ids.remove(index)?.let(LinuxNotificationCenter::closeNotification)
    }

    override fun dispose() {
        LinuxNotificationCenter.removeListener(this)
    }

    override fun onActionInvoked(notificationId: Int, actionKey: String) {
        SwingUtilities.invokeLater {
            val index = ids.entries.firstOrNull { it.value == notificationId }?.key
            when {
                index == null || actionKey == NotificationAction.DEFAULT_KEY -> events.onNoticeOpened()
                actionKey == REPLY_INPUT -> events.onReplyRequested(index)
                else -> events.onNoticeAction(index, actionKey, "")
            }
        }
    }
}
