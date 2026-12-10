package com.github.dm17ryk.smartaikeyboard.feedback

import java.net.URLEncoder

/**
 * Links to the project on GitHub. Pure logic, so it can be tested without Android. Issue forms are
 * filled in through query parameters named after the form's field ids; posting happens on GitHub's
 * own page, from the user's own account. Nothing here needs a token.
 */
object GithubLinks {
    const val REPO = "https://github.com/dm17ryk/SmartAIKeyboard"

    /** Longer links risk being cut by a browser or refused by GitHub. */
    const val MAX_URL = 7000

    /** A new issue from [template] (a file in .github/ISSUE_TEMPLATE) with [fields] filled in, by field id. */
    fun issueForm(template: String, fields: List<Pair<String, String>> = emptyList()): String =
        "$REPO/issues/new" + query(listOf("template" to template) + fields)

    /** `?a=1&b=2`, every value encoded; empty values are left out so the form shows its placeholder. */
    fun query(params: List<Pair<String, String>>): String =
        params.filter { it.second.isNotEmpty() }
            .joinToString("&", prefix = "?") { (key, value) -> "${encode(key)}=${encode(value)}" }

    /** Percent-encodes [text] as UTF-8 for a query value; a space becomes %20, not +. */
    fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
}
