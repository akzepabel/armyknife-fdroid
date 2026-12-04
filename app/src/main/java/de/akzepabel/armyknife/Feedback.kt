package de.akzepabel.armyknife

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.net.toUri
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

/** The only address used by the app's voluntary mail actions. */
object Feedback {
    const val ADDRESS = "app@akzepabel.de"

    fun version(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    fun feedbackBody(context: Context): String = MailBodies.feedback(
        context.getString(R.string.mail_app_version), version(context),
        context.getString(R.string.mail_android_version), Build.VERSION.RELEASE,
    )

    fun errorBody(context: Context, section: String, entry: String, language: String): String = MailBodies.error(
        context.getString(R.string.mail_table), section,
        context.getString(R.string.mail_entry), entry.take(200),
        context.getString(R.string.mail_app_version), version(context),
        context.getString(R.string.mail_language), language,
        context.getString(R.string.mail_description),
    )

    /** ACTION_SENDTO limits the chooser to mail apps; the user sends the draft there. */
    fun mail(context: Context, subject: String, body: String): Boolean = runCatching {
        context.startActivity(Intent(Intent.ACTION_SENDTO, "mailto:$ADDRESS".toUri())
            .putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, body)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}

internal object MailBodies {
    fun feedback(versionLabel: String, version: String, androidLabel: String, android: String) =
        "$versionLabel: $version\n$androidLabel: $android"

    fun error(tableLabel: String, table: String, entryLabel: String, entry: String,
              versionLabel: String, version: String, languageLabel: String, language: String,
              descriptionLabel: String) =
        "$tableLabel: $table\n$entryLabel: $entry\n$versionLabel: $version\n$languageLabel: $language\n$descriptionLabel: "
}

/** Writes only app-private files, keeps the newest five, and bounds each file to 64 KiB. */
class CrashLogStore(private val directory: File) {
    companion object { const val MAX_FILES = 5; const val MAX_BYTES = 64 * 1024 }
    private fun files() = directory.listFiles { file -> file.name.matches(Regex("crash-\\d+-\\d+\\.txt")) }
        ?.sortedBy { it.name }.orEmpty()

    fun newest(): File? = files().lastOrNull()
    fun clear() { files().forEach(File::delete) }

    @Synchronized fun write(content: String) {
        directory.mkdirs()
        val bytes = content.toByteArray(Charsets.UTF_8)
        val bounded = if (bytes.size <= MAX_BYTES) bytes else {
            var end = MAX_BYTES
            while (end > 0 && bytes[end].toInt() and 0xc0 == 0x80) end--
            bytes.copyOfRange(0, end)
        }
        val file = File(directory, "crash-${System.currentTimeMillis().toString().padStart(13, '0')}-${System.nanoTime().toULong().toString().padStart(20, '0')}.txt")
        file.writeBytes(bounded)
        files().dropLast(MAX_FILES).forEach(File::delete)
    }
}

fun installCrashLogger(context: Context) {
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    val store = CrashLogStore(File(context.filesDir, "crashes"))
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        try {
            val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
            store.write("App version: ${Feedback.version(context)}\nAndroid version: ${Build.VERSION.RELEASE}\n" +
                "Device model: ${Build.MANUFACTURER} ${Build.MODEL}\nTime: ${Instant.now()}\n\n$trace")
        } catch (_: Throwable) { /* Never obstruct the system's crash handler. */ }
        previous?.uncaughtException(thread, error)
    }
}
