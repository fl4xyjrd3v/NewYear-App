import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.security.MessageDigest

plugins {
    kotlin("jvm") version "2.4.21"
    kotlin("plugin.compose") version "2.4.21"
    id("org.jetbrains.compose") version "1.13.0"
}

val appVersion = System.getenv("DESKTOP_VERSION")?.takeIf { it.isNotBlank() } ?: "1.0.0"

// Logika dan efek yang dipakai bersama diambil langsung dari sumber Android.
val sharedSources = tasks.register<Sync>("syncSharedSources") {
    from("../app/src/main/java/com/flaxbytz/newyear") {
        include(
            "DeveloperAccounts.kt",
            "Notices.kt",
            "NewYearClock.kt",
            "ServerTime.kt",
            "FireworksView.kt",
            "CelebrationFxView.kt",
            "FxEffects.kt",
        )
    }
    into(layout.buildDirectory.dir("shared/kotlin"))
}

val sharedArt = tasks.register<Sync>("syncSharedArt") {
    from("../app/src/main/res/drawable") {
        include("fx_*.xml")
        into("art")
    }
    into(layout.buildDirectory.dir("shared/resources"))
}

// Email di secret DEVELOPER_EMAILS disimpan sebagai SHA-256, bukan teks asli.
val developerHashes: String = System.getenv("DEVELOPER_EMAILS").orEmpty()
    .split(Regex("[,;\\s]+"))
    .filter { it.isNotBlank() }
    .joinToString(",") { email ->
        MessageDigest.getInstance("SHA-256")
            .digest(email.lowercase().toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

// Versi dan konfigurasi Google Login disuntikkan saat build, tidak disimpan di repositori.
val buildInfo = tasks.register("buildInfo") {
    val output = layout.buildDirectory.dir("generated/buildinfo")
    val values = mapOf(
        "version" to appVersion,
        "developerHashes" to developerHashes,
        "googleClientId" to System.getenv("GOOGLE_DESKTOP_CLIENT_ID").orEmpty(),
        "googleClientSecret" to System.getenv("GOOGLE_DESKTOP_CLIENT_SECRET").orEmpty(),
    )
    inputs.properties(values)
    outputs.dir(output)
    doLast {
        val file = output.get().file("build.properties").asFile
        file.parentFile.mkdirs()
        file.writeText(values.entries.joinToString("") { "${it.key}=${it.value.trim()}\n" })
    }
}

sourceSets.main {
    kotlin.srcDir(sharedSources)
    resources.srcDir(sharedArt)
    resources.srcDir(buildInfo)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.compose.material3:material3:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("io.github.kdroidfilter:composemediaplayer:0.11.4")
    implementation("dev.nucleusframework:nucleus.notification-windows:3.0.9")
    implementation("dev.nucleusframework:nucleus.notification-linux:3.0.9")
    implementation("net.java.dev.jna:jna:5.19.1")
    implementation("net.java.dev.jna:jna-platform:5.19.1")
}

compose.desktop {
    application {
        mainClass = "com.flaxbytz.newyear.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Rpm)
            packageName = "NewYear"
            packageVersion = appVersion
            description = "Hitung mundur tahun baru"
            vendor = "Flaxbytz"
            copyright = "Flaxbytz"
            licenseFile.set(layout.projectDirectory.file("../LICENSE"))
            includeAllModules = true
            // resources/common/newyear.mp4 (bila ada) ikut masuk ke installer.
            appResourcesRootDir.set(layout.projectDirectory.dir("resources"))

            windows {
                // Entri Start Menu dibuat aplikasi sendiri (syarat toast); installer cukup shortcut desktop.
                menu = false
                shortcut = true
                perUserInstall = true
                upgradeUuid = "6B0E5C7A-2E1F-4C55-9E0B-7A5D3C2F9A41"
                iconFile.set(layout.projectDirectory.file("icons/newyear.ico"))
            }
            linux {
                packageName = "newyear"
                shortcut = true
                menuGroup = "Utility"
                appCategory = "Utility"
                rpmLicenseType = "MIT"
                iconFile.set(layout.projectDirectory.file("icons/newyear.png"))
            }
        }
    }
}
