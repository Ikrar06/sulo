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

/** Another sky's pictures, read from [folder] on the phone. Without a folder, or where one cannot be read, the ordinary sky stands. */
class SkyPictures(private val folder: File?) {
    private val theme = SkyTheme(folder?.listFiles().orEmpty().filter { it.extension == "webp" }.map { it.nameWithoutExtension }.toSet())
    private val read = LruCache<String, ImageBitmap>(2)

    fun of(surface: SkySurface, mood: SkyMood): ImageBitmap? {
        val name = theme.picture(surface, mood) ?: return null
        read.get(name)?.let { return it }
        return BitmapFactory.decodeFile(File(folder, "$name.webp").path)?.asImageBitmap()?.also { read.put(name, it) }
    }
}

val LocalSkyPictures = staticCompositionLocalOf { SkyPictures(null) }
