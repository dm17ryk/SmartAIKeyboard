package com.github.dm17ryk.smartaikeyboard.debug

import java.io.File

/**
 * The debug log files waiting on the phone, in [dir] (files/debug/pending): `<stamp>.jsonl.part`
 * while one is written, `<stamp>.jsonl` once it is finished. The stamp starts with the date and
 * time, so the names sort oldest first. Together they stay under [MAX_BYTES] (#231).
 *
 * Uses only java.io, so it is tested on the JVM. Not thread-safe: [DebugLog] calls it on its
 * writer thread only.
 */
class PendingLogs(val dir: File) {

    /**
     * The file a new log starts in, named after [stamp]. The oldest files are deleted first, so the
     * ones left and the new one (up to [fileBytes]) fit in [MAX_BYTES]. The file is not created here.
     */
    fun startFile(stamp: String, fileBytes: Long): File {
        dir.mkdirs()
        val listed = logFiles()
        val drop = toDrop(listed.map { it.name to it.length() }, MAX_BYTES - fileBytes).toSet()
        listed.filter { it.name in drop }.forEach { it.delete() }
        return File(dir, "$stamp$LOG$PART")
    }

    /** Marks every file being written as finished, and returns all the finished ones, oldest first. */
    fun finishAll(): List<File> {
        dir.listFiles().orEmpty().filter { it.name.endsWith(PART) }.forEach { part ->
            part.renameTo(File(dir, part.name.removeSuffix(PART)))
        }
        return dir.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(LOG) }.sortedBy { it.name }
    }

    /** Deletes every log file waiting here, finished or not; returns how many went. */
    fun deleteAll(): Int = dir.listFiles().orEmpty().filter { it.isFile }.count { it.delete() }

    /** The log files here, finished or being written, oldest first. */
    fun logFiles(): List<File> =
        dir.listFiles().orEmpty().filter { it.isFile && (it.name.endsWith(LOG) || it.name.endsWith(LOG + PART)) }
            .sortedBy { it.name }

    companion object {
        /** The most the waiting logs may take on the phone together. */
        const val MAX_BYTES = 10L * 1024 * 1024
        private const val LOG = ".jsonl"
        private const val PART = ".part"

        /**
         * Which of [files] (name to size in bytes) to delete so the rest take at most [budget]
         * bytes: the oldest first, by name. Nothing when they already fit.
         */
        fun toDrop(files: List<Pair<String, Long>>, budget: Long): List<String> {
            var total = files.sumOf { it.second }
            val drop = mutableListOf<String>()
            for ((name, bytes) in files.sortedBy { it.first }) {
                if (total <= budget) break
                drop += name
                total -= bytes
            }
            return drop
        }
    }
}
