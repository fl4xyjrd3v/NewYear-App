package com.flaxbytz.newyear.desktop

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.flaxbytz.newyear.DeveloperAccounts
import com.flaxbytz.newyear.CELEBRATION_MILLIS
import com.flaxbytz.newyear.NewYearClock
import com.flaxbytz.newyear.Notices
import com.flaxbytz.newyear.ServerTime
import io.github.kdroidfilter.composemediaplayer.InitialPlayerState
import io.github.kdroidfilter.composemediaplayer.VideoPlayerState
import io.github.kdroidfilter.composemediaplayer.createVideoPlayerState
import java.io.File
import java.net.URI
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.ceil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext

internal sealed interface AppDialog {
    data object Codec : AppDialog
    data object CodecInstalling : AppDialog
    data class CodecStore(val stillMissing: Boolean = false) : AppDialog
    data class CodecFailed(val detail: String) : AppDialog
    data object Login : AppDialog
    data object LoginWaiting : AppDialog
    data class LoginFailed(val detail: String) : AppDialog
    data object Profile : AppDialog
    data object Logout : AppDialog
    data object About : AppDialog
    data class End(val secondsLeft: Int) : AppDialog
    data object Stay : AppDialog
    data class Reply(val index: Int) : AppDialog
}

/** Semua teks dan warna layar hitung mundur pada satu saat. */
internal data class Countdown(
    val year: Int = 0,
    val afterMidnight: Boolean = false,
    val clock: String = "--:--:--",
    val date: String = "",
    val footerYear: Int = 0,
    val days: String = "000",
    val hours: String = "00",
    val minutes: String = "00",
    val seconds: String = "00",
    val status: String? = null,
    val background: List<Color> = themeGradient(0.7f),
)

/** Satu kali jalan efek; [startedAt] adalah saat 00:00:00 menurut jam monotonik. */
internal data class EffectRun(val id: Int, val startedAt: Long, val year: Int)

internal data class Snack(
    val message: String,
    val actionLabel: String,
    val error: Boolean,
    val onAction: () -> Unit,
)

/** Padanan MainActivity Android: jam, hitung mundur, dan naskah perayaan. */
internal class AppController(
    private val store: Store,
    val build: BuildInfo,
    private val exit: () -> Unit,
) : NoticeEvents {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)
    private val google = GoogleSignIn(build.googleClientId, build.googleClientSecret)
    private var notifier: Notifier? = null

    var countdown by mutableStateOf(Countdown())
        private set
    var dialog by mutableStateOf<AppDialog?>(null)
        private set
    var toast by mutableStateOf<String?>(null)
        private set
    var snack by mutableStateOf<Snack?>(null)
        private set
    var account by mutableStateOf(store.account)
        private set
    var photo by mutableStateOf<ImageBitmap?>(null)
        private set
    var developerMode by mutableStateOf(false)
        private set
    var fireworks by mutableStateOf<EffectRun?>(null)
        private set
    var celebrationFx by mutableStateOf<EffectRun?>(null)
        private set
    var burst by mutableStateOf(0)
        private set
    var secondPulse by mutableStateOf(0)
        private set
    var flash by mutableStateOf(false)
        private set
    var shaking by mutableStateOf(false)
        private set
    var discoHue by mutableStateOf<Float?>(null)
        private set
    var focusRequest by mutableStateOf(0)
        private set
    var video by mutableStateOf<VideoPlayerState?>(null)
        private set

    val videoHint: String = File(store.directory, VIDEO_NAME).path

    val isDeveloper: Boolean
        get() = DeveloperAccounts.isDeveloper(account?.email)

    private var videoFile: File? = null
    private var sample: ServerTime.Sample? = null
    private var ticker: Job? = null
    private var lastWall = 0L
    private var lastMonotonic = 0L

    private var targetYear = 0
    private var finishedYear = 0
    private var demo = false
    private var demoStartedAt = 0L
    private var lastShownSecond = -1L
    private var celebrationStartedAt: Long? = null
    private var endShown = false
    private var closeRequested = false
    private var volumeAdjusted = false
    private var endVolumeMuted = false
    private var videoPreloadRequested = false
    private var videoPlaybackRequested = false
    private var videoStopped = true
    private var reminderShownYear = 0
    private var runId = 0

    private val notices = HashMap<Int, Notices.State>()
    private val celebrationJobs = mutableListOf<Job>()
    private var blinkJob: Job? = null
    private var shakeJob: Job? = null
    private var discoJob: Job? = null
    private var toastJob: Job? = null
    private var snackJob: Job? = null
    private var endJob: Job? = null
    private var videoJob: Job? = null
    private var signInJob: Job? = null

    private val clockFormat = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val dateFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.forLanguageTag("id-ID"))

    fun start() {
        scope.launch {
            val missing = withContext(Dispatchers.IO) { Codecs.needsInstall() }
            if (missing) dialog = AppDialog.Codec else continueStart()
        }
    }

    private fun continueStart() {
        notifier = Notifier.create(store.directory, this)
        videoFile = findVideo()
        // Player baru dibuat setelah codec ada, supaya GStreamer membaca plugin yang lengkap.
        if (videoFile != null) {
            video = runCatching { createVideoPlayerState() }
                .onFailure { System.err.println("Pemutar video gagal: $it") }.getOrNull()
        }
        // Sama seperti Android: tanpa akun, jam dan perayaan tidak berjalan.
        if (account == null) dialog = AppDialog.Login else startSession()
    }

    /** Hanya dipanggil setelah ada akun Google. */
    private fun startSession() {
        developerMode = isDeveloper && store.developerMode
        finishedYear = store.finishedYear
        loadPhoto()
        beginClock()
        // Dipakai CI: langsung jalankan demo beserta video supaya kesalahan saat jalan ketahuan.
        if (System.getenv("NEWYEAR_SMOKE_TEST") != null) {
            startDemo()
            playVideo(CELEBRATION_MILLIS)
            scope.launch {
                delay(10_000)
                val player = video
                println(
                    "SMOKE video hasMedia=${player?.hasMedia} isPlaying=${player?.isPlaying} " +
                        "detik=${player?.currentTime} error=${player?.error}",
                )
            }
        }
    }

    private fun findVideo(): File? = listOfNotNull(
        File(store.directory, VIDEO_NAME),
        System.getProperty("compose.application.resources.dir")?.let { File(it, VIDEO_NAME) },
    ).firstOrNull { it.isFile }

    fun quit() {
        stopCelebrationEffects()
        SystemControl.release()
        runCatching { video?.dispose() }
        runCatching { notifier?.dispose() }
        google.cancel()
        scope.cancel()
        exit()
    }

    fun closeDialog() {
        dialog = null
    }

    // ---- Codec AV1 ----

    fun installCodecs() {
        if (isWindows) {
            dialog = AppDialog.CodecStore()
            scope.launch { withContext(Dispatchers.IO) { Codecs.openStore() } }
            return
        }
        dialog = AppDialog.CodecInstalling
        scope.launch {
            val result = withContext(Dispatchers.IO) { Codecs.install() }
            val missing = withContext(Dispatchers.IO) { Codecs.needsInstall() }
            if (missing) {
                dialog = AppDialog.CodecFailed(result.output.trim().takeLast(600))
            } else {
                dialog = null
                continueStart()
            }
        }
    }

    fun recheckCodecs() {
        scope.launch {
            if (withContext(Dispatchers.IO) { Codecs.needsInstall() }) {
                dialog = AppDialog.CodecStore(stillMissing = true)
            } else {
                skipCodecs()
            }
        }
    }

    /** Untuk PC tanpa Microsoft Store: hitung mundur tetap bisa dipakai. */
    fun skipCodecs() {
        dialog = null
        continueStart()
    }

    // ---- Akun ----

    fun signIn() {
        dialog = AppDialog.LoginWaiting
        signInJob = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { google.signIn(SystemControl::openUrl) }
                store.saveAccount(result)
                account = result
                dialog = null
                focusRequest++
                startSession()
            } catch (e: Exception) {
                if (isActive) dialog = AppDialog.LoginFailed(e.message.orEmpty())
            }
        }
    }

    fun cancelSignIn() {
        signInJob?.cancel()
        google.cancel()
        dialog = AppDialog.Login
    }

    fun showProfile() {
        dialog = if (account == null) AppDialog.Login else AppDialog.Profile
    }

    fun askLogout() {
        if (account != null) dialog = AppDialog.Logout
    }

    fun logout() {
        store.clearAccount()
        quit()
    }

    fun showAbout() {
        dialog = AppDialog.About
    }

    private fun loadPhoto() {
        val url = account?.photoUrl?.takeIf { it.startsWith("https://") } ?: return
        scope.launch {
            photo = withContext(Dispatchers.IO) {
                runCatching {
                    val connection = URI(url).toURL().openConnection()
                    connection.connectTimeout = 10_000
                    connection.readTimeout = 10_000
                    connection.getInputStream().use { ImageIO.read(it) }?.toComposeImageBitmap()
                }.getOrNull()
            }
        }
    }

    // ---- Menu developer ----

    fun toggleDeveloperMode() {
        val enabled = !developerMode
        developerMode = enabled
        store.developerMode = enabled
        finishedYear = store.finishedYear
        demo = false
        resetCycle()
        showToast(
            if (enabled) "Fitur Developer aktif: waktu mengikuti perangkat." else "Fitur Developer dinonaktifkan.",
        )
        if (enabled) startTicker() else beginClock()
    }

    fun startDemo() {
        resetCycle()
        demo = true
        demoStartedAt = SystemClock.elapsedRealtime()
        startTicker() // Tick pertama memulai perayaan.
    }

    fun resetDemo() {
        demo = false
        if (developerMode) {
            finishedYear = 0
            store.finishedYear = 0
        }
        resetCycle()
        startTicker()
    }

    // ---- Jam ----

    private fun beginClock() {
        ticker?.cancel()
        if (developerMode) {
            startTicker()
            return
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) { ServerTime.fetch() }
            if (result == null) {
                showOffline()
            } else {
                sample = result
                startTicker()
            }
        }
    }

    private fun showOffline() {
        // Tetap tampil sampai pengguna menekan Keluar.
        showSnack(Snack("NewYear butuh internet.", "Keluar", error = true, onAction = ::quit), null)
    }

    private fun startTicker() {
        ticker?.cancel()
        lastMonotonic = 0L
        ticker = scope.launch {
            while (isActive) delay(tick())
        }
    }

    private fun currentTime(): Instant {
        val server = sample
        return if (developerMode || server == null) {
            Instant.now()
        } else {
            Instant.ofEpochMilli(server.epochMillis + (SystemClock.elapsedRealtime() - server.elapsedMillis))
        }
    }

    /** Jam monotonik berhenti saat komputer tidur; lompatan jam dinding menandainya. */
    private fun followClockJumps() {
        val wall = System.currentTimeMillis()
        val monotonic = SystemClock.elapsedRealtime()
        if (lastMonotonic != 0L) {
            val jump = (wall - lastWall) - (monotonic - lastMonotonic)
            val server = sample
            if (abs(jump) > 2_000L && server != null) {
                sample = server.copy(epochMillis = server.epochMillis + jump)
                scope.launch {
                    withContext(Dispatchers.IO) { ServerTime.fetch() }?.let { sample = it }
                }
            }
        }
        lastWall = wall
        lastMonotonic = monotonic
    }

    /** Perbarui layar dan picu kejadian; hasilnya jeda sampai tick berikutnya. */
    private fun tick(): Long {
        followClockJumps()
        val now = currentTime()
        val year = NewYearClock.targetYear(now, finishedYear)
        if (year != targetYear) {
            val firstTick = targetYear == 0
            targetYear = year
            if (!firstTick) resetCycle()
        }
        val remaining = if (demo) {
            -(SystemClock.elapsedRealtime() - demoStartedAt)
        } else {
            NewYearClock.startOf(targetYear).toEpochMilli() - now.toEpochMilli()
        }
        val afterMidnight = remaining <= 0L
        val age = -remaining
        val shown = if (afterMidnight) age / 1_000L else ceil(remaining / 1_000.0).toLong()
        val celebrating = afterMidnight && age < CELEBRATION_MILLIS

        SystemControl.setKeepAwake(remaining <= KEEP_AWAKE_BEFORE && remaining > -KEEP_AWAKE_AFTER)

        if (shown != lastShownSecond) {
            lastShownSecond = shown
            if (celebrating) secondPulse++
        }
        if (celebrating && celebrationStartedAt == null) {
            celebrationStartedAt = SystemClock.elapsedRealtime() - age
            onNewYear(age)
        }

        val local = now.atZone(ZoneId.systemDefault())
        countdown = Countdown(
            year = targetYear,
            afterMidnight = afterMidnight,
            clock = clockFormat.format(local),
            date = dateFormat.format(local),
            footerYear = local.year,
            days = "%03d".format(shown / 86_400),
            hours = "%02d".format((shown % 86_400) / 3_600),
            minutes = "%02d".format((shown % 3_600) / 60),
            seconds = "%02d".format(shown % 60),
            status = if (celebrating) celebrationLine(age / 500L) else null,
            background = backgroundColors(remaining, celebrating, age, discoHue != null),
        )
        if (afterMidnight && !celebrating) finishCelebration()

        if (!demo) triggerCountdownEvents(remaining)

        val countdownDelay = when {
            celebrating -> 100L
            !afterMidnight && remaining <= 3_000L -> 50L
            afterMidnight -> 1_000L - (age % 1_000L) + 5L
            else -> (remaining % 1_000L).let { if (it == 0L) 1_000L else it } + 5L
        }
        // Jam di atas hitung mundur juga berganti tepat pada detiknya.
        return minOf(countdownDelay, 1_000L - now.toEpochMilli() % 1_000L + 5L)
    }

    private fun triggerCountdownEvents(remaining: Long) {
        if (remaining in 1..120_000L && reminderShownYear != targetYear) {
            reminderShownYear = targetYear
            if (store.reminderYear != targetYear) {
                notify { it.reminder("Segeralah masuk ke aplikasi!", "$targetYear akan datang dalam 2 menit lagi.") }
                if (!developerMode) store.reminderYear = targetYear
            }
        }
        // 23:58:58: volume sistem diatur ke 75%.
        if (!volumeAdjusted && remaining <= 62_000L && remaining > -CELEBRATION_MILLIS) {
            volumeAdjusted = true
            SystemControl.setVolumePercent(VOLUME_PERCENT)
        }
        if (!videoPreloadRequested && remaining in 61_001L..PRELOAD_BEFORE) {
            videoPreloadRequested = true
            preloadVideo()
        }
        // 23:58:59: putar. Video berhenti di 00:00:30 bersama efek.
        if (!videoPlaybackRequested && remaining <= 61_000L && remaining > -CELEBRATION_MILLIS) {
            videoPlaybackRequested = true
            SystemControl.setVolumePercent(VOLUME_PERCENT)
            playVideo(remaining + CELEBRATION_MILLIS)
        }
    }

    // ---- Video ----

    private fun preloadVideo() {
        val player = video ?: return
        val file = videoFile ?: return
        runCatching { player.openUri(file.absolutePath, InitialPlayerState.PAUSE) }
    }

    private fun playVideo(stopAfterMillis: Long) {
        val player = video ?: return
        val file = videoFile ?: return
        videoStopped = false
        runCatching {
            player.volume = 1f
            if (player.hasMedia) player.play() else player.openUri(file.absolutePath, InitialPlayerState.PLAY)
        }
        videoJob?.cancel()
        videoJob = scope.launch {
            val watchdog = minOf(3_000L, stopAfterMillis)
            delay(watchdog)
            if (!player.isPlaying) runCatching { player.play() }
            delay(stopAfterMillis - watchdog)
            stopVideo()
        }
    }

    private fun stopVideo() {
        if (videoStopped) return
        videoStopped = true
        videoJob?.cancel()
        runCatching { video?.stop() }
    }

    // ---- Perayaan ----

    private fun currentAge(): Long {
        val startedAt = celebrationStartedAt ?: return 0L
        return (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0L)
    }

    private fun onNewYear(age: Long) {
        stopCelebrationEffects()
        if (!demo && !developerMode) store.celebratedYear = targetYear
        val year = targetYear
        burst++ // kilatan putih, guncangan, dan denyut kotak angka
        fireworks = EffectRun(++runId, SystemClock.elapsedRealtime() - age, year)
        startAt(400L, age) { celebrationFx = EffectRun(++runId, SystemClock.elapsedRealtime() - it, year) }
        startAt(900L, age) { blink(SCREEN_BLINK_MILLIS - it, SLOW_BLINK) }
        startAt(1_500L, age) { shake(SHAKE_MILLIS - it) }
        startAt(2_200L, age) { startDisco() }

        // Lapisan dihentikan bertahap supaya satu frame tidak menanggung semua transisi.
        schedule(28_500L, age) { fireworks = null }
        schedule(29_000L, age) { celebrationFx = null }
        schedule(29_500L, age) { stopDisco() }

        greetings(year).forEach { (at, message) -> schedule(at, age) { showToast(message) } }

        val slot = CELEBRATION_MILLIS / CLOUDFLARE_ERRORS
        repeat(CLOUDFLARE_ERRORS) { index ->
            schedule(index * slot, age) { showFakeCloudflareError(index + 1, slot - 250L) }
        }

        val name = account?.name?.ifBlank { account?.email?.substringBefore('@') }
            ?: System.getProperty("user.name").orEmpty()
        val interval = CELEBRATION_MILLIS / Notices.COUNT
        repeat(Notices.COUNT) { index ->
            schedule(index * interval, age) {
                val state = Notices.State(index, name, year, System.currentTimeMillis())
                notices[index] = state
                notify { it.show(state) }
            }
        }

        schedule(CELEBRATION_MILLIS, age) {
            stopCelebrationEffects()
            if (!demo) muteAtCelebrationEnd()
            if (closeRequested) quit()
        }
    }

    private fun schedule(atMillis: Long, age: Long, action: () -> Unit) {
        if (atMillis < age - 1_000L) return
        celebrationJobs += scope.launch {
            delay((atMillis - age).coerceAtLeast(0L))
            action()
        }
    }

    /** Seperti [schedule], tetapi yang terlambat tetap dijalankan dengan umur perayaan sebenarnya. */
    private fun startAt(atMillis: Long, age: Long, action: (Long) -> Unit) {
        celebrationJobs += scope.launch {
            delay((atMillis - age).coerceAtLeast(0L))
            action(currentAge())
        }
    }

    /** Pengganti senter: layar berkedip putih tipis, tetap di bawah 3 kedipan per detik. */
    private fun blink(durationMillis: Long, halfPeriod: Long) {
        blinkJob?.cancel()
        blinkJob = scope.launch {
            val until = SystemClock.elapsedRealtime() + durationMillis
            while (SystemClock.elapsedRealtime() < until) {
                flash = !flash
                delay(halfPeriod)
            }
            flash = false
        }
    }

    /** Pengganti getaran: isi window berguncang 700 ms, jeda 100 ms. */
    private fun shake(durationMillis: Long) {
        shakeJob?.cancel()
        shakeJob = scope.launch {
            val until = SystemClock.elapsedRealtime() + durationMillis
            while (SystemClock.elapsedRealtime() < until) {
                shaking = true
                delay(700L)
                shaking = false
                delay(100L)
            }
        }
    }

    private fun startDisco() {
        discoJob?.cancel()
        discoJob = scope.launch {
            var hue = 0f
            while (isActive) {
                hue = (hue + 22f) % 360f
                discoHue = hue
                delay(160L)
            }
        }
    }

    private fun stopDisco() {
        discoJob?.cancel()
        discoHue = null
    }

    private fun showToast(message: String) {
        toastJob?.cancel()
        toast = message
        toastJob = scope.launch {
            delay(2_000L)
            toast = null
        }
    }

    /** [durationMillis] null berarti snackbar tidak hilang sendiri. */
    private fun showSnack(value: Snack, durationMillis: Long?) {
        snackJob?.cancel()
        snack = value
        snackJob = durationMillis?.let {
            scope.launch {
                delay(it)
                snack = null
            }
        }
    }

    private fun showFakeCloudflareError(attempt: Int, durationMillis: Long) {
        showSnack(
            Snack(
                "Cloudflare Error 520: unknown error ($attempt/$CLOUDFLARE_ERRORS)",
                "Coba lagi",
                error = true,
                onAction = {
                    showSnack(
                        Snack("Tenang, cuma pura-pura. Selamat tahun baru! 🎉", "", error = false) {},
                        2_000L,
                    )
                },
            ),
            durationMillis,
        )
    }

    private fun stopCelebrationEffects() {
        celebrationJobs.forEach { it.cancel() }
        celebrationJobs.clear()
        toastJob?.cancel()
        toast = null
        snackJob?.cancel()
        snack = null
        stopDisco()
        celebrationFx = null
        fireworks = null
        blinkJob?.cancel()
        flash = false
        shakeJob?.cancel()
        shaking = false
    }

    private fun muteAtCelebrationEnd() {
        if (endVolumeMuted) return
        endVolumeMuted = true
        SystemControl.setVolumePercent(0)
    }

    /** Detik ke-30 dan seterusnya: video berhenti, lalu popup hapus muncul. */
    private fun finishCelebration() {
        // Volume hanya dibisukan bila perayaannya benar-benar berjalan, bukan tiap buka app 1 Januari.
        if (!demo && celebrationStartedAt != null) muteAtCelebrationEnd()
        stopVideo()
        if (closeRequested) {
            quit()
            return
        }
        val witnessed = celebrationStartedAt != null || (!demo && store.celebratedYear == targetYear)
        if (witnessed) showEndDialog()
    }

    private fun showEndDialog() {
        if (endShown) return
        endShown = true
        focusRequest++
        endJob?.cancel()
        endJob = scope.launch {
            for (left in 5 downTo 1) {
                dialog = AppDialog.End(left)
                delay(1_000L)
            }
            uninstall()
        }
    }

    /** "Batalkan" pada popup hapus. */
    fun keepInstalled() {
        endJob?.cancel()
        dialog = AppDialog.Stay
    }

    fun uninstall() {
        endJob?.cancel()
        dialog = null
        scope.launch {
            if (withContext(Dispatchers.IO) { SystemControl.uninstall() }) {
                quit()
            } else {
                showToast("Konfirmasi penghapusan tidak dapat dibuka.")
                dialog = AppDialog.Stay
            }
        }
    }

    /** Tombol "Oke" pada "Kamu yakin?": app tetap terpasang dan menghitung mundur tahun depan. */
    fun startNextYear() {
        dialog = null
        val now = currentTime()
        val year = NewYearClock.targetYear(now, finishedYear)
        if (demo) {
            demo = false
            resetCycle()
        } else if (!now.isBefore(NewYearClock.startOf(year))) {
            finishedYear = year
            store.finishedYear = year
        }
        startTicker()
    }

    private fun resetCycle() {
        stopCelebrationEffects()
        endJob?.cancel()
        if (dialog is AppDialog.End || dialog == AppDialog.Stay) dialog = null
        stopVideo()
        videoPlaybackRequested = false
        videoPreloadRequested = false
        volumeAdjusted = false
        endVolumeMuted = false
        celebrationStartedAt = null
        endShown = false
        closeRequested = false
        reminderShownYear = 0
        notices.clear()
    }

    // ---- Notifikasi ----

    private fun notify(action: (Notifier) -> Unit) {
        val target = notifier ?: return
        runCatching { action(target) }.onFailure { System.err.println("Notifikasi gagal: $it") }
    }

    override fun onNoticeAction(index: Int, key: String, reply: String) {
        val state = notices[index] ?: return
        LINKS[key]?.let(SystemControl::openUrl)
        val next = Notices.press(state, key, reply)
        if (next == null) {
            notices.remove(index)
            notify { it.remove(index) }
            return
        }
        notices[index] = next
        notify { it.show(next) }
        when (key) {
            "android_close" -> requestClose()
            "android_update" -> blink(10_000L, FAST_BLINK)
        }
    }

    override fun onNoticeOpened() {
        focusRequest++
    }

    override fun onReplyRequested(index: Int) {
        if (dialog == null || dialog is AppDialog.Reply) {
            dialog = AppDialog.Reply(index)
            focusRequest++
        }
    }

    fun sendReply(index: Int, text: String) {
        dialog = null
        onNoticeAction(index, "reply", text)
    }

    private fun requestClose() {
        if (celebrationStartedAt != null && currentAge() < CELEBRATION_MILLIS) closeRequested = true else quit()
    }

    private fun celebrationLine(halfSecond: Long): String = when ((halfSecond / 3L) % 4L) {
        0L -> "Happy New Year! Semoga tahun ini penuh hal baik."
        1L -> "Sugeng warsa enggal! Mugi tansah pinaringan kabegjan."
        2L -> "كل عام وأنتم بخير — Selamat Tahun Baru!"
        else -> "Selamat Tahun Baru! A new year, a fresh beginning."
    }

    private fun greetings(year: Int) = listOf(
        400L to "🎆 SELAMAT TAHUN BARU $year!",
        7_000L to "🥳 Yeayy, $year resmi dimulai!",
        14_000L to "🎉 Semoga tahun ini lebih baik dari kemarin",
        21_000L to "✨ Bismillah, semoga lancar semuanya",
        27_500L to "💫 Sugeng warsa enggal!",
    )

    private companion object {
        const val VIDEO_NAME = "newyear.mp4"
        const val PRELOAD_BEFORE = 140_000L
        const val KEEP_AWAKE_BEFORE = 86_400_000L
        const val KEEP_AWAKE_AFTER = 90_000L
        const val VOLUME_PERCENT = 75
        const val SCREEN_BLINK_MILLIS = 7_000L
        const val SHAKE_MILLIS = 8_000L
        const val SLOW_BLINK = 250L
        const val FAST_BLINK = 170L
        const val CLOUDFLARE_ERRORS = 8

        val LINKS = mapOf(
            "tt_interested" to "https://www.tiktok.com/@cymdrak/video/7722050536211516679",
            "ig_reels" to "https://www.instagram.com/reel/DhUmv1jtl8u",
            "yt_watch" to "https://youtu.be/JJczhZL8KuU",
            "sp_replay" to "https://open.spotify.com/track/3lyNwsohK73iKsGWHLFtMp",
            "rb_claim" to "https://www.roblox.com/games/16732694052",
            "sh_checkout" to "https://id.shp.ee/7T9nCmQi",
        )
    }
}
