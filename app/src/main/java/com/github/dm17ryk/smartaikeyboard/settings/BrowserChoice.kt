package com.github.dm17ryk.smartaikeyboard.settings

/**
 * Which browser opens a GitHub form (#241). An app that catches github.com links (the GitHub app)
 * opens its own empty new-issue screen and drops the form and the fields filled in through the
 * link, so forms go to a real browser by its package. Pure logic, so it is tested on the JVM.
 */
object BrowserChoice {
    /** The GitHub app: it catches github.com links but ignores issue forms. */
    const val GITHUB_APP = "com.github.android"

    /** A page no app claims as its own link, so only browsers answer for it. */
    const val NEUTRAL_URL = "https://example.com/"

    /**
     * Packages that ask which app to use instead of opening the page: what a link resolves to when
     * no browser is the default. Never a browser to pick.
     */
    val CHOOSERS = setOf("android", "com.android.intentresolver", "com.huawei.android.internal.app")

    /**
     * The browser to open a form in: the default one ([defaultPackage], what a link to
     * [NEUTRAL_URL] resolves to) unless it is a chooser or an app in [avoid]; else the first of
     * [browsers] (every app that opens [NEUTRAL_URL]) that is neither. Null when there is none.
     */
    fun pick(defaultPackage: String?, browsers: List<String>, avoid: Set<String> = setOf(GITHUB_APP)): String? {
        fun usable(pkg: String?) = !pkg.isNullOrEmpty() && pkg !in CHOOSERS && pkg !in avoid
        return defaultPackage.takeIf { usable(it) } ?: browsers.firstOrNull { usable(it) }
    }
}
