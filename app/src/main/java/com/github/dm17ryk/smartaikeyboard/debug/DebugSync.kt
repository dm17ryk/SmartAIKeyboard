package com.github.dm17ryk.smartaikeyboard.debug

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import com.github.dm17ryk.smartaikeyboard.feedback.CrashCatcher
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Talks to the private debug repository on GitHub over the internet: sends the debug log files,
 * and installs a newer development build when one is published as a release tagged `dev-<versionCode>`.
 */
object DebugSync {
    private const val TAG = "DebugSync"
    private const val API = DebugRepo.API
    private const val UPLOAD_EVERY_MS = 2 * 60 * 1000L
    private const val CHECK_EVERY_MS = 15 * 60 * 1000L
    private const val TIMEOUT_MS = 20_000
    private const val GITHUB_JSON = "application/vnd.github+json"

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
        val code = request("PUT", url, token, body.toString()).first
        if (code != 422) return code
        val (getCode, existing) = request("GET", url, token)
        if (getCode != 200) return code
        body.put("sha", JSONObject(existing).getString("sha"))
        return request("PUT", url, token, body.toString()).first
    }

    /** Installs the newest `dev-N` release when N is above the installed version. */
    private fun checkUpdate(context: Context): String {
        val prefs = DebugPrefs(context)
        val token = prefs.token.ifEmpty { return report(prefs, noToken(prefs)) }
        return try {
            val (code, text) = request("GET", "$API/releases/latest", token)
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
            download(apk.getLong("id"), token, file)
            install(context, file)
            report(prefs, "Installing build $latest")
        } catch (e: IOException) {
            Log.w(TAG, "update check failed", e)
            report(prefs, "Update check failed: ${e.message}")
        } catch (e: org.json.JSONException) {
            report(prefs, "Update check failed: ${e.message}")
        }
    }

    /** Release assets redirect to storage, which gets the request without the token ([GithubRedirect.sendsToken]). */
    private fun download(assetId: Long, token: String, to: File) {
        val conn = exchange("GET", "$API/releases/assets/$assetId", token, accept = "application/octet-stream")
        try {
            if (conn.responseCode != 200) throw IOException("download answered ${conn.responseCode}")
            conn.inputStream.use { input -> to.outputStream().use { input.copyTo(it) } }
        } finally {
            conn.disconnect()
        }
    }

    private fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            // After the first update made by this app, later ones install without a prompt.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("update.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out) }; session.fsync(out) }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val result = PendingIntent.getBroadcast(context, id, Intent(context, InstallResultReceiver::class.java), flags)
            session.commit(result.intentSender)
        }
    }

    /**
     * A connection to [url] that follows no redirect by itself. The token and GitHub's headers go only
     * to the API ([GithubRedirect.sendsToken]); any other host gets a plain request.
     */
    private fun open(method: String, url: URL, token: String, accept: String) = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = TIMEOUT_MS
        readTimeout = TIMEOUT_MS
        instanceFollowRedirects = false
        if (GithubRedirect.sendsToken(url)) {
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", accept)
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
    }

    /**
     * Sends [method] with [body] to [url] and answers with the connection, its answer not yet read
     * (the caller disconnects it). GitHub's redirects (#307) are followed by hand, the same request
     * sent again to the new address: a repository moved to another owner keeps working under its old
     * name, and the token never leaves api.github.com.
     */
    private fun exchange(method: String, url: String, token: String, body: String? = null, accept: String = GITHUB_JSON): HttpURLConnection {
        var target = URL(url)
        repeat(GithubRedirect.MAX + 1) {
            val conn = open(method, target, token, accept)
            val code = try {
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
                conn.responseCode
            } catch (e: IOException) {
                conn.disconnect()
                throw e
            }
            if (!GithubRedirect.isRedirect(code)) return conn
            val next = GithubRedirect.next(target, conn.getHeaderField("Location"))
            conn.disconnect()
            target = next ?: throw IOException("GitHub answered $code without a new address")
        }
        throw IOException("GitHub redirected more than ${GithubRedirect.MAX} times")
    }

    private fun request(method: String, url: String, token: String, body: String? = null): Pair<Int, String> {
        val conn = exchange(method, url, token, body)
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            return code to (stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } finally {
            conn.disconnect()
        }
    }

    private fun report(prefs: DebugPrefs, status: String): String {
        val stamp = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        prefs.status = "$stamp $status"
        Log.i(TAG, status)
        return status
    }
}

/** Result of an update install; asks the user to confirm when Android requires it. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
            context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else if (status != PackageInstaller.STATUS_SUCCESS) {
            val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
            DebugPrefs(context).status = "Update not installed: $message"
        }
    }
}
