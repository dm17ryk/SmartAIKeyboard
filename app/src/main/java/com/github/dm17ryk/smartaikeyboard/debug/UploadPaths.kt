package com.github.dm17ryk.smartaikeyboard.debug

/**
 * Where uploads go in the debug repository (#231): one folder per install ([InstallId]), not per
 * phone model. The model and app version are inside each log file instead. Pure, tested on the JVM.
 */
object UploadPaths {
    private val UNSAFE = Regex("[^A-Za-z0-9_-]")

    /** A log file: `logs/<install id>/<day>/<file name>`, [day] as yyyy-MM-dd. */
    fun log(installId: String, day: String, fileName: String): String = "logs/${safe(installId)}/$day/$fileName"

    /** A crash report: `crashes/<install id>/<file name>`. */
    fun crash(installId: String, fileName: String): String = "crashes/${safe(installId)}/$fileName"

    /** [part] with every character but letters, digits, `_` and `-` replaced by `_`, so it stays one folder. */
    fun safe(part: String): String = part.replace(UNSAFE, "_").ifEmpty { "_" }
}
