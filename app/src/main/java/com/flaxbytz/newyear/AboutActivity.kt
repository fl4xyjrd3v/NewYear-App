package com.flaxbytz.newyear

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.flaxbytz.newyear.databinding.ActivityAboutBinding

class AboutActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(binding.rootLayout)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        binding.tvIdentifier.text = getString(R.string.about_identifier, packageName)
        binding.tvVersion.text = getString(R.string.about_version, BuildConfig.VERSION_NAME)
        binding.tvSource.setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/fl4xyjrd3v/NewYear-App")))
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }
}
