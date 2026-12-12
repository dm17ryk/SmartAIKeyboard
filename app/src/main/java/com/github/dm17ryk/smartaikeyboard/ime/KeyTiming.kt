package com.github.dm17ryk.smartaikeyboard.ime

/**
 * Where the handling of one key goes (#292): the time spent in each [Phase] while the key is handled,
 * for the debug log's `slow_key`. Each moment is charged to one phase only, the innermost one: an
 * editor read inside the suggestions counts as [Phase.IC_READ], not as [Phase.SUGGEST], so the
 * phases add up to the whole time. What no phase claims is [Phase.REST].
 *
 * Cheap enough for every key: no allocation, a clock read when a phase starts and ends, nothing at all
 * while no key is timed ([active] false). One instance per keyboard, used on the main thread only.
 */
class KeyTiming(private val clock: Clock = Clock { System.nanoTime() }) {

    /** A monotonic clock in nanoseconds. */
    fun interface Clock {
        fun nanos(): Long
    }

    /** The steps of a key, each with the name of its field in `slow_key`. */
    enum class Phase(val field: String) {
        /** Reading the field through the editor connection: text before or after the cursor, caps mode, ... */
        IC_READ("ic_read"),
        /** Editing the field through the editor connection: commit, composing text, deletes, key events, batches. */
        COMMIT("commit"),
        /**
         * The autocorrect session's own work: the word kept as it is typed or deleted, a word picked up
         * again by Delete, the corrector on Space.
         */
        SESSION("session"),
        /** The suggestion strip's work on the main thread: what to offer, and the strip and toolbar updated. */
        SUGGEST("suggest"),
        /** The keys' own views: Shift that follows the text, the keys built again, a panel opened. */
        DRAW("draw"),
        /** Writing the debug log's events for the key. */
        LOG("log"),
        /** Anything no other phase claims: the key's own logic, outside the steps above. */
        REST("rest"),
    }

    private val spent = LongArray(PHASES.size)
    private var current = Phase.REST
    /** When the time since was last charged. */
    private var since = 0L
    private var startedAt = 0L
    private var totalNanos = 0L
    private var reads = 0
    private var writes = 0
    private var slowestCall = 0L

    /** True from [start] to [stop]: a key is being timed. */
    var active = false
        private set

    /** Starts timing a key; what an earlier key left is cleared. */
    fun start() {
        spent.fill(0L)
        reads = 0
        writes = 0
        slowestCall = 0L
        totalNanos = 0L
        current = Phase.REST
        startedAt = clock.nanos()
        since = startedAt
        active = true
    }

    /** Ends the key; its times stay readable until the next [start]. */
    fun stop() {
        if (!active) return
        val now = clock.nanos()
        spent[current.ordinal] += now - since
        totalNanos = now - startedAt
        active = false
    }

    /**
     * From now on the time goes to [phase]; returns the phase it went to before, to give to [exit].
     * Does nothing while no key is timed.
     */
    fun enter(phase: Phase): Phase {
        if (!active) return phase
        val previous = current
        charge()
        current = phase
        return previous
    }

    /**
     * The phase entered last ends and the time goes back to [previous]. Returns how long that phase
     * ran since it was entered or last resumed (for a call with nothing inside it: the whole call).
     */
    fun exit(previous: Phase): Long {
        if (!active) return 0L
        val segment = charge()
        current = previous
        return segment
    }

    /** Runs [block] with its time charged to [phase] (minus the phases inside it). */
    inline fun <T> measure(phase: Phase, block: () -> T): T {
        if (!active) return block()
        val previous = enter(phase)
        try {
            return block()
        } finally {
            exit(previous)
        }
    }

    /** Runs [block], one call to the editor connection: a read ([read]) or an edit; counted and timed. */
    inline fun <T> editorCall(read: Boolean, block: () -> T): T {
        if (!active) return block()
        val previous = enter(if (read) Phase.IC_READ else Phase.COMMIT)
        try {
            return block()
        } finally {
            noteEditorCall(read, exit(previous))
        }
    }

    /** Counts one editor call that took [nanos]. Public only for [editorCall]. */
    fun noteEditorCall(read: Boolean, nanos: Long) {
        if (read) reads++ else writes++
        if (nanos > slowestCall) slowestCall = nanos
    }

    /** The time charged to [phase] in the last key, in nanoseconds. */
    fun nanos(phase: Phase): Long = spent[phase.ordinal]

    /** The last key's whole time, from [start] to [stop], in nanoseconds. */
    val total: Long get() = totalNanos

    /** Editor reads in the last key. */
    val editorReads: Int get() = reads

    /** Editor edits in the last key. */
    val editorWrites: Int get() = writes

    /** The slowest single editor call of the last key, in nanoseconds. */
    val slowestEditorCall: Long get() = slowestCall

    /** Charges the time since the last charge to the current phase; returns it. */
    private fun charge(): Long {
        val now = clock.nanos()
        val segment = now - since
        spent[current.ordinal] += segment
        since = now
        return segment
    }

    private companion object {
        val PHASES = Phase.entries
    }
}
