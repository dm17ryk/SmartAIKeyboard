package com.github.dm17ryk.smartaikeyboard.translate

/**
 * The list in Settings > On-device AI > Translation language packs (#199): every language ML Kit can
 * translate, each with its state. Built-in English is not on it: it has no pack ([TranslateLogic.BUILT_IN_PACK]).
 */
object PackList {
    enum class State { DOWNLOADED, DOWNLOADING, NOT_DOWNLOADED }

    data class Row(val code: String, val state: State)

    /** The line under a language's name. */
    enum class Note {
        /** The pack is on the phone. */
        ON_PHONE,
        /** Not on the phone: its size. */
        SIZE,
        /** Not on the phone, and Wi-Fi only is on without Wi-Fi now: its size, and that it waits for Wi-Fi. */
        SIZE_WAITS_FOR_WIFI,
        DOWNLOADING,
        /** Downloading, but Wi-Fi only is on without Wi-Fi now: ML Kit holds it until there is Wi-Fi. */
        WAITING_FOR_WIFI,
    }

    /**
     * Every language in [all] but English, with its state: the downloaded packs ([downloaded]) first, then
     * the rest, each part in alphabetical order of [name]. A pack being downloaded ([downloading]) keeps its
     * place among the rest, so the row does not jump away from the finger that tapped Download.
     */
    fun rows(
        all: Collection<String>,
        downloaded: Collection<String>,
        downloading: Collection<String>,
        name: (String) -> String,
    ): List<Row> {
        val rows = TranslateLogic.remotePacks(all.toList()).map { code ->
            val state = when (code) {
                in downloaded -> State.DOWNLOADED
                in downloading -> State.DOWNLOADING
                else -> State.NOT_DOWNLOADED
            }
            Row(code, state)
        }
        return rows.sortedWith(
            compareBy<Row> { it.state != State.DOWNLOADED }.thenBy { LanguageSearch.fold(name(it.code)) }.thenBy { it.code }
        )
    }

    /** The [rows] that match the search field's [query], in the same order (see [LanguageSearch]). */
    fun visible(rows: List<Row>, query: String, names: (String) -> List<String>): List<Row> {
        val q = LanguageSearch.fold(query).trim()
        if (q.isEmpty()) return rows
        return rows.filter { LanguageSearch.rank(q, it.code, names(it.code)) != null }
    }

    /** The line under a row's name. [onWifi]: the phone is on Wi-Fi (or a cable) now. */
    fun note(state: State, wifiOnly: Boolean, onWifi: Boolean): Note {
        val waits = wifiOnly && !onWifi
        return when (state) {
            State.DOWNLOADED -> Note.ON_PHONE
            State.DOWNLOADING -> if (waits) Note.WAITING_FOR_WIFI else Note.DOWNLOADING
            State.NOT_DOWNLOADED -> if (waits) Note.SIZE_WAITS_FOR_WIFI else Note.SIZE
        }
    }
}
