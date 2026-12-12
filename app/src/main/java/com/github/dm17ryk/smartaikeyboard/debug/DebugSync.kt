package com.github.dm17ryk.smartaikeyboard.debug

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import com.github.dm17ryk.smartaikeyboard.feedback.CrashCatcher
import com.github.dm17ryk.smartaikeyboard.update.ApkInstaller
import com.github.dm17ryk.smartaikeyboard.update.GithubHttp
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Talks to the private debug repository on GitHub over the internet: sends the debug log files,
 * and installs a newer development build when one is published as a release tagged `dev-<versionCode>`.
 * The requests ([GithubHttp]) and the install ([ApkInstaller]) are shared with the release updates (#335).
 */
object DebugSync {
    private const val TAG = "DebugSync"
    private const val API = DebugRepo.API
    private const val UPLOAD_EVERY_MS = 2 * 60 * 1000L
    private const val CHECK_EVERY_MS = 15 * 60 * 1000L

    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "debug-sync") }

    /** Called when the keyboard hides: sends the logs and looks for an update, at most every few minutes. */
    fun onKeyboardHidden(context: Context) {
        val app = context.applicationContext
        val prefs = DebugPrefs(app)
        if (!prefs.hasToken) return
        val now = System.currentTimeMillis()
        if (prefs.enabled && now - prefs.lastUploadAt > UPLOAD_EVERY_MS) {
            prefs.lastUploadAt = now
            worker.execute { upload(app) }
        }
        if (now - prefs.lastUpdateCheckAt > CHECK_EVERY_MS) {
            prefs.lastUpdateCheckAt = now
            worker.execute { checkUpdate(app) }
        }
    }

    /** Send logs: uploads at once, but only while Debug mode is on (#231); otherwise only says so. */
    fun uploadNow(context: Context, done: (String) -> Unit) {
        val app = context.applicationContext
        worker.execute { done(upload(app)) }
    }

    fun checkUpdateNow(context: Context, done: (String) -> Unit) {
        val app = context.applicationContext
        worker.execute { done(checkUpdate(app)) }
    }

    /** Why there is no token to use: none saved, or a saved one that cannot be decrypted. */
    private fun noToken(prefs: DebugPrefs) =
        if (prefs.hasToken) "The saved token cannot be read; type it again in Settings" else "No GitHub token"

    /**
     * Sends every finished log file, with the kept crash reports (#171), once each, into this
     * install's folders ([UploadPaths]); a file is deleted only after GitHub stored it. Nothing is
     * sent while Debug mode is off (#231).
     */
    private fun upload(context: Context): String {
        val prefs = DebugPrefs(context)
        if (!prefs.enabled) return report(prefs, "Debug mode is off: turn it on to send logs")
        val token = prefs.token.ifEmpty { return report(prefs, noToken(prefs)) }
        DebugLog.ensureInit(context)
        val crashes = CrashCatcher.store(context).unsent()
        val files = DebugLog.closeAndList()
        if (files.isEmpty() && crashes.isEmpty()) return report(prefs, "No new logs")
        // Debug mode turned on in a build from before install ids has none yet.
        val install = InstallId.of(context).getOrCreate()
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val total = files.size + crashes.size
        var sent = 0
        // Each upload: the file, where it goes, and whether it is a crash report (kept and marked sent).
        val uploads = files.map { Triple(it, UploadPaths.log(install, day, it.name), false) } +
            crashes.map { Triple(it, UploadPaths.crash(install, it.name), true) }
        for ((file, path, isCrash) in uploads) {
            // Asked again before each file: Debug mode turned off meanwhile stops the rest, and a
            // crash dismissed since the listing is skipped.
            if (!prefs.enabled) return report(prefs, "Debug mode was turned off: sent $sent of $total files")
            if (isCrash && !file.exists()) continue
            val code = try {
                putFile("$API/contents/$path", token, file)
            } catch (e: IOException) {
                Log.w(TAG, "upload failed", e)
                return report(prefs, "Sent $sent of $total files: ${e.message}")
            } catch (e: org.json.JSONException) {
                return report(prefs, "Sent $sent of $total files: ${e.message}")
            }
            if (code != 201 && code != 200) return report(prefs, "Sent $sent of $total files: GitHub answered $code")
            if (isCrash) CrashCatcher.afterUpload(context, file) else file.delete()
            sent++
        }
        return report(prefs, if (crashes.isEmpty()) "Sent $sent logs" else "Sent ${files.size} logs and ${crashes.size} crash reports")
    }

    /**
     * Stores [file] at [url]. When a file is already there (an earlier upload whose answer was lost),
     * it is replaced with the local copy, which GitHub accepts only together with its current sha.
     */
    private fun putFile(url: String, token: String, file: File): Int {
        val content = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        val body = JSONObject().put("message", "log ${file.name}").put("content", content)
        val http = GithubHttp(token)
        val code = http.request("PUT", url, body.toString()).first
        if (code != 422) return code
        val (getCode, existing) = http.request("GET", url)
        if (getCode != 200) return code
        body.put("sha", JSONObject(existing).getString("sha"))
        return http.request("PUT", url, body.toString()).first
    }

    /** Installs the newest `dev-N` release when N is above the installed version. */
    private fun checkUpdate(context: Context): String {
        val prefs = DebugPrefs(context)
        val token = prefs.token.ifEmpty { return report(prefs, noToken(prefs)) }
        return try {
            val http = GithubHttp(token)
            val (code, text) = http.request("GET", "$API/releases/latest")
            if (code != 200) return report(prefs, "Update check: GitHub answered $code")
            val release = JSONObject(text)
            val latest = release.optString("tag_name").removePrefix("dev-").toLongOrNull()
                ?: return report(prefs, "Update check: no dev build published")
            val installed = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))
            if (latest <= installed) return report(prefs, "Up to date (build $installed)")
            val assets = release.optJSONArray("assets")
            val apk = (0 until (assets?.length() ?: 0)).map { assets!!.getJSONObject(it) }
                .firstOrNull { it.optString("name").endsWith(".apk") }
                ?: return report(prefs, "Build $latest has no APK")
            val file = File(context.cacheDir, "update.apk")
            // Release assets redirect to storage, which gets the request without the token (GithubRedirect.sendsToken).
            http.download("$API/releases/assets/${apk.getLong("id")}", file)
            ApkInstaller.install(context, file, ApkInstaller.Channel.DEV)
            report(prefs, "Installing build $latest")
        } catch (e: IOException) {
            Log.w(TAG, "update check failed", e)
            report(prefs, "Update check failed: ${e.message}")
        } catch (e: org.json.JSONException) {
            report(prefs, "Update check failed: ${e.message}")
        }
    }

    private fun report(prefs: DebugPrefs, status: String): String {
        val stamp = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        prefs.status = "$stamp $status"
        Log.i(TAG, status)
        return status
    }
}
