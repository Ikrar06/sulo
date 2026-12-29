package dev.ikrar.sulo.core.device

import dev.ikrar.sulo.core.platform.FileUpload
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private val MEDIA_TYPE = Regex("[A-Za-z0-9.+-]{1,60}/[A-Za-z0-9.+-]{1,100}")

@OptIn(ExperimentalUuidApi::class)
private fun newBoundary(): String = "sulo" + Uuid.random().toHexString()

/** What goes around the picked file; the file itself is never held in memory. */
internal class MultipartForm(upload: FileUpload, private val boundary: String = newBoundary()) {
    val contentType: String get() = "multipart/form-data; boundary=$boundary"

    val head: ByteArray = buildString {
        line("--$boundary")
        line("Content-Disposition: form-data; name=\"${quoted(upload.fileField)}\"; filename=\"${quoted(upload.file.name)}\"")
        line("Content-Type: ${upload.file.type.takeIf(MEDIA_TYPE::matches) ?: "application/octet-stream"}")
        line("")
    }.encodeToByteArray()

    val tail: ByteArray = buildString {
        line("")
        for (field in upload.fields) {
            line("--$boundary")
            line("Content-Disposition: form-data; name=\"${quoted(field.name)}\"")
            line("")
            line(field.value)
        }
        line("--$boundary--")
    }.encodeToByteArray()

    val length: Long = head.size + upload.file.size + tail.size

    private fun StringBuilder.line(text: String) = append(text).append("\r\n")

    /** As browsers write it, so that a name cannot begin a header of its own. */
    private fun quoted(text: String): String = text.replace("\r", "%0D").replace("\n", "%0A").replace("\"", "%22")
}
