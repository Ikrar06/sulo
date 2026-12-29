package dev.ikrar.sulo.coba

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.ikrar.sulo.shared.SkyMood
import dev.ikrar.sulo.shared.SkySurface
import dev.ikrar.sulo.shared.SkyTheme
import java.io.File

/** Another sky's pictures, "hari-terang" and so on, in [files] on the phone. Without any, or where one cannot be read, the ordinary sky stands. */
class SkyPictures(val files: Map<String, File> = emptyMap()) {
    private val theme = SkyTheme(files.keys)
    private val read = LruCache<String, ImageBitmap>(2)

    fun of(surface: SkySurface, mood: SkyMood): ImageBitmap? {
        val name = theme.picture(surface, mood) ?: return null
        read.get(name)?.let { return it }
        return BitmapFactory.decodeFile(files.getValue(name).path)?.asImageBitmap()?.also { read.put(name, it) }
    }
}

val LocalSkyPictures = staticCompositionLocalOf { SkyPictures() }
