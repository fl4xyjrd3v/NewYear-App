package com.flaxbytz.newyear

import android.content.Intent
import android.os.Bundle
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import com.flaxbytz.newyear.databinding.ActivitySettingsBinding
import com.google.android.material.color.DynamicColors

class SettingsActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(binding.rootLayout)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.settings_container, SettingsFragment())
                .commit()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    class SettingsFragment : PreferenceFragmentCompat() {

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.preferences, rootKey)

            findPreference<SwitchPreferenceCompat>(Prefs.KEY_DYNAMIC_COLOR)?.apply {
                if (!DynamicColors.isDynamicColorAvailable()) {
                    isEnabled = false
                    summaryOn = null
                    summaryOff = null
                    setSummary(R.string.pref_dynamic_color_unavailable)
                }
                setOnPreferenceChangeListener { _, _ ->
                    // Buat ulang layar setelah nilai baru tersimpan agar warna langsung berubah.
                    view?.post { activity?.recreate() }
                    true
                }
            }

            findPreference<Preference>(Prefs.KEY_ABOUT)?.setOnPreferenceClickListener {
                startActivity(Intent(requireContext(), AboutActivity::class.java))
                true
            }
        }
    }
}
