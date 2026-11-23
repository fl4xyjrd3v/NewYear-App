package com.flaxbytz.newyear

import android.os.Build
import android.os.Bundle
import com.flaxbytz.newyear.databinding.ActivityAboutBinding
import com.google.android.material.color.DynamicColors

class AboutActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(binding.rootLayout)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        binding.tvVersion.text =
            getString(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
        binding.tvPackage.text = getString(R.string.about_package, packageName)
        binding.tvAndroid.text =
            getString(R.string.about_android, Build.VERSION.RELEASE, Build.VERSION.SDK_INT)
        binding.tvDynamic.text = getString(
            R.string.about_dynamic,
            getString(
                if (DynamicColors.isDynamicColorAvailable()) R.string.about_supported
                else R.string.about_unsupported
            )
        )
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }
}
