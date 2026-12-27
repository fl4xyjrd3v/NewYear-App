// Proyek desktop (Windows & Linux) berdiri sendiri supaya build Android tidak terpengaruh.
pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "newyear-desktop"
