package com.flaxbytz.newyear.desktop

import java.util.Properties

internal data class BuildInfo(
    val version: String,
    val googleClientId: String,
    val googleClientSecret: String,
    val developerHashes: String,
) {
    val googleConfigured: Boolean get() = googleClientId.isNotBlank() && googleClientSecret.isNotBlank()

    companion object {
        fun load(): BuildInfo {
            val values = Properties()
            BuildInfo::class.java.getResourceAsStream("/build.properties")?.use(values::load)
            return BuildInfo(
                values.getProperty("version", "1.0.0"),
                values.getProperty("googleClientId", ""),
                values.getProperty("googleClientSecret", ""),
                values.getProperty("developerHashes", ""),
            )
        }
    }
}
