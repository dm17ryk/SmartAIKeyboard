plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

// Release signing comes from the environment (CI secrets); without it the release APK is unsigned.
val releaseKeystore: String? = System.getenv("SIGNING_KEYSTORE_FILE")
// Dev builds from CI (.github/workflows/dev-build.yml) are signed with the same debug key as the builds
// already on testers' phones, so they install as updates; without it Gradle uses this machine's debug key.
val devKeystore: String? = System.getenv("DEV_KEYSTORE_FILE")

android {
    namespace = "com.github.dm17ryk.smartaikeyboard"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.github.dm17ryk.smartaikeyboard"
        minSdk = 24
        targetSdk = 36
        // CI passes -PversionName=1.2.3 -PversionCode=10203 from the release tag.
        versionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("versionName") as String?) ?: "0.1.0-dev"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
        if (devKeystore != null) {
            create("dev") {
                storeFile = file(devKeystore)
                // The Android debug keystore's standard passwords and alias, unless the environment says otherwise.
                storePassword = System.getenv("DEV_STORE_PASSWORD") ?: "android"
                keyAlias = System.getenv("DEV_KEY_ALIAS") ?: "androiddebugkey"
                keyPassword = System.getenv("DEV_KEY_PASSWORD") ?: "android"
            }
        }
    }

    buildTypes {
        debug {
            signingConfigs.findByName("dev")?.let { signingConfig = it }
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        viewBinding = true
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}