package com.github.dm17ryk.smartaikeyboard.llm.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.github.dm17ryk.smartaikeyboard.llm.ModelStore

/** The phone's connection as the downloader sees it. */
data class NetworkState(val connected: Boolean, val metered: Boolean)

/**
 * The Wi-Fi rule for model downloads (#327): gigabytes go over Wi-Fi (or any network that is not
 * metered) unless the user allowed mobile data on the Downloads page.
 */
object NetworkRule {
    enum class Decision {
        GO,
        /** Connected, but over mobile data the user did not allow: wait for Wi-Fi. */
        WAIT_FOR_WIFI,
        /** No connection: wait for one. */
        OFFLINE,
    }

    fun decide(state: NetworkState, allowMobileData: Boolean): Decision = when {
        !state.connected -> Decision.OFFLINE
        state.metered && !allowMobileData -> Decision.WAIT_FOR_WIFI
        else -> Decision.GO
    }
}

/** The phone's connection, from Android. */
object Connectivity {
    /** Set by tests, which have no real network. */
    @androidx.annotation.VisibleForTesting
    @Volatile var stateForTests: NetworkState? = null

    fun state(context: Context): NetworkState {
        stateForTests?.let { return it }
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return NetworkState(false, true)
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) } ?: return NetworkState(false, true)
        val connected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        return NetworkState(connected, cm.isActiveNetworkMetered)
    }

    fun online(context: Context): Boolean = state(context).connected
}

/** The downloads' own setting: whether mobile data may be used. Off by default. Kept with the models. */
object DownloadPrefs {
    private const val KEY_MOBILE_DATA = "downloads_mobile_data"

    fun allowMobileData(context: Context): Boolean =
        context.getSharedPreferences(ModelStore.PREFS, Context.MODE_PRIVATE).getBoolean(KEY_MOBILE_DATA, false)

    fun setAllowMobileData(context: Context, allowed: Boolean) {
        context.getSharedPreferences(ModelStore.PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_MOBILE_DATA, allowed).apply()
    }

    fun decide(context: Context): NetworkRule.Decision = NetworkRule.decide(Connectivity.state(context), allowMobileData(context))
}
