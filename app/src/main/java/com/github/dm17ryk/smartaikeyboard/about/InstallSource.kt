package com.github.dm17ryk.smartaikeyboard.about

/**
 * Where this build was installed from (#223), for About: the package that installed it, and on
 * Android 11+ the one that started the install. Pure, so it can be tested; the About page reads the
 * packages from the system.
 */
object InstallSource {
    const val PLAY_STORE = "com.android.vending"
    /** adb (`adb install`, Android Studio) installs as the shell. */
    val SHELL = setOf("com.android.shell", "shell")
    /** The system installers that open an APK file (from a file manager, browser or chat). */
    val PACKAGE_INSTALLERS = setOf(
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.miui.packageinstaller",
    )

    /**
     * A short label: "adb", "Play Store", "Typegrain updater" (the app installed the update itself:
     * Debug mode's dev builds, or a release build's update from the Releases, #335), "APK file",
     * "APK file, opened from <app>", or the installer's package name.
     */
    fun label(installing: String?, initiating: String?, ownPackage: String): String {
        val by = installing ?: initiating
        return when {
            by == ownPackage || initiating == ownPackage -> "Typegrain updater"
            by == null || by in SHELL -> "adb"
            by == PLAY_STORE -> "Play Store"
            by in PACKAGE_INSTALLERS ->
                if (initiating == null || initiating == by || initiating in PACKAGE_INSTALLERS || initiating in SHELL) "APK file"
                else "APK file, opened from $initiating"
            else -> by
        }
    }
}
