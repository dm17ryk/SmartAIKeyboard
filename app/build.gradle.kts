import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
}

// Release signing comes from the environment (CI secrets); without it the release APK is unsigned.
val releaseKeystore: String? = System.getenv("SIGNING_KEYSTORE_FILE")
// Dev builds from CI (.github/workflows/dev-build.yml) are signed with the same debug key as the builds
// already on testers' phones, so they install as updates; without it Gradle uses this machine's debug key.
val devKeystore: String? = System.getenv("DEV_KEYSTORE_FILE")

val llmNativeDir = layout.buildDirectory.dir("llm-native")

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
    buildFeatures {
        viewBinding = true
    }
    packaging {
        // The NPU loads its half of the model engine (libggml-htp-v*.so) by file path, so the
        // libraries must be extracted on install rather than read from inside the APK (#131).
        jniLibs.useLegacyPackaging = true
    }
    sourceSets["main"].jniLibs.srcDir(llmNativeDir.get().dir("jniLibs").asFile)
}

// The on-device model's native libraries (native/llm, #131): built by native/llm/build.sh in Qualcomm's
// toolchain image and published as a release asset, so no binaries live in git. The build downloads
// the pinned zip and checks its SHA-256; -PllmNativeZip=<path> uses a local build instead (same check
// unless it is a new build: then pass -PllmNativeSha256=<its hash>).
val llmVersion = rootProject.file("native/llm/VERSION").readText().trim()
val llmZipName = "typegrain-llm-$llmVersion.zip"
val llmZipUrl = "https://github.com/dm17ryk/SmartAIKeyboard/releases/download/native-llm-$llmVersion/$llmZipName"
val llmSha256 = (findProperty("llmNativeSha256") as String?)
    ?: rootProject.file("native/llm/release.sha256").readText().trim().substringBefore(' ')
val llmLocalZip = findProperty("llmNativeZip") as String?

val fetchLlmNative by tasks.registering {
    description = "Downloads and unpacks the on-device model's native libraries."
    val outDir = llmNativeDir
    inputs.property("sha256", llmSha256)
    inputs.property("source", llmLocalZip ?: llmZipUrl)
    outputs.dir(outDir)
    doLast {
        val dir = outDir.get().asFile
        val zip = File(dir, llmZipName)
        dir.mkdirs()
        if (llmLocalZip != null) {
            file(llmLocalZip).copyTo(zip, overwrite = true)
        } else {
            uri(llmZipUrl).toURL().openStream().use { input -> zip.outputStream().use { input.copyTo(it) } }
        }
        val actual = MessageDigest.getInstance("SHA-256")
            .digest(zip.readBytes()).joinToString("") { "%02x".format(it) }
        if (actual != llmSha256) {
            zip.delete()
            throw GradleException("$llmZipName has SHA-256 $actual, expected $llmSha256")
        }
        val jniLibs = File(dir, "jniLibs")
        jniLibs.deleteRecursively()
        copy {
            from(zipTree(zip))
            into(jniLibs)
            eachFile { path = path.removePrefix("lib/") }
            includeEmptyDirs = false
        }
    }
}
tasks.named("preBuild") { dependsOn(fetchLlmNative) }

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    // Custom Tabs: the wiki opens inside the app (#172).
    implementation(libs.androidx.browser)
    implementation(libs.mlkit.translate)
    implementation(libs.mlkit.language.id)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}