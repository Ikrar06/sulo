package dev.ikrar.sulo.coba

import java.io.File
import androidx.core.content.FileProvider
import androidx.compose.runtime.staticCompositionLocalOf
import android.webkit.MimeTypeMap
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.OpenableColumns
import androidx.core.content.IntentCompat
import dev.ikrar.sulo.shared.CalendarEvent
import dev.ikrar.sulo.shared.PickedFile

private fun Context.start(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
}

/** False when no app on the phone can open it. */
fun Context.openPage(link: String): Boolean = start(Intent(Intent.ACTION_VIEW, Uri.parse(link)))

/**
 * For a page that must not be caught by an app: a subscription can only be added on Google Calendar's own website,
 * and its app would open the link without saying so.
 */
fun Context.openInBrowser(link: String): Boolean =
    start(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER).setData(Uri.parse(link))) || openPage(link)

/** Puts an address on the clipboard, after the student's own tap. */
fun Context.copy(address: String) =
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(address, address))

/** The calendar app's own "new event" screen, filled in; it needs no permission. Google's page when there is no such app. */
fun Context.addToCalendar(event: CalendarEvent): Boolean {
    val insert = Intent(Intent.ACTION_INSERT)
        .setData(CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.startAt * 1_000)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.endAt * 1_000)
        .putExtra(CalendarContract.Events.TITLE, event.title)
        .putExtra(CalendarContract.Events.DESCRIPTION, event.notes)
    return start(insert) || openPage(event.google)
}

/** Another app shared something to Sulo. Not when the phone only brings back an old start from its list of recent apps. */
val Intent.isShare: Boolean
    get() = (action == Intent.ACTION_SEND || action == Intent.ACTION_SEND_MULTIPLE) && flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0

/**
 * The files another app shared, for which it gave Sulo leave to read. Any app may write anything here, so an address
 * of Sulo's own, or one that is no shared file at all, is left out: Sulo could read its own private files for a stranger.
 */
fun Context.sharedFiles(intent: Intent): List<Uri> {
    val all = try {
        if (intent.action == Intent.ACTION_SEND) listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        else IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty().filterNotNull()
    } catch (_: RuntimeException) {
        // Something that cannot even be unpacked.
        emptyList()
    }
    return all.filter { it.scheme == ContentResolver.SCHEME_CONTENT && !isOwn(it) }.distinct()
}

/** "10@name" is the same provider, asked for another user of the phone. */
private fun Context.isOwn(uri: Uri): Boolean {
    val name = uri.authority?.substringAfterLast('@') ?: return true
    return packageManager.resolveContentProvider(name, 0)?.packageName == packageName
}

/**
 * Name and size of a file from the system's picker; it needs no permission. Off the main thread: a file in Drive or
 * another cloud may have to ask its app first. Without a size the file could not be opened.
 */
fun Context.readPicked(uri: Uri): PickedFile {
    var name = uri.lastPathSegment.orEmpty()
    // What the phone calls its kind; without one, SIKOLA goes by the name.
    val type = runCatching { contentResolver.getType(uri) }.getOrNull().orEmpty()
    return try {
        var size: Long? = null
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { row ->
            if (row.moveToFirst()) {
                row.getString(0)?.let { name = it }
                if (!row.isNull(1)) size = row.getLong(1)
            }
        }
        // Some apps leave the size out; the open file knows it, or says -1.
        val opened = size ?: contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }?.takeIf { it >= 0 }
        PickedFile(name, opened, type, uri.toString())
    } catch (_: Exception) {
        // The app holding the file may answer with anything, and all of it means the same here.
        PickedFile(name, null, type, uri.toString())
    }
}

/** Opens a saved material in the student's own app for it, which gets that one file to read and nothing else. False: no app here can. */
fun Context.openSaved(file: File, name: String): Boolean {
    val kind = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension) ?: "application/octet-stream"
    // The folder's own name for it says nothing to a reader.
    val shown = if (name.endsWith(".${file.extension}", ignoreCase = true)) name else "$name.${file.extension}"
    val address = FileProvider.getUriForFile(this, "$packageName.materi", file, shown)
    return start(Intent(Intent.ACTION_VIEW).setDataAndType(address, kind).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

/** Where a tap on a saved material goes. Null in the trial, which has no files. */
val LocalSavedFile = staticCompositionLocalOf<(suspend (fileId: String) -> File?)?> { null }
