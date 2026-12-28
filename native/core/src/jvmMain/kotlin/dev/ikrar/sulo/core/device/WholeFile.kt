package dev.ikrar.sulo.core.device

import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal const val HALF_WRITTEN = ".tmp"

/** Written beside [target] first, then given its name, so a process that dies halfway leaves the old file whole. */
internal fun <T> writeWhole(target: File, write: (OutputStream) -> T): T {
    val half = File(target.path + HALF_WRITTEN)
    target.parentFile.mkdirs()
    try {
        val result = FileOutputStream(half).use { out -> write(out).also { out.flush(); out.fd.sync() } }
        Files.move(half.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        return result
    } finally {
        half.delete()
    }
}
