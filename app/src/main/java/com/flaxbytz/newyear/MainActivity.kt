package com.flaxbytz.newyear

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Menu
import android.view.MenuItem
import androidx.activity.result.contract.ActivityResultContracts
import com.flaxbytz.newyear.databinding.ActivityMainBinding
import com.google.android.material.chip.Chip
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

class MainActivity : BaseActivity() {

    private lateinit var binding: ActivityMainBinding

    private var selectedDate: LocalDate? = null
    private var selectedTime: LocalTime? = null

    private val dateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) postNotification() else showToast(R.string.toast_notif_permission_denied)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(binding.rootLayout)
        setSupportActionBar(binding.toolbar)

        setupButtons()
        setupDateTimePickers()
        setupControls()
        setupResolution()
        updateDateTimeSummary()
    }

    override fun onResume() {
        super.onResume()
        updateHeader()
    }

    // ---------------------------------------------------------------- Menu

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.action_settings -> {
            startActivity(Intent(this, SettingsActivity::class.java))
            true
        }
        R.id.action_about -> {
            startActivity(Intent(this, AboutActivity::class.java))
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    // -------------------------------------------------------------- Header

    private fun updateHeader() {
        val name = Prefs.username(this)
        binding.tvGreeting.text =
            if (name.isEmpty()) getString(R.string.greeting_default)
            else getString(R.string.greeting_named, name)

        val now = LocalDateTime.now()
        val target = LocalDate.of(now.year + 1, 1, 1)
        val days = ChronoUnit.DAYS.between(now.toLocalDate(), target)
        binding.tvCountdownLabel.text = getString(R.string.countdown_title, target.year)
        binding.tvCountdown.text = getString(R.string.countdown_days, days)
    }

    // ------------------------------------------- Tombol: toast/dialog/dll.

    private fun setupButtons() {
        binding.btnToast.setOnClickListener { showToast(R.string.toast_message) }
        binding.btnDialog.setOnClickListener { showCelebrationDialog() }
        binding.btnNotification.setOnClickListener { sendNotification() }
        binding.btnSnackbar.setOnClickListener {
            Snackbar.make(binding.rootLayout, R.string.snackbar_message, Snackbar.LENGTH_LONG)
                .setAction(R.string.snackbar_action) { showToast(R.string.snackbar_undone) }
                .show()
        }
    }

    private fun showCelebrationDialog() {
        MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_star)
            .setTitle(R.string.dialog_title)
            .setMessage(R.string.dialog_message)
            .setPositiveButton(R.string.dialog_positive) { _, _ ->
                showToast(R.string.dialog_thanks)
            }
            .setNegativeButton(R.string.dialog_negative, null)
            .show()
    }

    private fun sendNotification() {
        if (!Prefs.notificationsEnabled(this)) {
            showToast(R.string.toast_notif_disabled)
            return
        }
        if (!NotificationHelper.hasPermission(this)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            return
        }
        postNotification()
    }

    private fun postNotification() {
        val whenText = listOfNotNull(
            selectedDate?.format(dateFormatter),
            selectedTime?.format(timeFormatter)
        ).joinToString(" • ")

        val text =
            if (whenText.isEmpty()) getString(R.string.notif_text)
            else getString(R.string.notif_text_with_date, whenText)

        if (NotificationHelper.show(this, text)) showToast(R.string.toast_notif_sent)
    }

    // ------------------------------------------------- Date & time picker

    private fun setupDateTimePickers() {
        binding.btnPickDate.setOnClickListener {
            val picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.date_picker_title)
                .setSelection(
                    selectedDate?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
                        ?: MaterialDatePicker.todayInUtcMilliseconds()
                )
                .build()
            picker.addOnPositiveButtonClickListener { millis ->
                selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                updateDateTimeSummary()
            }
            picker.show(supportFragmentManager, "date_picker")
        }

        binding.btnPickTime.setOnClickListener {
            val initial = selectedTime ?: LocalTime.of(0, 0)
            val picker = MaterialTimePicker.Builder()
                .setTimeFormat(
                    if (DateFormat.is24HourFormat(this)) TimeFormat.CLOCK_24H
                    else TimeFormat.CLOCK_12H
                )
                .setHour(initial.hour)
                .setMinute(initial.minute)
                .setTitleText(R.string.time_picker_title)
                .build()
            picker.addOnPositiveButtonClickListener {
                selectedTime = LocalTime.of(picker.hour, picker.minute)
                updateDateTimeSummary()
            }
            picker.show(supportFragmentManager, "time_picker")
        }
    }

    private fun updateDateTimeSummary() {
        val date = selectedDate
        val time = selectedTime
        if (date == null && time == null) {
            binding.tvDateTime.setText(R.string.datetime_none)
            return
        }

        val lines = mutableListOf<String>()
        if (date != null) {
            lines += getString(R.string.datetime_date, date.format(dateFormatter))
            val days = ChronoUnit.DAYS.between(LocalDate.now(), date)
            lines += when {
                days > 0 -> getString(R.string.days_until_selected, days)
                days < 0 -> getString(R.string.days_passed, -days)
                else -> getString(R.string.days_today)
            }
        }
        if (time != null) {
            lines += getString(R.string.datetime_time, time.format(timeFormatter))
        }
        binding.tvDateTime.text = lines.joinToString("\n")
    }

    // -------------------------------------------------- Slider, switch, dll.

    private fun setupControls() {
        binding.sliderSpirit.setLabelFormatter { value -> "${value.toInt()}%" }
        binding.sliderSpirit.addOnChangeListener { _, value, _ ->
            applySpirit(value.toInt())
        }
        applySpirit(binding.sliderSpirit.value.toInt())

        binding.switchReminder.setOnCheckedChangeListener { _, checked ->
            showToast(if (checked) R.string.reminder_on else R.string.reminder_off)
        }
    }

    private fun applySpirit(percent: Int) {
        binding.tvSpirit.text = getString(R.string.spirit_label, percent)
        binding.progressSpirit.setProgressCompat(percent, true)
    }

    // ---------------------------------------------------------- Resolusi

    private fun setupResolution() {
        binding.btnSaveResolution.setOnClickListener { saveResolution() }
    }

    private fun saveResolution() {
        val fromChips = binding.chipGroupResolution.checkedChipIds
            .mapNotNull { id -> findViewById<Chip>(id)?.text?.toString() }
        val custom = binding.etResolution.text?.toString()?.trim().orEmpty()
        val items = if (custom.isNotEmpty()) fromChips + custom else fromChips

        if (items.isEmpty()) {
            binding.tilResolution.error = getString(R.string.resolution_empty)
            return
        }
        binding.tilResolution.error = null

        MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_star)
            .setTitle(R.string.resolution_dialog_title)
            .setMessage(items.joinToString("\n") { "• $it" })
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }
}
