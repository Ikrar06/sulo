@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package dev.ikrar.sulo.core.device

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSDataReadingUncached
import platform.Foundation.NSDataWritingAtomic
import platform.Foundation.NSDataWritingFileProtectionCompleteUntilFirstUserAuthentication
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileProtectionCompleteUntilFirstUserAuthentication
import platform.Foundation.NSFileProtectionKey
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy
import platform.posix.rename

/** Something on the phone did not work now. It says which kind of thing, never what was in it. */
internal class PhoneTrouble(what: String) : IllegalStateException(what)

internal fun ByteArray.toData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }

internal fun NSData.toBytes(): ByteArray {
    val bytes = ByteArray(length.toInt())
    if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
    return bytes
}

private val files get() = NSFileManager.defaultManager

/** Makes [path] when it is not there. No backup includes it. Readable once the phone was unlocked after it started, so also in the background. */
internal fun openFolder(path: String): String {
    if (files.fileExistsAtPath(path)) return path
    val rights = mapOf<Any?, Any?>(NSFileProtectionKey to NSFileProtectionCompleteUntilFirstUserAuthentication)
    if (!files.createDirectoryAtPath(path, true, rights, null)) throw PhoneTrouble("cannot make the folder")
    if (!NSURL.fileURLWithPath(path, true).setResourceValue(true, NSURLIsExcludedFromBackupKey, null)) throw PhoneTrouble("cannot keep the folder out of backups")
    return path
}

internal fun namesIn(folder: String): List<String> {
    if (!files.fileExistsAtPath(folder)) return emptyList()
    return files.contentsOfDirectoryAtPath(folder, null)?.map { it as String } ?: throw PhoneTrouble("cannot open the folder")
}

internal fun isThere(path: String): Boolean = files.fileExistsAtPath(path)

/** Null when it is not there; a file that is there and cannot be read throws. */
internal fun readFile(path: String): ByteArray? {
    if (!isThere(path)) return null
    return NSData.dataWithContentsOfFile(path, NSDataReadingUncached, null)?.toBytes() ?: throw PhoneTrouble("cannot read")
}

/** Written beside [path] first, then given its name, so an app that dies halfway leaves the old file whole. */
internal fun writeFile(path: String, bytes: ByteArray) {
    val options = NSDataWritingAtomic or NSDataWritingFileProtectionCompleteUntilFirstUserAuthentication
    if (!bytes.toData().writeToFile(path, options, null)) throw PhoneTrouble("cannot write")
}

/** Takes the place of what was there, all at once. Both must lie in the app's own space. */
internal fun moveFile(from: String, to: String) {
    if (rename(from, to) != 0) throw PhoneTrouble("cannot move")
}

internal fun deleteFile(path: String) {
    if (!files.removeItemAtPath(path, null) && isThere(path)) throw PhoneTrouble("cannot delete")
}
