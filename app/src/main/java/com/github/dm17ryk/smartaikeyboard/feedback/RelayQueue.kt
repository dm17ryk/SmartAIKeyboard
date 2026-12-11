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
     * Sends [crash] unless it was already sent, and notes the answer. A crash already marked gives
     * its mark back as the result ([SendResult.Sent] or [SendResult.Rejected]) without a request.
     */
    fun send(crash: SavedCrash, installId: String?): SendResult = synchronized(LOCK) {
        store.relayMark(crash.id)?.let { return resultOf(it) }
        val result = sender.send(crash.info, installId)
        RelayMark.of(result)?.let { store.markRelayed(crash.id, it) }
        result
    }

    /**
     * Sends, oldest first, every kept crash from [since] on that the relay takes and was not sent
     * yet: the automatic send at a start. Stops at the first rate limit or failure; those crashes
     * stay for the next start. Returns how many the relay took.
     */
    fun sendNew(since: Long, installId: String?): Int {
        var sent = 0
        val due = store.pending()
            .filter { it.info.time >= since && RelayPayload.relayKind(it.info.kind) != null }
            .sortedBy { it.info.time }
        for (crash in due) {
            if (store.relayMark(crash.id) != null) continue
            when (send(crash, installId)) {
                is SendResult.Sent -> sent++
                is SendResult.Rejected -> Unit
                is SendResult.RateLimited, is SendResult.Failed -> return sent
            }
        }
        return sent
    }

    private fun resultOf(mark: RelayMark): SendResult = when (mark.outcome) {
        RelayMark.Outcome.SENT -> SendResult.Sent(mark.signature, mark.issue)
        RelayMark.Outcome.REJECTED -> SendResult.Rejected(0, mark.reason)
    }

    private companion object {
        val LOCK = Any()
    }
}
