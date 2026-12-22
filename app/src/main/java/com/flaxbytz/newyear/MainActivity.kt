package com.flaxbytz.newyear

import android.Manifest
import android.animation.ObjectAnimator
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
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
import android.view.animation.OvershootInterpolator
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.lifecycleScope
import com.flaxbytz.newyear.databinding.ActivityMainBinding
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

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
    private var offlineExitRunnable: Runnable? = null
    private var fireworks: FireworksView? = null
    private var celebrationToast: Toast? = null
    private var lastShownSecond = -1L
    private var volumeAdjusted = false
    private var nextTickDelayMs = 1_000L
    private var lastBackgroundColors: IntArray? = null
    private var videoMisses = 0
    private var videoReloads = 0

    private val idLocale = Locale("id", "ID")
    private val dateFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", idLocale)
    private val targetTime: Instant = LocalDate.of(2027, 1, 1)
        .atStartOfDay(ZoneId.systemDefault()).toInstant()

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
            if (isFinishing || isDestroyed || !videoPlaybackRequested) return
            binding.videoView.evaluateJavascript("newYearPlayerState()") { raw ->
                if (isFinishing || isDestroyed) return@evaluateJavascript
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

    private val cameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) flashForMoment() else showToast(R.string.camera_permission_message)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(binding.rootLayout)

        fireworks = FireworksView(this).also { view ->
            binding.fireworksOverlay.addView(
                view,
                android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            view.visibility = View.GONE
        }

        binding.ivProfile.setOnClickListener { showAccountPopup() }
        binding.tvProfileName.setOnClickListener { showAccountPopup() }
        binding.tvProfileEmail.setOnClickListener { showAccountPopup() }
        binding.ivProfile.setOnLongClickListener { showLogoutPrompt(); true }
        binding.tvProfileName.setOnLongClickListener { showLogoutPrompt(); true }
        binding.btnMore.setOnClickListener { showOverflowMenu() }
        configureVideo()

        if (handleSpecialIntent(intent)) return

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
        // Kembali dari layar konfirmasi penghapusan (dibatalkan): izinkan meminta lagi.
        uninstallLaunching = false
        if (videoPlaybackRequested) {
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
        if (!videoPlaybackRequested) binding.videoView.onPause()
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        binding.videoView.apply {
            stopLoading()
            loadUrl("about:blank")
            clearHistory()
            removeAllViews()
            destroy()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSpecialIntent(intent)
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
        val name = Prefs.accountName(this).ifBlank { Prefs.accountEmail(this) }
        binding.tvProfileName.text = name
        binding.tvProfileEmail.text = Prefs.accountEmail(this)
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
                    binding.ivProfile.setImageDrawable(
                        RoundedBitmapDrawableFactory.create(resources, bitmap).apply { isCircular = true }
                    )
                }
            }
        }.start()
    }

    private fun showAccountPopup() {
        if (!Prefs.hasAccount(this)) return
        val name = Prefs.accountName(this).ifBlank { Prefs.accountEmail(this) }
        MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_profile)
            .setTitle(name)
            .setMessage(Prefs.accountEmail(this))
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun showLogoutPrompt() {
        MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_star)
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
            .setIcon(R.drawable.ic_star)
        if (Prefs.isDeveloper(this)) {
            popup.menu.add(Menu.NONE, MENU_DEV, 1, R.string.menu_dev).apply {
                isCheckable = true
                isChecked = Prefs.developerMode(this@MainActivity)
                setIcon(R.drawable.ic_star)
            }
            if (Prefs.developerMode(this)) {
                popup.menu.add(Menu.NONE, MENU_DEMO, 2, R.string.menu_demo)
                    .setIcon(R.drawable.ic_star)
                popup.menu.add(Menu.NONE, MENU_RESET, 3, R.string.menu_reset)
                    .setIcon(R.drawable.ic_star)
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
        MENU_DEV -> {
            if (getString(R.string.dev_owner_email).contains("example.com", ignoreCase = true)) {
                showToast(R.string.dev_owner_not_set)
            } else {
                val enabled = !Prefs.developerMode(this)
                Prefs.setDeveloperMode(this, enabled)
                developerDemo = false
                celebrationStartedAt = null
                celebrationDialog?.dismiss()
                celebrationDialog = null
                celebrationDialogShown = false
                fireworks?.stop()
                cancelCelebrationToasts()
                showToast(if (enabled) R.string.dev_enabled else R.string.dev_disabled)
                if (enabled) startTicker() else beginClock()
            }
            true
        }
        MENU_DEMO -> {
            developerDemo = true
            demoStartedAt = SystemClock.elapsedRealtime()
            celebrationStartedAt = demoStartedAt
            celebrationDialogShown = false
            uninstallLaunching = false
            onNewYear(0L)
            startTicker()
            true
        }
        MENU_RESET -> {
            developerDemo = false
            celebrationStartedAt = null
            celebrationDialogShown = false
            celebrationDialog?.dismiss()
            celebrationDialog = null
            fireworks?.stop()
            cancelCelebrationToasts()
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
            val serverTime = withContext(Dispatchers.IO) { fetchServerTime() }
            syncing = false
            if (isFinishing || isDestroyed) return@launch
            if (serverTime == null) {
                showOfflineNotice()
            } else {
                serverEpochMillis = serverTime
                serverSyncElapsedMillis = SystemClock.elapsedRealtime()
                clearOfflineNotice()
                maybeOfferExactAlarmAccess()
                scheduleReminderIfAllowed()
                startTicker()
            }
        }
    }

    private fun scheduleReminderIfAllowed() {
        if (Prefs.developerMode(this) || !NotificationHelper.hasPermission(this)) return
        val base = serverEpochMillis ?: return
        val serverNow = base + (SystemClock.elapsedRealtime() - serverSyncElapsedMillis)
        ReminderScheduler.schedule(this, targetTime.toEpochMilli(), serverNow)
    }

    private fun fetchServerTime(): Long? {
        val connection = (URL("https://www.google.com/generate_204").openConnection() as HttpURLConnection)
        return try {
            connection.requestMethod = "HEAD"
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            connection.instanceFollowRedirects = true
            connection.connect()
            if (connection.responseCode !in 200..399) return null
            connection.getHeaderFieldDate("Date", -1L).takeIf { it > 0L }
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun showOfflineNotice() {
        if (offlineSnackbar != null || isFinishing || isDestroyed) return
        offlineSnackbar = Snackbar.make(
            binding.rootLayout,
            R.string.offline_message,
            Snackbar.LENGTH_INDEFINITE
        ).setAction(R.string.offline_exit) { finishAffinity() }.also { it.show() }
        offlineExitRunnable = Runnable {
            if (offlineSnackbar != null && !isFinishing && !isDestroyed) finishAffinity()
        }.also { handler.postDelayed(it, 5_000L) }
    }

    private fun clearOfflineNotice() {
        offlineExitRunnable?.let(handler::removeCallbacks)
        offlineExitRunnable = null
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
        val remainingMillis = if (developerDemo) {
            -(SystemClock.elapsedRealtime() - demoStartedAt)
        } else {
            targetTime.toEpochMilli() - now.toEpochMilli()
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
        val celebrating = afterMidnight && celebrationAge <= CELEBRATION_MILLIS

        val dateNow = now.atZone(ZoneId.systemDefault())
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

        if (celebrating) {
            if (celebrationStartedAt == null) {
                celebrationStartedAt = SystemClock.elapsedRealtime() - celebrationAge
                onNewYear(celebrationAge)
            }
            binding.tvGreeting.setTextIfChanged(getString(R.string.celebration_title))
            binding.tvCountdownLabel.setTextIfChanged(getString(R.string.countdown_label_after))
            binding.tvStatus.visibility = View.VISIBLE
            binding.tvStatus.setTextIfChanged(celebrationLine(celebrationAge / 500L))
            if (celebrationAge >= 20_000L && !celebrationDialogShown) showCelebrationEndDialog()
        } else if (afterMidnight) {
            binding.tvGreeting.setTextIfChanged(getString(R.string.celebration_title))
            binding.tvCountdownLabel.setTextIfChanged(getString(R.string.countdown_label_after))
            binding.tvStatus.visibility = View.GONE
        } else {
            binding.tvGreeting.setTextIfChanged(getString(R.string.greeting_default))
            binding.tvCountdownLabel.setTextIfChanged(getString(R.string.countdown_label))
            binding.tvStatus.visibility = View.GONE
        }

        updateBackground(remainingMillis, celebrating, celebrationAge)
        if (!developerDemo && remainingMillis in 1..120_000L && !Prefs.reminderSent(this)) {
            if (NotificationHelper.hasPermission(this)) NotificationHelper.showReminder(this)
            Prefs.markReminderSent(this)
        }

        // 23:58:58: volume media dinaikkan (bila lebih rendah) atau diturunkan (bila lebih tinggi) ke 75%.
        if (!volumeAdjusted && remainingMillis <= 62_000L && remainingMillis > -VIDEO_WINDOW_AFTER_MILLIS) {
            volumeAdjusted = true
            setMediaVolumePercent(MEDIA_VOLUME_PERCENT)
        }

        // Jendela video: mulai 61 detik sebelum tahun baru dan tetap berlaku sesudahnya,
        // supaya video diputar lagi bila activity dibuat ulang saat perayaan berlangsung.
        if (!videoPlaybackRequested &&
            remainingMillis <= 61_000L && remainingMillis > -VIDEO_WINDOW_AFTER_MILLIS
        ) {
            videoPlaybackRequested = true
            setMediaVolumePercent(MEDIA_VOLUME_PERCENT)
            playVideo()
            handler.removeCallbacks(videoWatchdog)
            handler.postDelayed(videoWatchdog, 3_000L)
        }

        // Tick berikutnya jatuh tepat di pergantian detik; rapat di 3 detik terakhir dan saat perayaan.
        nextTickDelayMs = when {
            celebrating -> 100L
            !afterMidnight && remainingMillis <= 3_000L -> 50L
            afterMidnight -> 1_000L - (celebrationAge % 1_000L) + 5L
            else -> (remainingMillis % 1_000L).let { if (it == 0L) 1_000L else it } + 5L
        }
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
                // Gradien berputar warna: satu putaran penuh tiap 6 detik.
                val phase = celebrationAge / 1_000f * 60f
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
        fireworks?.start()
        sendCelebrationMessages(ageMillis)
        celebrationBurst()
        scheduleCelebrationToasts(ageMillis)
        Snackbar.make(binding.rootLayout, celebrationLine(0), Snackbar.LENGTH_LONG)
            .setAction("🎆") { showToast("Sugeng warsa enggal!") }
            .show()
    }

    private val celebrationToasts = listOf(
        "🎆 SELAMAT TAHUN BARU 2027!",
        "🥳 Yeayy, 2027 resmi dimulai!",
        "🎉 Semoga tahun ini lebih baik dari kemarin",
        "✨ Bismillah, semoga lancar semuanya",
        "🔥 Gas terus di 2027!",
        "🎊 Happy New Year!",
        "🚀 Tahun baru, semangat baru!",
        "💫 Sugeng warsa enggal!",
        "🎇 Rayakan sepuasnya!"
    )

    /** Kilatan putih, guncangan layar, dan getaran tepat saat tahun berganti. */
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
        vibrateCelebration()
    }

    private fun vibrateCelebration() {
        val vibrator = getSystemService(Vibrator::class.java) ?: return
        if (!vibrator.hasVibrator()) return
        runCatching {
            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 160, 90, 160, 90, 160, 120, 600), -1))
        }
    }

    private val celebrationToastJobs = mutableListOf<Runnable>()

    private fun scheduleCelebrationToasts(ageMillis: Long) {
        cancelCelebrationToasts()
        celebrationToasts.forEachIndexed { index, message ->
            val delay = index * 2_300L - ageMillis
            if (delay < 0L) return@forEachIndexed
            val job = Runnable {
                if (!isFinishing && !isDestroyed) {
                    celebrationToast?.cancel()
                    celebrationToast = Toast.makeText(this, message, Toast.LENGTH_SHORT).also { it.show() }
                }
            }
            celebrationToastJobs += job
            handler.postDelayed(job, delay)
        }
    }

    private fun cancelCelebrationToasts() {
        celebrationToastJobs.forEach(handler::removeCallbacks)
        celebrationToastJobs.clear()
        celebrationToast?.cancel()
    }

    private fun sendCelebrationMessages(ageMillis: Long) {
        if (!NotificationHelper.hasPermission(this)) return
        val name = Prefs.accountName(this).ifBlank { Prefs.accountEmail(this).substringBefore('@') }
        NotificationHelper.celebrationNotices.indices.forEach { index ->
            val delay = index * 2_000L - ageMillis
            if (delay >= 0L) handler.postDelayed({
                if (!isFinishing && !isDestroyed && NotificationHelper.hasPermission(this)) {
                    NotificationHelper.showCelebration(this, index, name)
                }
            }, delay)
        }
    }

    private fun showCelebrationEndDialog() {
        if (celebrationDialogShown || isFinishing || isDestroyed) return
        celebrationDialogShown = true
        val dialog = MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_star)
            .setTitle(R.string.celebration_done_title)
            .setMessage(getString(R.string.celebration_done_message, 5))
            .setPositiveButton(getString(R.string.close_now, 5), null)
            .create()
        // Dialog tidak bisa ditutup: ketuk di luar dan tombol Kembali diabaikan. Penghapusan
        // diminta saat tombol "Hapus(X)" diketuk, atau otomatis saat hitung mundur 5 detik habis.
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnDismissListener { if (celebrationDialog === dialog) celebrationDialog = null }
        dialog.setOnShowListener {
            val button = dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
            button.setOnClickListener {
                button.isEnabled = false
                dialog.dismiss()
                requestSelfUninstall()
            }
            val closeAt = SystemClock.elapsedRealtime() + 5_000L
            val countdown = object : Runnable {
                override fun run() {
                    if (!dialog.isShowing || isDestroyed) return
                    val secondsLeft = ((closeAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L) + 999L) / 1_000L
                    button.text = getString(R.string.close_now, secondsLeft)
                    dialog.setMessage(getString(R.string.celebration_done_message, secondsLeft))
                    if (secondsLeft == 0L) {
                        dialog.dismiss()
                        requestSelfUninstall()
                    } else handler.postDelayed(this, 250L)
                }
            }
            handler.post(countdown)
        }
        celebrationDialog = dialog
        dialog.show()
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
        uninstallLaunching = true
        val target = Uri.parse("package:$packageName")
        // Coba ACTION_UNINSTALL_PACKAGE dulu; sebagian ROM hanya menangani ACTION_DELETE.
        val launched = listOf(Intent.ACTION_UNINSTALL_PACKAGE, Intent.ACTION_DELETE).any { action ->
            runCatching {
                startActivity(Intent(action, target).apply { putExtra(Intent.EXTRA_RETURN_RESULT, true) })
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
            var player;
            function onYouTubeIframeAPIReady(){player=new YT.Player('player',{width:'100%',height:'100%',videoId:'$videoId',playerVars:{autoplay:0,controls:1,playsinline:1,rel:0},events:{onReady:function(){window.newYearPlayerReady=true;},onError:function(e){if(e.data==2||e.data==100||e.data==101||e.data==150){document.getElementById('player').style.display='none';document.getElementById('fallback').style.display='flex';}}}});}
            function playNewYearVideo(){if(player&&window.newYearPlayerReady){player.playVideo();return true;}return false;}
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

    private fun playVideo() {
        binding.videoView.evaluateJavascript("playNewYearVideo()") { result ->
            if (result != "true" && !isDestroyed) {
                handler.postDelayed({ if (!isDestroyed) playVideo() }, 1_000L)
            }
        }
    }

    private fun handleSpecialIntent(intent: Intent?): Boolean {
        if (intent?.getBooleanExtra(EXTRA_CLOSE_APP, false) == true) {
            finishAffinity()
            return true
        }
        if (intent?.getBooleanExtra(EXTRA_FLASHLIGHT, false) == true) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                checkSelfPermission(Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                cameraPermission.launch(Manifest.permission.CAMERA)
            } else {
                flashForMoment()
            }
            intent.removeExtra(EXTRA_FLASHLIGHT)
        }
        return false
    }

    private fun flashForMoment() {
        val manager = getSystemService(CameraManager::class.java)
        val cameraId = runCatching {
            manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
        if (cameraId == null) {
            showToast(R.string.flash_unavailable)
            return
        }
        runCatching { manager.setTorchMode(cameraId, true) }
            .onSuccess {
                handler.postDelayed({ runCatching { manager.setTorchMode(cameraId, false) } }, 3_000L)
            }
            .onFailure { showToast(R.string.flash_unavailable) }
    }

    companion object {
        const val EXTRA_CLOSE_APP = "com.flaxbytz.newyear.CLOSE_APP"
        const val EXTRA_FLASHLIGHT = "com.flaxbytz.newyear.FLASHLIGHT"
        private const val MENU_ABOUT = 100
        private const val MENU_DEV = 101
        private const val MENU_DEMO = 102
        private const val MENU_RESET = 103
        private const val CELEBRATION_MILLIS = 25_000L
        private const val VIDEO_WINDOW_AFTER_MILLIS = 600_000L
        private const val MEDIA_VOLUME_PERCENT = 75
    }
}
