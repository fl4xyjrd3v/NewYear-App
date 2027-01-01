package com.flaxbytz.newyear

import android.Manifest
import android.animation.ObjectAnimator
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.flaxbytz.newyear.databinding.ActivityMainBinding
import com.flaxbytz.newyear.databinding.PopupAccountBinding
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MainActivity : BaseActivity() {

    private lateinit var binding: ActivityMainBinding
    private val handler = Handler(Looper.getMainLooper())
    private val credentialManager by lazy { CredentialManager.create(this) }
    private var serverEpochMillis: Long? = null
    private var serverSyncElapsedMillis = 0L
    private var syncing = false
    private var videoPlaybackRequested = false
    private var exactAlarmPrompted = false
    private var developerDemo = false
    private var demoStartedAt = 0L
    private var celebrationStartedAt: Long? = null
    private var celebrationDialogShown = false
    private var uninstallLaunching = false
    private var celebrationDialog: androidx.appcompat.app.AlertDialog? = null
    private var offlineSnackbar: Snackbar? = null
    private var fireworks: FireworksView? = null
    private var celebrationFx: CelebrationFxView? = null
    private var disco: DiscoMode? = null
    private var accountPopup: PopupWindow? = null
    private var profileBitmap: Bitmap? = null
    private var celebrationToast: Toast? = null
    private var lastShownSecond = -1L
    private var volumeAdjusted = false
    private var celebrationEndVolumeMuted = false
    private var nextTickDelayMs = 1_000L
    private var lastBackgroundColors: IntArray? = null
    private var videoMisses = 0
    private var videoReloads = 0
    private var videoPreloadRequested = false
    private var videoStopped = false
    private var localPlayer: ExoPlayer? = null
    private var targetYear = 0
    private var finishedYear = 0
    private var reminderShownYear = 0
    private var pendingUninstall = false
    private var closeRequested = false
    private var stayDialog: androidx.appcompat.app.AlertDialog? = null
    private var cloudflareSnackbar: Snackbar? = null
    private val torch by lazy { Torch(this, handler) }
    private val vibrator: Vibrator? by lazy { getSystemService(Vibrator::class.java) }

    private val idLocale = Locale.forLanguageTag("id-ID")
    private val dateFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", idLocale)
    private val clockFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

    private val ticker = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed || !Prefs.hasAccount(this@MainActivity)) return
            updateCountdown()
            handler.postDelayed(this, nextTickDelayMs)
        }
    }

    // Jaga-jaga player YouTube: bila belum mulai atau halaman player hilang, putar atau muat ulang.
    // Player yang sengaja di-pause pengguna dibiarkan.
    private val videoWatchdog = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed || !videoPlaybackRequested || videoStopped) return
            if (localPlayer != null) return // File lokal tidak butuh penjaga.
            binding.videoView.evaluateJavascript("newYearPlayerState()") { raw ->
                if (isFinishing || isDestroyed || videoStopped) return@evaluateJavascript
                when (raw?.trim('"')?.toIntOrNull()) {
                    -1, 5 -> {
                        videoMisses = 0
                        playVideo()
                    }
                    null, -99 -> {
                        videoMisses++
                        if (videoMisses >= 4 && videoReloads < 3) {
                            videoMisses = 0
                            videoReloads++
                            configureVideo()
                            playVideo()
                        }
                    }
                    else -> videoMisses = 0
                }
            }
            handler.postDelayed(this, 3_000L)
        }
    }

    // Video selesai bersama efek perayaan. Dijadwalkan lewat handler supaya tetap berhenti
    // walaupun app sedang tidak di layar (ticker mati).
    private val videoAutoStop = Runnable { stopVideo() }

    private val uninstallLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            uninstallLaunching = false
            // RESULT_OK: app sedang dihapus. Selain itu pengguna menolak di layar konfirmasi.
            if (result.resultCode != RESULT_OK) showStayDialog()
        }

    private val videoPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            // Izin baca harus disimpan supaya file masih bisa dibuka setelah app ditutup.
            val read = Intent.FLAG_GRANT_READ_URI_PERMISSION
            runCatching { contentResolver.takePersistableUriPermission(uri, read) }
            val old = Prefs.videoUri(this)
            if (old.isNotBlank() && old != uri.toString()) {
                runCatching { contentResolver.releasePersistableUriPermission(Uri.parse(old), read) }
            }
            Prefs.setVideoUri(this, uri.toString())
            showLocalVideo(uri)
        }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                Snackbar.make(binding.rootLayout, "Notifikasi dimatikan; hitung mundur tetap berjalan.", Snackbar.LENGTH_LONG)
                    .show()
            } else {
                maybeOfferExactAlarmAccess()
                scheduleReminderIfAllowed()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(binding.rootLayout)

        // Efek tambahan digambar dulu, kembang api di atasnya.
        fun overlayParams() = android.widget.FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        celebrationFx = CelebrationFxView(this).also { view ->
            binding.fireworksOverlay.addView(view, overlayParams())
            view.visibility = View.GONE
        }
        fireworks = FireworksView(this).also { view ->
            binding.fireworksOverlay.addView(view, overlayParams())
            view.visibility = View.GONE
        }
        disco = DiscoMode(binding.screenLayout, handler)

        finishedYear = Prefs.finishedYear(this)
        renderYearTexts(NewYearClock.targetYear(Instant.now(), finishedYear))

        binding.ivProfile.setOnClickListener { showAccountPopup() }
        binding.ivProfile.setOnLongClickListener { showLogoutPrompt(); true }
        binding.btnMore.setOnClickListener { showOverflowMenu() }
        val videoFile = Prefs.videoUri(this)
        if (videoFile.isBlank()) configureVideo() else showLocalVideo(Uri.parse(videoFile))
        current = WeakReference(this)
        NotificationHelper.removeShortcuts(this)

        if (Prefs.hasAccount(this)) {
            renderProfile()
            maybeRequestNotificationPermission()
            beginClock()
        } else {
            showLoginPrompt()
        }
    }

    override fun onResume() {
        super.onResume()
        binding.videoView.onResume()
        // Kembali dari layar konfirmasi penghapusan: izinkan meminta lagi.
        uninstallLaunching = false
        if (pendingUninstall) requestSelfUninstall()
        if (videoPlaybackRequested && !videoStopped) {
            handler.removeCallbacks(videoWatchdog)
            handler.postDelayed(videoWatchdog, 1_500L)
        }
        if (Prefs.hasAccount(this)) {
            if (Prefs.developerMode(this)) startTicker()
            else if (serverEpochMillis == null && !syncing) beginClock()
            else {
                startTicker()
                scheduleReminderIfAllowed()
            }
        }
    }

    // Panel notifikasi dan dialog sistem hanya membuat activity di-pause, bukan di-stop,
    // jadi jam dan player tidak terganggu. Saat app benar-benar keluar layar, jam berhenti;
    // player yang sudah diputar sengaja dibiarkan jalan supaya lagu tidak putus.
    override fun onStop() {
        handler.removeCallbacks(ticker)
        handler.removeCallbacks(videoWatchdog)
        if (!videoPlaybackRequested) {
            binding.videoView.onPause()
            localPlayer?.pause()
        }
        accountPopup?.dismiss()
        torch.stop()
        vibrator?.cancel()
        super.onStop()
    }

    override fun onDestroy() {
        // Senter harus dipadamkan sebelum antrean handler dibuang.
        torch.stop()
        celebrationDialog?.dismiss()
        stayDialog?.dismiss()
        handler.removeCallbacksAndMessages(null)
        if (current?.get() === this) current = null
        releaseLocalPlayer()
        binding.videoView.apply {
            stopLoading()
            loadUrl("about:blank")
            clearHistory()
            removeAllViews()
            destroy()
        }
        super.onDestroy()
    }

    private fun showLoginPrompt() {
        val dialog = MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_star)
            .setTitle(R.string.login_title)
            .setMessage(R.string.login_message)
            .setPositiveButton(R.string.login_continue, null)
            .setNegativeButton(R.string.login_exit) { _, _ -> finishAffinity() }
            .create()
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnShowListener {
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val webClientId = getString(R.string.google_web_client_id)
                if (webClientId.startsWith("YOUR_")) {
                    MaterialAlertDialogBuilder(this)
                        .setIcon(R.drawable.ic_star)
                        .setTitle(R.string.oauth_missing_title)
                        .setMessage(R.string.oauth_missing_message)
                        .setPositiveButton(R.string.login_exit) { _, _ -> finishAffinity() }
                        .show()
                } else {
                    dialog.dismiss()
                    requestGoogleCredential(allowAllAccounts = false)
                }
            }
        }
        dialog.show()
    }

    private fun requestGoogleCredential(allowAllAccounts: Boolean) {
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(!allowAllAccounts)
            .setServerClientId(getString(R.string.google_web_client_id))
            .setAutoSelectEnabled(!allowAllAccounts)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()

        lifecycleScope.launch {
            try {
                val result = credentialManager.getCredential(
                    request = request,
                    context = this@MainActivity
                )
                val credential = result.credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    val email = googleCredential.id.trim()
                    if (email.isBlank()) {
                        showLoginError()
                        return@launch
                    }
                    val displayName = googleCredential.displayName?.takeIf { it.isNotBlank() }
                        ?: email.substringBefore('@')
                    Prefs.saveAccount(
                        this@MainActivity,
                        displayName,
                        email,
                        googleCredential.profilePictureUri?.toString()
                    )
                    renderProfile()
                    maybeRequestNotificationPermission()
                    beginClock()
                } else {
                    showLoginError()
                }
            } catch (_: NoCredentialException) {
                if (!allowAllAccounts) requestGoogleCredential(allowAllAccounts = true)
                else showLoginError()
            } catch (_: GoogleIdTokenParsingException) {
                showLoginError()
            } catch (_: GetCredentialException) {
                showLoginError()
            }
        }
    }

    private fun showLoginError() {
        if (isFinishing || isDestroyed) return
        MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_star)
            .setTitle(R.string.login_error_title)
            .setMessage(R.string.login_error_message)
            .setPositiveButton(R.string.login_retry) { _, _ -> handler.post { showLoginPrompt() } }
            .setNegativeButton(R.string.login_exit) { _, _ -> finishAffinity() }
            .setCancelable(false)
            .show()
    }

    private fun maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasPermission(this)
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            maybeOfferExactAlarmAccess()
        }
    }

    private fun maybeOfferExactAlarmAccess() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            !NotificationHelper.hasPermission(this) ||
            ReminderScheduler.canSchedule(this) ||
            exactAlarmPrompted || isFinishing || isDestroyed
        ) return
        exactAlarmPrompted = true
        MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_star)
            .setTitle(R.string.alarm_access_title)
            .setMessage(R.string.alarm_access_message)
            .setPositiveButton(R.string.alarm_access_open) { _, _ ->
                runCatching {
                    startActivity(
                        Intent(
                            android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
            }
            .setNegativeButton(R.string.alarm_access_later, null)
            .show()
    }

    private fun renderProfile() {
        val photoUrl = Prefs.accountPhoto(this)
        if (photoUrl.isBlank()) return

        Thread {
            val bitmap = runCatching {
                val connection = URL(photoUrl).openConnection().apply {
                    connectTimeout = 4_000
                    readTimeout = 4_000
                }
                connection.getInputStream().use(BitmapFactory::decodeStream)
            }.getOrNull()
            if (bitmap != null) runOnUiThread {
                if (!isDestroyed) {
                    profileBitmap = bitmap
                    binding.ivProfile.setImageDrawable(circularPhoto(bitmap))
                }
            }
        }.start()
    }

    private fun circularPhoto(bitmap: Bitmap) =
        RoundedBitmapDrawableFactory.create(resources, bitmap).apply { isCircular = true }

    /** Kartu kecil berisi foto, nama, dan email di bawah foto profil; ketuk di luarnya untuk menutup. */
    private fun showAccountPopup() {
        if (!Prefs.hasAccount(this)) return
        accountPopup?.dismiss()
        val content = PopupAccountBinding.inflate(layoutInflater)
        content.popupName.text = Prefs.accountName(this).ifBlank { Prefs.accountEmail(this) }
        content.popupEmail.text = Prefs.accountEmail(this)
        val photo = profileBitmap
        if (photo != null) content.popupPhoto.setImageDrawable(circularPhoto(photo))
        else content.popupPhoto.setImageResource(R.drawable.ic_profile)
        content.popupLogout.setOnClickListener {
            accountPopup?.dismiss()
            showLogoutPrompt()
        }
        accountPopup = PopupWindow(
            content.root,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setOnDismissListener { accountPopup = null }
            showAsDropDown(binding.ivProfile)
        }
    }

    private fun showLogoutPrompt() {
        MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_logout)
            .setTitle(R.string.logout_title)
            .setMessage(R.string.logout_message)
            .setPositiveButton(R.string.logout_confirm) { _, _ ->
                ReminderScheduler.cancel(this)
                lifecycleScope.launch {
                    runCatching {
                        credentialManager.clearCredentialState(ClearCredentialStateRequest())
                    }
                }
                Prefs.clearAccount(this)
                finishAffinity()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showOverflowMenu() {
        val popup = androidx.appcompat.widget.PopupMenu(this, binding.btnMore)
        popup.menu.add(Menu.NONE, MENU_ABOUT, 0, R.string.menu_about)
            .setIcon(R.drawable.ic_info)
        popup.menu.add(Menu.NONE, MENU_VIDEO, 0, R.string.menu_video)
            .setIcon(R.drawable.ic_video)
        if (Prefs.isDeveloper(this)) {
            popup.menu.add(Menu.NONE, MENU_DEV, 1, R.string.menu_dev).apply {
                isCheckable = true
                isChecked = Prefs.developerMode(this@MainActivity)
                setIcon(R.drawable.ic_code)
            }
            if (Prefs.developerMode(this)) {
                popup.menu.add(Menu.NONE, MENU_DEMO, 2, R.string.menu_demo)
                    .setIcon(R.drawable.ic_celebration)
                popup.menu.add(Menu.NONE, MENU_RESET, 3, R.string.menu_reset)
                    .setIcon(R.drawable.ic_restart)
            }
        }
        runCatching {
            androidx.appcompat.widget.PopupMenu::class.java
                .getDeclaredMethod("setForceShowIcon", Boolean::class.javaPrimitiveType)
                .apply { isAccessible = true }
                .invoke(popup, true)
        }
        popup.setOnMenuItemClickListener(::onPopupItemSelected)
        popup.show()
    }

    private fun onPopupItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        MENU_ABOUT -> {
            startActivity(Intent(this, AboutActivity::class.java))
            true
        }
        MENU_VIDEO -> {
            videoPicker.launch(arrayOf("video/*"))
            true
        }
        MENU_DEV -> {
            val enabled = !Prefs.developerMode(this)
            Prefs.setDeveloperMode(this, enabled)
            if (enabled) ReminderScheduler.cancel(this)
            finishedYear = Prefs.finishedYear(this)
            developerDemo = false
            resetCycle()
            showToast(if (enabled) R.string.dev_enabled else R.string.dev_disabled)
            if (enabled) startTicker() else beginClock()
            true
        }
        MENU_DEMO -> {
            resetCycle()
            developerDemo = true
            demoStartedAt = SystemClock.elapsedRealtime()
            uninstallLaunching = false
            startTicker() // Tick pertama memulai perayaan.
            true
        }
        MENU_RESET -> {
            developerDemo = false
            finishedYear = 0
            Prefs.setFinishedYear(this, 0)
            resetCycle()
            startTicker()
            true
        }
        else -> false
    }

    private fun beginClock() {
        if (Prefs.developerMode(this)) {
            clearOfflineNotice()
            startTicker()
            return
        }
        if (syncing) return
        syncing = true
        lifecycleScope.launch {
            val serverTime = withContext(Dispatchers.IO) { ServerTime.fetch() }
            syncing = false
            if (isFinishing || isDestroyed) return@launch
            if (serverTime == null) {
                showOfflineNotice()
            } else {
                serverEpochMillis = serverTime.epochMillis
                serverSyncElapsedMillis = serverTime.elapsedMillis
                clearOfflineNotice()
                maybeOfferExactAlarmAccess()
                scheduleReminderIfAllowed()
                startTicker()
            }
        }
    }

    private fun scheduleReminderIfAllowed() {
        if (Prefs.developerMode(this)) return
        val base = serverEpochMillis ?: return
        val serverNow = base + (SystemClock.elapsedRealtime() - serverSyncElapsedMillis)
        ReminderScheduler.scheduleFromServerTime(this, serverNow)
    }

    private fun showOfflineNotice() {
        if (offlineSnackbar != null || isFinishing || isDestroyed) return
        offlineSnackbar = Snackbar.make(
            binding.rootLayout,
            R.string.offline_message,
            Snackbar.LENGTH_INDEFINITE
        ).setAction(R.string.offline_exit) { finishAffinity() }.also { it.show() }
    }

    private fun clearOfflineNotice() {
        offlineSnackbar?.dismiss()
        offlineSnackbar = null
    }

    private fun startTicker() {
        handler.removeCallbacks(ticker)
        ticker.run()
    }

    private fun currentTime(): Instant {
        if (Prefs.developerMode(this)) return Instant.now()
        val base = serverEpochMillis ?: return Instant.now()
        return Instant.ofEpochMilli(base + (SystemClock.elapsedRealtime() - serverSyncElapsedMillis))
    }

    private fun updateCountdown() {
        if (!::binding.isInitialized || isDestroyed) return
        val now = currentTime()
        val year = NewYearClock.targetYear(now, finishedYear)
        if (year != targetYear) {
            // Tahun yang dituju berganti (tick pertama, 2 Januari, atau tombol "Oke").
            val firstTick = targetYear == 0
            targetYear = year
            if (!firstTick) {
                resetCycle()
                scheduleReminderIfAllowed()
            }
            renderYearTexts(year)
        }
        val remainingMillis = if (developerDemo) {
            -(SystemClock.elapsedRealtime() - demoStartedAt)
        } else {
            NewYearClock.startOf(targetYear).toEpochMilli() - now.toEpochMilli()
        }
        val afterMidnight = remainingMillis <= 0L
        // Umur perayaan = waktu sejak 00:00:00 (di mode demo: sejak demo dimulai).
        val celebrationAge = -remainingMillis
        // Sebelum 00:00:00 menghitung mundur; sesudahnya terus menghitung maju.
        val shownSeconds = if (afterMidnight) {
            celebrationAge / 1_000L
        } else {
            ceil(remainingMillis / 1_000.0).toLong()
        }
        val celebrating = afterMidnight && celebrationAge < CELEBRATION_MILLIS

        // Layar ditahan menyala sepanjang 31 Desember sampai perayaan selesai; video dan efek
        // dipicu jam di layar, jadi tidak boleh ikut tidur.
        binding.root.keepScreenOn =
            remainingMillis <= KEEP_SCREEN_ON_BEFORE_MILLIS && remainingMillis > -KEEP_SCREEN_ON_AFTER_MILLIS

        val dateNow = now.atZone(ZoneId.systemDefault())
        binding.tvClock.setTextIfChanged(clockFormatter.format(dateNow))
        binding.tvCurrentDate.setTextIfChanged(dateFormatter.format(dateNow))
        binding.tvFooter.setTextIfChanged(getString(R.string.footer_format, dateNow.year))

        val days = shownSeconds / 86_400
        val hours = (shownSeconds % 86_400) / 3_600
        val minutes = (shownSeconds % 3_600) / 60
        val seconds = shownSeconds % 60
        binding.tvDays.setTextIfChanged(String.format(Locale.getDefault(), "%03d", days))
        binding.tvHours.setTextIfChanged(String.format(Locale.getDefault(), "%02d", hours))
        binding.tvMinutes.setTextIfChanged(String.format(Locale.getDefault(), "%02d", minutes))
        binding.tvSeconds.setTextIfChanged(String.format(Locale.getDefault(), "%02d", seconds))

        if (shownSeconds != lastShownSecond) {
            lastShownSecond = shownSeconds
            if (celebrating) pulse(binding.tileSeconds, 1.12f)
        }

        if (celebrating && celebrationStartedAt == null) {
            celebrationStartedAt = SystemClock.elapsedRealtime() - celebrationAge
            onNewYear(celebrationAge)
        }
        val greeting = if (afterMidnight) R.string.celebration_title else R.string.greeting_default
        val label = if (afterMidnight) R.string.countdown_label_after else R.string.countdown_label
        binding.tvGreeting.setTextIfChanged(getString(greeting, targetYear))
        binding.tvCountdownLabel.setTextIfChanged(getString(label, targetYear))
        binding.tvStatus.visibility = if (celebrating) View.VISIBLE else View.GONE
        if (celebrating) binding.tvStatus.setTextIfChanged(celebrationLine(celebrationAge / 500L))
        if (afterMidnight && !celebrating) finishCelebration()

        updateBackground(remainingMillis, celebrating, celebrationAge)
        if (!developerDemo && remainingMillis in 1..120_000L && reminderShownYear != targetYear) {
            reminderShownYear = targetYear
            if (!Prefs.reminderSent(this, targetYear)) {
                if (NotificationHelper.hasPermission(this)) NotificationHelper.showReminder(this, targetYear)
                if (!Prefs.developerMode(this)) Prefs.markReminderSent(this, targetYear)
            }
        }

        // 23:58:58: volume media dinaikkan (bila lebih rendah) atau diturunkan (bila lebih tinggi) ke 75%.
        if (!developerDemo && !volumeAdjusted && remainingMillis <= 62_000L && remainingMillis > -CELEBRATION_MILLIS) {
            volumeAdjusted = true
            setMediaVolumePercent(MEDIA_VOLUME_PERCENT)
        }

        // 23:57:40: player mengunduh video dari awal tanpa bersuara.
        if (!developerDemo && !videoPreloadRequested && remainingMillis in 61_001L..PRELOAD_BEFORE_MILLIS) {
            videoPreloadRequested = true
            preloadVideo()
        }

        // 23:58:59: putar. Video berhenti sendiri di 00:00:30, bersama efek dan popup hapus.
        if (!developerDemo && !videoPlaybackRequested &&
            remainingMillis <= 61_000L && remainingMillis > -CELEBRATION_MILLIS
        ) {
            videoPlaybackRequested = true
            videoStopped = false
            setMediaVolumePercent(MEDIA_VOLUME_PERCENT)
            playVideo()
            handler.removeCallbacks(videoWatchdog)
            handler.postDelayed(videoWatchdog, 3_000L)
            handler.removeCallbacks(videoAutoStop)
            handler.postDelayed(videoAutoStop, remainingMillis + CELEBRATION_MILLIS)
        }

        // Tick berikutnya jatuh tepat di pergantian detik; rapat di 3 detik terakhir dan saat perayaan.
        val countdownDelay = when {
            celebrating -> 100L
            !afterMidnight && remainingMillis <= 3_000L -> 50L
            afterMidnight -> 1_000L - (celebrationAge % 1_000L) + 5L
            else -> (remainingMillis % 1_000L).let { if (it == 0L) 1_000L else it } + 5L
        }
        // Jam di atas hitung mundur juga berganti tepat pada detiknya.
        nextTickDelayMs = minOf(countdownDelay, 1_000L - now.toEpochMilli() % 1_000L + 5L)
    }

    private fun renderYearTexts(year: Int) {
        binding.tvGreeting.text = getString(R.string.greeting_default, year)
        binding.tvCountdownLabel.text = getString(R.string.countdown_label, year)
        binding.tvVideoCaption.text = getString(R.string.video_caption, year - 1)
    }

    /** Detik ke-30 dan seterusnya: video berhenti, lalu popup hapus muncul. */
    private fun finishCelebration() {
        // Volume hanya dibisukan bila perayaannya benar-benar berjalan, bukan tiap buka app 1 Januari.
        if (!developerDemo && celebrationStartedAt != null) muteMediaVolumeAtCelebrationEnd()
        stopVideo()
        if (closeRequested) {
            finishAffinity()
            return
        }
        // Popup juga muncul lagi bila app ditutup paksa setelah perayaan tanpa sempat memilih.
        val witnessed = celebrationStartedAt != null ||
            (!developerDemo && Prefs.celebratedYear(this) == targetYear)
        if (witnessed) showCelebrationEndDialog()
    }

    /** Kembalikan semua status satu siklus tahun baru: efek, dialog, video, dan volume. */
    private fun resetCycle() {
        stopCelebrationEffects()
        celebrationDialog?.dismiss()
        celebrationDialog = null
        stayDialog?.dismiss()
        stayDialog = null
        stopVideo()
        handler.removeCallbacks(videoAutoStop)
        videoPlaybackRequested = false
        videoPreloadRequested = false
        videoStopped = false
        volumeAdjusted = false
        celebrationEndVolumeMuted = false
        celebrationStartedAt = null
        celebrationDialogShown = false
        pendingUninstall = false
        closeRequested = false
        reminderShownYear = 0
        NotificationHelper.removeShortcuts(this)
    }

    /** Tombol "Oke" pada "Kamu yakin?": app tetap terpasang dan menghitung mundur tahun depan. */
    private fun startNextYear() {
        val now = currentTime()
        val year = NewYearClock.targetYear(now, finishedYear)
        if (developerDemo) {
            developerDemo = false
            resetCycle()
        } else if (!now.isBefore(NewYearClock.startOf(year))) {
            finishedYear = year
            Prefs.setFinishedYear(this, year)
        }
        startTicker()
    }

    private fun celebrationLine(second: Long): String = when ((second / 3L) % 4L) {
        0L -> "Happy New Year! Semoga tahun ini penuh hal baik."
        1L -> "Sugeng warsa enggal! Mugi tansah pinaringan kabegjan."
        2L -> "كل عام وأنتم بخير — Selamat Tahun Baru!"
        else -> "Selamat Tahun Baru! A new year, a fresh beginning."
    }

    private fun updateBackground(remainingMillis: Long, celebrating: Boolean, celebrationAge: Long) {
        val colors = when {
            celebrating -> {
                // Gradien berputar warna: satu putaran tiap 6 detik, lebih cepat saat mode disko.
                val degreesPerSecond = if (disco?.isActive == true) 150f else 60f
                val phase = celebrationAge / 1_000f * degreesPerSecond
                intArrayOf(
                    hsv(phase, 0.85f, 0.38f),
                    hsv(phase + 70f, 0.8f, 0.62f),
                    hsv(phase + 170f, 0.75f, 0.34f)
                )
            }
            remainingMillis in 1L..250L -> intArrayOf(Color.BLACK, Color.rgb(12, 12, 20))
            remainingMillis in 1L..1_000L -> intArrayOf(Color.rgb(16, 115, 63), Color.rgb(43, 175, 91))
            remainingMillis in 1L..2_000L -> intArrayOf(Color.rgb(166, 113, 17), Color.rgb(235, 179, 48))
            remainingMillis in 1L..120_000L ->
                intArrayOf(Color.rgb(48, 12, 30), Color.rgb(120, 28, 52), Color.rgb(200, 62, 70))
            remainingMillis <= 0L -> themeGradient(1.0f)
            else -> themeGradient(0.7f)
        }
        if (lastBackgroundColors?.contentEquals(colors) == true) return
        lastBackgroundColors = colors
        binding.rootLayout.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors)
    }

    /** Gradien dari warna tema, sehingga selaras dengan Dynamic Colors maupun palet cadangan. */
    private fun themeGradient(strength: Float): IntArray {
        val root = binding.rootLayout
        val surface = MaterialColors.getColor(root, com.google.android.material.R.attr.colorSurface)
        val primary = MaterialColors.getColor(root, com.google.android.material.R.attr.colorPrimaryContainer)
        val tertiary = MaterialColors.getColor(root, com.google.android.material.R.attr.colorTertiaryContainer)
        return intArrayOf(
            surface,
            ColorUtils.blendARGB(surface, primary, 0.55f * strength),
            ColorUtils.blendARGB(surface, tertiary, 0.5f * strength)
        )
    }

    private fun hsv(hue: Float, saturation: Float, value: Float): Int =
        Color.HSVToColor(floatArrayOf(((hue % 360f) + 360f) % 360f, saturation, value))

    private fun TextView.setTextIfChanged(value: CharSequence) {
        if (text.toString() != value.toString()) text = value
    }

    private fun pulse(view: View, scale: Float) {
        view.animate().cancel()
        view.scaleX = 1f
        view.scaleY = 1f
        view.animate().scaleX(scale).scaleY(scale).setDuration(110L).withEndAction {
            view.animate().scaleX(1f).scaleY(1f).setDuration(190L)
                .setInterpolator(OvershootInterpolator()).start()
        }.start()
    }

    private fun onNewYear(ageMillis: Long) {
        stopCelebrationEffects()
        if (!developerDemo && !Prefs.developerMode(this)) Prefs.setCelebratedYear(this, targetYear)
        celebrationBurst()
        fireworks?.start(ageMillis)
        scheduleCelebrationStart(400L, ageMillis) { age ->
            celebrationFx?.start(age, targetYear)
        }
        scheduleCelebrationStart(900L, ageMillis) { age ->
            torch.blink(TORCH_MILLIS - age)
        }
        scheduleCelebrationStart(1_500L, ageMillis) { age ->
            vibrateCelebration(age)
        }
        scheduleCelebrationScript(ageMillis)
    }

    private fun currentCelebrationAge(): Long =
        (SystemClock.elapsedRealtime() - (celebrationStartedAt ?: SystemClock.elapsedRealtime()))
            .coerceAtLeast(0L)

    private fun greetingToasts(year: Int) = listOf(
        "🎆 SELAMAT TAHUN BARU $year!",
        "🥳 Yeayy, $year resmi dimulai!",
        "🎉 Semoga tahun ini lebih baik dari kemarin",
        "✨ Bismillah, semoga lancar semuanya",
        "💫 Sugeng warsa enggal!"
    )

    /** Kilatan putih dan guncangan layar tepat saat tahun berganti. */
    private fun celebrationBurst() {
        binding.flashOverlay.apply {
            animate().cancel()
            visibility = View.VISIBLE
            alpha = 0.9f
            animate().alpha(0f).setDuration(900L).withEndAction { visibility = View.GONE }.start()
        }
        val amplitude = 14f * resources.displayMetrics.density
        ObjectAnimator.ofFloat(
            binding.screenLayout, View.TRANSLATION_X,
            0f, amplitude, -amplitude, amplitude * 0.7f, -amplitude * 0.7f, amplitude * 0.4f, -amplitude * 0.4f, 0f
        ).setDuration(700L).start()
        listOf(binding.tileDays, binding.tileHours, binding.tileMinutes, binding.tileSeconds)
            .forEach { pulse(it, 1.2f) }
    }

    /** Getaran panjang berulang dengan jeda singkat, sampai detik ke-8. */
    private fun vibrateCelebration(ageMillis: Long) {
        val left = VIBRATE_MILLIS - ageMillis
        val device = vibrator ?: return
        if (left <= 0L || !device.hasVibrator()) return
        // Pola gelombang bergantian diam/getar, diawali jeda nol.
        val timings = mutableListOf(0L)
        var total = 0L
        var vibrating = true
        while (total < left) {
            val step = minOf(if (vibrating) VIBRATE_ON_MILLIS else VIBRATE_OFF_MILLIS, left - total)
            timings += step
            total += step
            vibrating = !vibrating
        }
        runCatching { device.vibrate(VibrationEffect.createWaveform(timings.toLongArray(), -1)) }
    }

    private val celebrationJobs = mutableListOf<Runnable>()

    /** Jalankan [action] pada [atMillis] setelah 00:00:00; yang sudah lewat lebih dari 1 detik dilewati. */
    private fun schedule(atMillis: Long, ageMillis: Long, action: () -> Unit) {
        val delay = atMillis - ageMillis
        if (delay < -1_000L) return
        val job = Runnable { if (!isFinishing && !isDestroyed) action() }
        celebrationJobs += job
        handler.postDelayed(job, delay.coerceAtLeast(0L))
    }

    /** Jadwalkan efek tertunda; jika waktunya sudah lewat, jalankan sekarang dengan umur aktual. */
    private fun scheduleCelebrationStart(
        atMillis: Long,
        ageMillis: Long,
        action: (Long) -> Unit
    ) {
        val delay = atMillis - ageMillis
        val job = Runnable {
            if (!isFinishing && !isDestroyed) action(currentCelebrationAge())
        }
        if (delay <= 0L) {
            job.run()
        } else {
            celebrationJobs += job
            handler.postDelayed(job, delay)
        }
    }

    private fun scheduleCelebrationScript(ageMillis: Long) {
        scheduleCelebrationStart(2_200L, ageMillis) { disco?.start() }

        // Hentikan lapisan secara bertahap agar satu frame tidak menanggung semua transisi.
        schedule(28_500L, ageMillis) { fireworks?.stop() }
        schedule(29_000L, ageMillis) { celebrationFx?.stop() }
        schedule(29_500L, ageMillis) { disco?.stop() }
        schedule(CELEBRATION_MILLIS, ageMillis) { stopCelebrationEffects() }

        // Ucapan lewat toast, tersebar sepanjang perayaan.
        greetingToasts(targetYear).zip(GREETING_TOAST_TIMES).forEach { (message, at) ->
            schedule(at, ageMillis) { showCelebrationToast(message) }
        }
        // "Cloudflare Error 520" pura-pura: 8 snackbar dibagi rata sampai detik ke-30.
        val slot = CELEBRATION_MILLIS / CLOUDFLARE_ERRORS
        repeat(CLOUDFLARE_ERRORS) { index ->
            schedule(index * slot, ageMillis) { showFakeCloudflareError(index + 1, (slot - 250L).toInt()) }
        }
        sendCelebrationMessages(ageMillis)
        schedule(CELEBRATION_MILLIS, ageMillis) {
            stopCelebrationEffects()
            if (!developerDemo) muteMediaVolumeAtCelebrationEnd()
            NotificationHelper.removeShortcuts(this)
            if (closeRequested) finishAffinity()
        }
    }

    private fun showCelebrationToast(message: String) {
        // Toast muncul di atas aplikasi lain, jadi hanya ditampilkan saat app ada di layar.
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        celebrationToast?.cancel()
        celebrationToast = Toast.makeText(this, message, Toast.LENGTH_SHORT).also { it.show() }
    }

    /** Snackbar "error" bohongan; tombol "Coba lagi" membuka rahasianya, juga lewat snackbar. */
    private fun showFakeCloudflareError(attempt: Int, durationMillis: Int) {
        val root = binding.rootLayout
        val onError = MaterialColors.getColor(root, com.google.android.material.R.attr.colorOnErrorContainer)
        val message = getString(R.string.cloudflare_error, attempt, CLOUDFLARE_ERRORS)
        cloudflareSnackbar = Snackbar.make(root, message, Snackbar.LENGTH_INDEFINITE)
            .setDuration(durationMillis)
            .setBackgroundTint(MaterialColors.getColor(root, com.google.android.material.R.attr.colorErrorContainer))
            .setTextColor(onError)
            .setActionTextColor(onError)
            .setAction(R.string.cloudflare_retry) {
                Snackbar.make(root, R.string.cloudflare_joke, Snackbar.LENGTH_SHORT).show()
            }
            .also { it.show() }
    }

    /** Hentikan semua efek dan aksi terjadwal, lalu kembalikan tampilan semula. */
    private fun stopCelebrationEffects() {
        celebrationJobs.forEach(handler::removeCallbacks)
        celebrationJobs.clear()
        celebrationToast?.cancel()
        cloudflareSnackbar?.dismiss()
        cloudflareSnackbar = null
        disco?.stop()
        celebrationFx?.stop()
        fireworks?.stop()
        torch.stop()
        vibrator?.cancel()
    }

    private fun sendCelebrationMessages(ageMillis: Long) {
        if (!NotificationHelper.hasPermission(this)) return
        val name = Prefs.accountName(this).ifBlank { Prefs.accountEmail(this).substringBefore('@') }
        val year = targetYear
        val interval = CELEBRATION_MILLIS / Notices.COUNT
        repeat(Notices.COUNT) { index ->
            schedule(index * interval, ageMillis) {
                val state = Notices.State(index, name, year, System.currentTimeMillis())
                NotificationHelper.showCelebration(this, state, fresh = true)
            }
        }
    }

    private fun showCelebrationEndDialog() {
        if (celebrationDialogShown || isFinishing || isDestroyed) return
        celebrationDialogShown = true
        var answered = false
        val dialog = MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_star)
            .setTitle(R.string.celebration_done_title)
            .setMessage(getString(R.string.celebration_done_message, 5))
            .setPositiveButton(getString(R.string.close_now, 5), null)
            .setNegativeButton(R.string.cancel_uninstall) { _, _ ->
                answered = true
                showStayDialog()
            }
            .create()
        // Dialog tidak bisa ditutup dari luar: ketuk di luar dan tombol Kembali diabaikan.
        // "Batalkan" menanyakan "Kamu yakin?"; "Hapus(X)" atau habisnya hitung mundur 5 detik
        // meminta penghapusan.
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnDismissListener { if (celebrationDialog === dialog) celebrationDialog = null }
        dialog.setOnShowListener {
            val button = dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
            fun delete() {
                if (answered) return
                answered = true
                dialog.dismiss()
                requestSelfUninstall()
            }
            button.setOnClickListener { delete() }
            val closeAt = SystemClock.elapsedRealtime() + 5_000L
            val countdown = object : Runnable {
                override fun run() {
                    if (answered || !dialog.isShowing || isDestroyed) return
                    val secondsLeft = ((closeAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L) + 999L) / 1_000L
                    button.text = getString(R.string.close_now, secondsLeft)
                    dialog.setMessage(getString(R.string.celebration_done_message, secondsLeft))
                    if (secondsLeft == 0L) delete() else handler.postDelayed(this, 250L)
                }
            }
            handler.post(countdown)
        }
        celebrationDialog = dialog
        dialog.show()
    }

    /** Tombol "Tutup proses": tunggu perayaan selesai, atau tutup sekarang bila sudah lewat. */
    private fun onCloseRequested() {
        val celebrating = celebrationStartedAt != null && currentCelebrationAge() < CELEBRATION_MILLIS
        if (celebrating) closeRequested = true else finishAffinity()
    }

    /** Muncul bila pengguna menolak menghapus app, lewat "Batalkan" atau di layar konfirmasi Android. */
    private fun showStayDialog() {
        if (isFinishing || isDestroyed || stayDialog?.isShowing == true) return
        celebrationDialogShown = true
        celebrationDialog?.dismiss()
        val dialog = MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_help)
            .setTitle(R.string.stay_title)
            .setMessage(R.string.stay_message)
            .setPositiveButton(R.string.stay_confirm) { _, _ -> startNextYear() }
            .setNegativeButton(R.string.stay_delete) { _, _ -> requestSelfUninstall() }
            .create()
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnDismissListener { if (stayDialog === dialog) stayDialog = null }
        stayDialog = dialog
        dialog.show()
    }

    /** Bisukan media tepat saat rangkaian perayaan 30 detik selesai. */
    private fun muteMediaVolumeAtCelebrationEnd() {
        if (celebrationEndVolumeMuted) return
        celebrationEndVolumeMuted = true
        setMediaVolumePercent(0)
    }

    /** Samakan volume media perangkat ke [percent]% dari maksimum, ke atas maupun ke bawah. */
    private fun setMediaVolumePercent(percent: Int) {
        val audio = getSystemService(AudioManager::class.java) ?: return
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = (max * percent / 100f).roundToInt().coerceIn(0, max)
        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI) }
    }

    private fun requestSelfUninstall() {
        if (uninstallLaunching || isFinishing || isDestroyed) return
        // Layar konfirmasi tidak boleh dibuka dari latar belakang; tunggu sampai app tampil lagi.
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            pendingUninstall = true
            return
        }
        pendingUninstall = false
        uninstallLaunching = true
        val target = Uri.parse("package:$packageName")
        // Coba ACTION_UNINSTALL_PACKAGE dulu; sebagian ROM hanya menangani ACTION_DELETE.
        val launched = listOf(Intent.ACTION_UNINSTALL_PACKAGE, Intent.ACTION_DELETE).any { action ->
            runCatching {
                uninstallLauncher.launch(Intent(action, target).putExtra(Intent.EXTRA_RETURN_RESULT, true))
            }.isSuccess
        }
        if (!launched) {
            uninstallLaunching = false
            Toast.makeText(this, R.string.uninstall_unavailable, Toast.LENGTH_LONG).show()
            finishAffinity()
        }
    }

    private fun configureVideo() {
        binding.videoView.settings.javaScriptEnabled = true
        binding.videoView.settings.domStorageEnabled = true
        binding.videoView.settings.mediaPlaybackRequiresUserGesture = false
        binding.videoView.webChromeClient = WebChromeClient()
        binding.videoView.webViewClient = object : WebViewClient() {
            // Tautan di dalam player (logo atau "Buka di YouTube") dibuka di aplikasi luar,
            // supaya halaman player tidak tertimpa dan video tidak hilang.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                    .onFailure { showToast(R.string.open_link_failed) }
                return true
            }
        }
        val videoId = youtubeVideoId()
        val html = """
            <!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1">
            <style>html,body,#player{margin:0;width:100%;height:100%;background:#100d15;overflow:hidden}
            #fallback{display:none;align-items:center;justify-content:center;height:100%;padding:16px;box-sizing:border-box;text-align:center;font:600 15px sans-serif}
            #fallback a{color:#bfb2ff}</style></head>
            <body><div id="player"></div><div id="fallback"><a href="https://youtu.be/$videoId">${getString(R.string.video_open_youtube)}</a></div><script>
            var player,preloading=false,START=$VIDEO_START_SECONDS;
            function onYouTubeIframeAPIReady(){player=new YT.Player('player',{width:'100%',height:'100%',videoId:'$videoId',playerVars:{autoplay:0,controls:1,playsinline:1,rel:0,start:START},events:{onReady:function(){window.newYearPlayerReady=true;},onStateChange:function(e){if(preloading&&e.data==1){preloading=false;player.pauseVideo();player.seekTo(START,true);player.unMute();}},onError:function(e){if(e.data==2||e.data==100||e.data==101||e.data==150){document.getElementById('player').style.display='none';document.getElementById('fallback').style.display='flex';}}}});}
            function preloadNewYearVideo(){if(!player||!window.newYearPlayerReady)return false;var s=player.getPlayerState();if(s!=1&&s!=3){preloading=true;player.mute();player.loadVideoById({videoId:'$videoId',startSeconds:START});}return true;}
            function playNewYearVideo(){if(!player||!window.newYearPlayerReady)return false;preloading=false;player.unMute();if(player.getPlayerState()!=1)player.seekTo(START,true);player.playVideo();return true;}
            function stopNewYearVideo(){preloading=false;if(player&&window.newYearPlayerReady)player.pauseVideo();return true;}
            function newYearPlayerState(){return(player&&window.newYearPlayerReady)?player.getPlayerState():-99;}
            </script><script src="https://www.youtube.com/iframe_api"></script></body></html>
        """.trimIndent()
        binding.videoView.loadDataWithBaseURL("https://www.youtube-nocookie.com", html, "text/html", "UTF-8", null)
    }

    /** Ambil ID video dari R.string.youtube_url (youtu.be/ID atau youtube.com/watch?v=ID). */
    private fun youtubeVideoId(): String {
        val uri = Uri.parse(getString(R.string.youtube_url).trim())
        val candidate = uri.getQueryParameter("v") ?: uri.lastPathSegment.orEmpty()
        return candidate.takeIf { Regex("[A-Za-z0-9_-]{6,20}").matches(it) }.orEmpty()
    }

    private fun showLocalVideo(uri: Uri) {
        releaseLocalPlayer()
        handler.removeCallbacks(videoWatchdog)
        binding.videoView.loadUrl("about:blank")
        binding.videoView.visibility = View.GONE
        binding.localVideoView.visibility = View.VISIBLE
        val player = ExoPlayer.Builder(this).build()
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // File dihapus, izinnya hilang, atau formatnya tidak didukung.
                handler.post { if (localPlayer === player) fallBackToYouTube() }
            }
        })
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        binding.localVideoView.player = player
        localPlayer = player
        if (videoPlaybackRequested && !videoStopped) playVideo()
    }

    private fun fallBackToYouTube() {
        releaseLocalPlayer()
        binding.localVideoView.visibility = View.GONE
        binding.videoView.visibility = View.VISIBLE
        showToast(R.string.video_file_failed)
        configureVideo()
        if (videoPlaybackRequested && !videoStopped) {
            playVideo()
            handler.postDelayed(videoWatchdog, 3_000L)
        }
    }

    private fun releaseLocalPlayer() {
        binding.localVideoView.player = null
        localPlayer?.release()
        localPlayer = null
    }

    /** Unduh video dari awal lebih dulu supaya pukul 23:58:59 langsung main. */
    private fun preloadVideo() {
        if (localPlayer != null) return // File lokal sudah disiapkan sejak dipilih.
        binding.videoView.evaluateJavascript("preloadNewYearVideo()") { result ->
            if (result != "true" && !isDestroyed) {
                handler.postDelayed({
                    if (!isDestroyed && videoPreloadRequested && !videoPlaybackRequested) preloadVideo()
                }, 1_000L)
            }
        }
    }

    private fun stopVideo() {
        if (videoStopped || !videoPlaybackRequested) return
        videoStopped = true
        handler.removeCallbacks(videoWatchdog)
        val player = localPlayer
        if (player != null) player.pause()
        else binding.videoView.evaluateJavascript("stopNewYearVideo()", null)
    }

    private fun playVideo() {
        if (videoStopped) return
        localPlayer?.let { player ->
            player.seekTo(0L)
            player.play()
            return
        }
        binding.videoView.evaluateJavascript("playNewYearVideo()") { result ->
            if (result != "true" && !isDestroyed && videoPlaybackRequested) {
                handler.postDelayed({ if (!isDestroyed) playVideo() }, 1_000L)
            }
        }
    }

    companion object {
        private var current: WeakReference<MainActivity>? = null

        fun requestClose() {
            current?.get()?.onCloseRequested()
        }

        private const val MENU_ABOUT = 100
        private const val MENU_DEV = 101
        private const val MENU_DEMO = 102
        private const val MENU_RESET = 103
        private const val MENU_VIDEO = 104
        private const val VIDEO_START_SECONDS = 0
        private const val PRELOAD_BEFORE_MILLIS = 140_000L
        private const val KEEP_SCREEN_ON_BEFORE_MILLIS = 86_400_000L
        private const val KEEP_SCREEN_ON_AFTER_MILLIS = 90_000L
        private const val MEDIA_VOLUME_PERCENT = 75
        private const val TORCH_MILLIS = 7_000L
        private const val VIBRATE_MILLIS = 8_000L
        private const val VIBRATE_ON_MILLIS = 700L
        private const val VIBRATE_OFF_MILLIS = 100L
        private const val CLOUDFLARE_ERRORS = 8
        private val GREETING_TOAST_TIMES = listOf(400L, 7_000L, 14_000L, 21_000L, 27_500L)
    }
}
