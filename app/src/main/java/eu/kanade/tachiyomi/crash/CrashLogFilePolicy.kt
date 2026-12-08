package eu.kanade.tachiyomi.crash

/** File-name rules shared by log rotation, the log viewer and Clear logs. */
object CrashLogFilePolicy {

    private val crashPrefixes = listOf("inkumi_crash_", "houri_crash_")
    private val appPrefixes = listOf("inkumi_", "houri_")
    private const val LOG_SUFFIX = ".log"

    /** Structured crashes are the only files rotation and previous-crash pointers may consider. */
    fun isCrashLogFile(name: String): Boolean =
        crashPrefixes.any { name.startsWith(it) } && name.endsWith(LOG_SUFFIX)

    /** The files the in-app log viewer offers. */
    fun isVisibleLogFile(name: String): Boolean =
        appPrefixes.any { name.startsWith(it) } && name.endsWith(LOG_SUFFIX)

    /** The files Clear logs removes. */
    fun isClearableLogFile(name: String): Boolean = isVisibleLogFile(name)
}
