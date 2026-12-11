package com.github.dm17ryk.smartaikeyboard.screenshots

import com.github.dm17ryk.smartaikeyboard.feedback.CrashRelay
import org.junit.rules.ExternalResource

/**
 * The screenshots show the app as released, with the crash relay's parts (the first-run step's crash
 * reports, the crash card's switch, the feedback rows). Test builds have no relay address, so each
 * image gets one that never resolves (.invalid): nothing can be sent. Cleared after each image, so no
 * other test sees it. The build itself never depends on which tests run.
 */
class RelayShown : ExternalResource() {
    override fun before() {
        CrashRelay.urlForTests = URL
    }

    override fun after() {
        CrashRelay.urlForTests = null
    }

    companion object {
        const val URL = "https://crash-relay.invalid/v1/crash"
    }
}
