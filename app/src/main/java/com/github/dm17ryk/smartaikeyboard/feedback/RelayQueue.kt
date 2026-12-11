package com.github.dm17ryk.smartaikeyboard.feedback

/**
 * Sends kept crashes through [sender] and notes each answer in [store] ([CrashStore.markRelayed]),
 * so no crash is sent twice. Pure logic over java.io, so it is tested on the JVM with a fake sender.
 *
 * Sending runs at a start, never from the crash handler: a crashing process only writes its crash
 * down. Every send in the process goes through one lock, and the mark is read again inside it, so
 * the card's Report and the automatic send at a start never send the same crash twice.
 */
class RelayQueue(private val store: CrashStore, private val sender: CrashSender) {

    /**
     * Sends [crash] unless it was already sent, and notes the answer: the card's Report. A crash
     * already marked gives its mark back as the result ([SendResult.Sent] or [SendResult.Rejected])
     * without a request; one dismissed since the card was drawn is not sent ([GONE]).
     */
    fun send(crash: SavedCrash, installId: String?): SendResult = synchronized(LOCK) {
        store.relayMark(crash.id)?.let { return resultOf(it) }
        sendIf(crash, { installId }) { true } ?: SendResult.Failed(GONE)
    }

    /**
     * Sends, oldest first, every kept crash from [since] on that the relay takes and was not sent
     * yet: the automatic send at a start. Stops at the first rate limit or failure; those crashes
     * stay for the next start. Returns how many the relay took.
     *
     * [since] is when automatic reporting was turned on, null while it is off, and [installId] the
     * id to send; both are asked again before each request, so turning the switch (or Debug mode)
     * off while one is under way stops the rest. A crash dismissed or sent meanwhile is skipped.
     */
    fun sendNew(since: () -> Long?, installId: () -> String?): Int {
        val from = since() ?: return 0
        var sent = 0
        val due = store.pending()
            .filter { it.info.time >= from && RelayPayload.relayKind(it.info.kind) != null }
            .sortedBy { it.info.time }
        for (crash in due) {
            val result = sendIf(crash, installId) { since()?.let { crash.info.time >= it } == true }
            when (result) {
                null -> if (since() == null) return sent // turned off: nothing more goes
                is SendResult.Sent -> sent++
                is SendResult.Rejected -> Unit
                is SendResult.RateLimited, is SendResult.Failed -> return sent
            }
        }
        return sent
    }

    /** [sendNew] with fixed values, for a single run. */
    fun sendNew(since: Long, installId: String?): Int = sendNew({ since }, { installId })

    /**
     * Sends [crash] and notes the answer, or null without a request when it is marked already, no
     * longer kept, or not [wanted] any more. Everything is checked inside the lock, right before
     * the request, against the files and choices as they are now, not as they were listed.
     */
    private fun sendIf(crash: SavedCrash, installId: () -> String?, wanted: () -> Boolean): SendResult? = synchronized(LOCK) {
        if (store.relayMark(crash.id) != null || !store.has(crash.id) || !wanted()) return null
        val result = sender.send(crash.info, installId())
        RelayMark.of(result)?.let { store.markRelayed(crash.id, it) }
        result
    }

    private fun resultOf(mark: RelayMark): SendResult = when (mark.outcome) {
        RelayMark.Outcome.SENT -> SendResult.Sent(mark.signature, mark.issue)
        RelayMark.Outcome.REJECTED -> SendResult.Rejected(0, mark.reason)
    }

    companion object {
        private val LOCK = Any()
        /** Why Report sent nothing: the crash was dismissed (or pruned) since the card was drawn. */
        const val GONE = "the report is no longer on the phone"
    }
}
