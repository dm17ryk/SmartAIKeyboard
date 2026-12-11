package com.github.dm17ryk.smartaikeyboard.feedback

/**
 * Reads the crashing thread's frames from a native crash's tombstone (#241): the protobuf Android 12+
 * gives through ApplicationExitInfo.getTraceInputStream() (debuggerd's tombstone.proto). Only code
 * and addresses are kept: the signal, the fault address and each frame's library, function and
 * offset. The command line, abort message, thread names, registers, memory, open files and log
 * lines in the tombstone are skipped. Pure logic, so it is tested on the JVM.
 */
object Tombstone {
    /** Frames kept; deeper ones are counted, not kept. */
    const val MAX_FRAMES = 200
    /** The trace is cut to this many characters. */
    const val MAX_CHARS = 64 * 1024

    // Field numbers in tombstone.proto.
    private const val TOMBSTONE_TID = 6
    private const val TOMBSTONE_SIGNAL = 10
    private const val TOMBSTONE_THREADS = 16
    private const val SIGNAL_NAME = 2
    private const val SIGNAL_CODE_NAME = 4
    private const val SIGNAL_HAS_FAULT_ADDRESS = 8
    private const val SIGNAL_FAULT_ADDRESS = 9
    private const val MAP_KEY = 1
    private const val MAP_VALUE = 2
    private const val THREAD_ID = 1
    private const val THREAD_BACKTRACE = 4
    private const val FRAME_REL_PC = 1
    private const val FRAME_FUNCTION_NAME = 4
    private const val FRAME_FUNCTION_OFFSET = 5
    private const val FRAME_FILE_NAME = 6

    /** One frame of a backtrace. */
    data class Frame(val relPc: Long, val function: String, val offset: Long, val file: String)

    /**
     * The crashing thread's frames as debuggerd prints them, under a line naming the signal;
     * empty when [bytes] hold no backtrace (or are not a tombstone). A tombstone cut short is read
     * as far as it goes.
     */
    fun trace(bytes: ByteArray): String {
        val tombstone = try {
            fields(bytes)
        } catch (e: IllegalArgumentException) {
            return ""
        }
        val tid = tombstone.firstOrNull { it.number == TOMBSTONE_TID }?.varint
        val threads = tombstone.filter { it.number == TOMBSTONE_THREADS }.mapNotNull { entry -> threadOf(entry.bytes) }
        val crashing = threads.firstOrNull { it.first == tid } ?: threads.firstOrNull() ?: return ""
        val frames = crashing.second
        if (frames.isEmpty()) return ""
        val signal = tombstone.firstOrNull { it.number == TOMBSTONE_SIGNAL }?.bytes?.let { signalLine(it) }
        val lines = listOfNotNull(signal, "crashing thread") +
            frames.take(MAX_FRAMES).mapIndexed { i, f -> "    " + format(i, f) } +
            (if (frames.size > MAX_FRAMES) listOf("    ... ${frames.size - MAX_FRAMES} more") else emptyList())
        return CrashDump.head(lines.joinToString("\n"), Int.MAX_VALUE, MAX_CHARS)
    }

    /** "#03 pc 000000000004e1a4  /data/app/.../libllama.so (llama_decode+36)". */
    fun format(index: Int, frame: Frame): String {
        val where = when {
            frame.function.isEmpty() -> ""
            frame.offset > 0 -> " (${frame.function}+${frame.offset})"
            else -> " (${frame.function})"
        }
        return "#%02d pc %016x  %s%s".format(index, frame.relPc, frame.file, where)
    }

    /** "signal SIGSEGV (SEGV_MAPERR), fault address 0x0". */
    private fun signalLine(bytes: ByteArray?): String? {
        val signal = bytes?.let { safeFields(it) } ?: return null
        val name = signal.firstOrNull { it.number == SIGNAL_NAME }?.text.orEmpty()
        if (name.isEmpty()) return null
        val code = signal.firstOrNull { it.number == SIGNAL_CODE_NAME }?.text.orEmpty()
        val hasFault = signal.firstOrNull { it.number == SIGNAL_HAS_FAULT_ADDRESS }?.varint == 1L
        // proto3 leaves a zero out, so a null-pointer crash has no address field: read it as 0x0.
        val fault = signal.firstOrNull { it.number == SIGNAL_FAULT_ADDRESS }?.varint ?: 0L
        return "signal $name" + (if (code.isEmpty()) "" else " ($code)") +
            (if (hasFault) ", fault address 0x${java.lang.Long.toHexString(fault)}" else "")
    }

    /** A threads map entry: the thread id and its frames; null when it is damaged. */
    private fun threadOf(entry: ByteArray?): Pair<Long, List<Frame>>? {
        val fields = entry?.let { safeFields(it) } ?: return null
        val thread = fields.firstOrNull { it.number == MAP_VALUE }?.bytes?.let { safeFields(it) } ?: return null
        val id = thread.firstOrNull { it.number == THREAD_ID }?.varint
            ?: fields.firstOrNull { it.number == MAP_KEY }?.varint ?: 0L
        val frames = thread.filter { it.number == THREAD_BACKTRACE }.mapNotNull { f -> f.bytes?.let { frameOf(it) } }
        return id to frames
    }

    private fun frameOf(bytes: ByteArray): Frame? {
        val f = safeFields(bytes) ?: return null
        return Frame(
            relPc = f.firstOrNull { it.number == FRAME_REL_PC }?.varint ?: 0L,
            function = f.firstOrNull { it.number == FRAME_FUNCTION_NAME }?.text.orEmpty(),
            offset = f.firstOrNull { it.number == FRAME_FUNCTION_OFFSET }?.varint ?: 0L,
            file = f.firstOrNull { it.number == FRAME_FILE_NAME }?.text.orEmpty(),
        )
    }

    /** One field of a protobuf message: a number ([varint]) or bytes ([bytes]); fixed-size ones are skipped. */
    private class Field(val number: Int, val varint: Long?, val bytes: ByteArray?) {
        val text: String? get() = bytes?.toString(Charsets.UTF_8)
    }

    private fun safeFields(bytes: ByteArray): List<Field>? = try {
        fields(bytes)
    } catch (e: IllegalArgumentException) {
        null
    }

    /**
     * The fields of one protobuf message, in order. A message cut short gives the fields before the
     * cut; a wire type this reader does not know throws [IllegalArgumentException].
     */
    private fun fields(bytes: ByteArray): List<Field> {
        val out = mutableListOf<Field>()
        val reader = Reader(bytes)
        while (reader.more()) {
            val key = reader.varint() ?: break
            val number = (key ushr WIRE_BITS).toInt()
            when ((key and WIRE_MASK).toInt()) {
                WIRE_VARINT -> out += Field(number, reader.varint() ?: break, null)
                WIRE_FIXED64 -> if (!reader.skip(FIXED64_BYTES)) break
                WIRE_LENGTH -> {
                    val length = reader.varint() ?: break
                    out += Field(number, null, reader.bytes(length) ?: break)
                }
                WIRE_FIXED32 -> if (!reader.skip(FIXED32_BYTES)) break
                else -> throw IllegalArgumentException("wire type ${key and WIRE_MASK}")
            }
        }
        return out
    }

    /** Reads protobuf varints and byte runs; each returns null (or false) when the bytes run out. */
    private class Reader(private val bytes: ByteArray) {
        private var at = 0

        fun more() = at < bytes.size

        fun varint(): Long? {
            var value = 0L
            var shift = 0
            while (at < bytes.size && shift < Long.SIZE_BITS) {
                val b = bytes[at++].toInt()
                value = value or ((b and VARINT_DATA).toLong() shl shift)
                if (b and VARINT_MORE == 0) return value
                shift += VARINT_STEP
            }
            return null
        }

        fun bytes(length: Long): ByteArray? {
            if (length < 0 || length > bytes.size - at) return null
            return bytes.copyOfRange(at, at + length.toInt()).also { at += length.toInt() }
        }

        fun skip(n: Int): Boolean {
            if (n > bytes.size - at) return false
            at += n
            return true
        }
    }

    private const val WIRE_BITS = 3
    private const val WIRE_MASK = 7L
    private const val WIRE_VARINT = 0
    private const val WIRE_FIXED64 = 1
    private const val WIRE_LENGTH = 2
    private const val WIRE_FIXED32 = 5
    private const val FIXED64_BYTES = 8
    private const val FIXED32_BYTES = 4
    private const val VARINT_DATA = 0x7f
    private const val VARINT_MORE = 0x80
    private const val VARINT_STEP = 7
}
