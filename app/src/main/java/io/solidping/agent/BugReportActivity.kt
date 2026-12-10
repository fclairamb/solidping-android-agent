package io.solidping.agent

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import io.solidping.agent.databinding.ActivityBugReportBinding
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.util.Locale
import java.util.UUID

/**
 * Shake-to-report, like the dashboard: a screenshot, a comment and the app's log. Sent to the
 * server's bug report API (`POST /api/mgmt/report`) when its public config offers it
 * (`bugReport.enabled`), by email otherwise.
 */
class BugReportActivity : AppCompatActivity() {
    private lateinit var binding: ActivityBugReportBinding
    private lateinit var config: AgentConfig
    private val main = Handler(Looper.getMainLooper())
    private var route: BugReportRoute? = null
    private val screenshotFile: File get() = File(reportsDir(this), SCREENSHOT_NAME)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBugReportBinding.inflate(layoutInflater)
        setContentView(binding.root)
        config = AgentConfig(this)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.cancel.setOnClickListener { finish() }
        binding.send.setOnClickListener { send() }

        val shot = screenshotFile
        if (shot.isFile) {
            binding.screenshot.setImageBitmap(BitmapFactory.decodeFile(shot.absolutePath))
        } else {
            binding.screenshot.visibility = View.GONE
            binding.includeScreenshot.visibility = View.GONE
            binding.includeScreenshot.isChecked = false
        }

        binding.via.setText(R.string.report_checking)
        binding.send.isEnabled = false
        val server = config.serverUrl
        Thread({
            val offered = serverOffersReports(server)
            main.post { showRoute(BugReport.route(offered)) }
        }, "bug-report-config").start()
    }

    private fun showRoute(r: BugReportRoute) {
        if (isFinishing) return
        route = r
        val host = Uri.parse(config.serverUrl).host ?: config.serverUrl
        binding.via.text = when (r) {
            BugReportRoute.SERVER -> getString(R.string.report_via_server, host)
            BugReportRoute.EMAIL -> getString(R.string.report_via_email, host, BugReport.SUPPORT_EMAIL)
        }
        binding.send.setText(if (r == BugReportRoute.SERVER) R.string.report_send else R.string.report_send_email)
        binding.send.isEnabled = true
    }

    private fun send() {
        val comment = binding.comment.text.toString()
        val withShot = binding.includeScreenshot.isChecked && screenshotFile.isFile
        val logLines = if (binding.includeLogs.isChecked) BugReport.lastLines(AgentState.logs()) else emptyList()
        if (route != BugReportRoute.SERVER) {
            sendByEmail(comment, withShot, logLines)
            return
        }
        binding.send.isEnabled = false
        binding.send.setText(R.string.report_sending)
        val server = config.serverUrl
        Thread({
            val error = try {
                postReport(server, comment, if (withShot) screenshotFile else null, logLines)
                null
            } catch (e: Exception) {
                Log.w(AgentService.LOG_TAG, "bug report failed", e)
                e.message ?: e.javaClass.simpleName
            }
            main.post {
                if (error == null) {
                    AgentState.log("bug report sent")
                    Toast.makeText(this, R.string.report_sent, Toast.LENGTH_LONG).show()
                    finish()
                } else {
                    Toast.makeText(this, getString(R.string.report_failed, error), Toast.LENGTH_LONG).show()
                    sendByEmail(comment, withShot, logLines)
                }
            }
        }, "bug-report-send").start()
    }

    private fun contextJson(logLines: List<String>) = BugReport.contextJson(
        appVersion = BuildConfig.VERSION_NAME,
        solidpingVersion = BuildConfig.SOLIDPING_VERSION,
        androidRelease = Build.VERSION.RELEASE,
        sdk = Build.VERSION.SDK_INT,
        device = AgentConfig.defaultName(),
        language = Locale.getDefault().toLanguageTag(),
        logLines = logLines,
    )

    /** `POST /api/mgmt/report`, multipart, as the dashboard sends it. Anonymous. */
    private fun postReport(server: String, comment: String, screenshot: File?, logLines: List<String>) {
        val boundary = "----solidping" + UUID.randomUUID().toString().replace("-", "")
        val body = ByteArrayOutputStream()
        fun field(name: String, value: String) {
            body.write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n".toByteArray())
            body.write(value.toByteArray())
            body.write("\r\n".toByteArray())
        }
        field("url", BugReport.REPORT_URL)
        field("comment", comment)
        field("context", contextJson(logLines))
        if (screenshot != null) {
            body.write(
                ("--$boundary\r\nContent-Disposition: form-data; name=\"screenshot\"; filename=\"screenshot.png\"\r\n" +
                    "Content-Type: image/png\r\n\r\n").toByteArray(),
            )
            body.write(screenshot.readBytes())
            body.write("\r\n".toByteArray())
        }
        body.write("--$boundary--\r\n".toByteArray())

        val conn = URI(server.trimEnd('/') + "/api/mgmt/report").toURL().openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = TIMEOUT_MILLIS
            conn.readTimeout = TIMEOUT_MILLIS
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            conn.setFixedLengthStreamingMode(body.size())
            conn.outputStream.use { body.writeTo(it) }
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
        } finally {
            conn.disconnect()
        }
    }

    private fun sendByEmail(comment: String, withShot: Boolean, logLines: List<String>) {
        val dir = reportsDir(this)
        val uris = ArrayList<Uri>()
        if (withShot) uris += FileProvider.getUriForFile(this, authority(), screenshotFile)
        if (logLines.isNotEmpty()) {
            val logFile = File(dir, LOG_NAME).apply { writeText(logLines.joinToString("\n") + "\n") }
            uris += FileProvider.getUriForFile(this, authority(), logFile)
        }
        val body = BugReport.emailBody(
            comment = comment,
            appVersion = BuildConfig.VERSION_NAME,
            solidpingVersion = BuildConfig.SOLIDPING_VERSION,
            androidRelease = Build.VERSION.RELEASE,
            sdk = Build.VERSION.SDK_INT,
            device = AgentConfig.defaultName(),
            serverUrl = config.serverUrl,
        )
        val intent = Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
            type = if (uris.isEmpty()) "text/plain" else "*/*"
            putExtra(Intent.EXTRA_EMAIL, arrayOf(BugReport.SUPPORT_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.report_email_subject))
            putExtra(Intent.EXTRA_TEXT, body)
            when (uris.size) {
                0 -> Unit
                1 -> putExtra(Intent.EXTRA_STREAM, uris[0])
                else -> putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(intent, getString(R.string.report_title)))
            AgentState.log("bug report handed to the email app")
            finish()
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, getString(R.string.report_no_email_app, BugReport.SUPPORT_EMAIL), Toast.LENGTH_LONG).show()
            binding.send.isEnabled = true
        }
    }

    private fun authority() = "$packageName.reports"

    companion object {
        private const val SCREENSHOT_NAME = "screenshot.png"
        private const val LOG_NAME = "agent-log.txt"
        private const val TIMEOUT_MILLIS = 10_000

        /** Shared with the email app through the FileProvider (res/xml/file_paths.xml). */
        fun reportsDir(context: Context): File = File(context.cacheDir, "reports").apply { mkdirs() }

        /** Opens the report screen over a screenshot already written by the caller. */
        fun open(context: Context, screenshotPng: ByteArray?) {
            val file = File(reportsDir(context), SCREENSHOT_NAME)
            if (screenshotPng != null) file.writeBytes(screenshotPng) else file.delete()
            context.startActivity(Intent(context, BugReportActivity::class.java))
        }

        /**
         * Whether the server's public config (`GET /api/v1/config`) offers bug reports. Null when
         * it cannot be read: an old server, no network.
         */
        fun serverOffersReports(server: String): Boolean? = try {
            val conn = URI(server.trimEnd('/') + "/api/v1/config").toURL().openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = TIMEOUT_MILLIS
                conn.readTimeout = TIMEOUT_MILLIS
                if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                    null
                } else {
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    json.optJSONObject("bugReport")?.optBoolean("enabled", false) ?: false
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            null
        }
    }
}
