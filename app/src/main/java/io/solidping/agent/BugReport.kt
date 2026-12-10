package io.solidping.agent

// Pure parts of the bug report: what is sent and where. The network and the email intent are in
// BugReportActivity.

/** Where a report goes. */
enum class BugReportRoute { SERVER, EMAIL }

object BugReport {
    const val SUPPORT_EMAIL = "support@solidping.io"

    /** The URL field the server requires: the app, since there is no page. */
    const val REPORT_URL = "android-app://io.solidping.agent"

    /** Log lines sent with a report: enough to see what happened, small enough for an issue. */
    const val MAX_LOG_LINES = 200

    /** The server's bug report API when its public config offers it, email otherwise. */
    fun route(serverOffersReports: Boolean?): BugReportRoute =
        if (serverOffersReports == true) BugReportRoute.SERVER else BugReportRoute.EMAIL

    /** The last [max] lines of the app's log. */
    fun lastLines(logs: String, max: Int = MAX_LOG_LINES): List<String> =
        logs.lines().filter { it.isNotEmpty() }.takeLast(max)

    /**
     * The `context` field of `POST /api/mgmt/report`, in the shape the dashboard sends. The log
     * rides in `recentErrors`, which the server renders as a code block in the issue.
     */
    fun contextJson(
        appVersion: String,
        solidpingVersion: String,
        androidRelease: String,
        sdk: Int,
        device: String,
        language: String,
        logLines: List<String>,
    ): String = buildString {
        append('{')
        append("\"userAgent\":").append(quote("SolidPing Agent Android $appVersion (agent $solidpingVersion; $device)"))
        append(",\"platform\":").append(quote("Android $androidRelease (API $sdk)"))
        append(",\"language\":").append(quote(language))
        append(",\"build\":").append(quote(appVersion))
        if (logLines.isNotEmpty()) {
            append(",\"recentErrors\":[")
            logLines.forEachIndexed { i, line ->
                if (i > 0) append(',')
                append(quote(line))
            }
            append(']')
        }
        append('}')
    }

    /** The email body: the comment, then the facts the server API would have received. */
    fun emailBody(
        comment: String,
        appVersion: String,
        solidpingVersion: String,
        androidRelease: String,
        sdk: Int,
        device: String,
        serverUrl: String,
    ): String = buildString {
        append(comment.trim().ifEmpty { "(no comment)" })
        append("\n\n--\n")
        append("App: SolidPing Agent Android $appVersion\n")
        append("Agent: SolidPing $solidpingVersion\n")
        append("Device: $device, Android $androidRelease (API $sdk)\n")
        append("Server: $serverUrl\n")
    }

    /** A JSON string literal. */
    fun quote(s: String): String = buildString {
        append('"')
        for (c in s) {
            when {
                c == '"' -> append("\\\"")
                c == '\\' -> append("\\\\")
                c == '\n' -> append("\\n")
                c == '\r' -> append("\\r")
                c == '\t' -> append("\\t")
                c < ' ' -> append(String.format(java.util.Locale.ROOT, "\\u%04x", c.code))
                else -> append(c)
            }
        }
        append('"')
    }
}
