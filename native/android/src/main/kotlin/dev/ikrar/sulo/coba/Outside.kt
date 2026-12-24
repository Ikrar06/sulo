package dev.ikrar.sulo.coba

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.OpenableColumns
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

/**
 * Name and size of a file from the system's picker; it needs no permission. Off the main thread: a file in Drive or
 * another cloud may have to ask its app first. Without a size the file could not be opened.
 */
fun Context.readPicked(uri: Uri): PickedFile {
    var name = uri.lastPathSegment.orEmpty()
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
        PickedFile(name, opened)
    } catch (_: Exception) {
        // The app holding the file may answer with anything, and all of it means the same here.
        PickedFile(name, null)
    }
}
