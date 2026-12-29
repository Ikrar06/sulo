package dev.ikrar.sulo.coba

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.ikrar.sulo.shared.Mascot
import dev.ikrar.sulo.shared.SkyMood
import dev.ikrar.sulo.shared.live.NoticeCard
import dev.ikrar.sulo.shared.live.NoticeTile
import dev.ikrar.sulo.shared.still

/** The pictures of a notification, drawn on the phone itself. */
class NoticePictures(context: Context) {
    private val resources: Resources = context.resources
    private val letters: Typeface = resources.getFont(R.font.instrument_sans)

    /** The course's initials, as beside its name in Sulo. */
    fun tile(tile: NoticeTile): Bitmap {
        val picture = Bitmap.createBitmap(TILE, TILE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        val (top, bottom) = Fixed.tileColors(tile.color)
        val ground = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, 0f, 0f, TILE.toFloat(), top.toArgb(), bottom.toArgb(), Shader.TileMode.CLAMP) }
        canvas.drawRoundRect(0f, 0f, TILE.toFloat(), TILE.toFloat(), TILE * 0.34f, TILE * 0.34f, ground)
        val ink = ink(TILE * 0.4f, WHITE).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(tile.initials, TILE / 2f, TILE / 2f - (ink.ascent() + ink.descent()) / 2, ink)
        return picture
    }

    /** The sky of the hour with Sulo in it, and for a deadline its time. */
    fun card(card: NoticeCard): Bitmap {
        val picture = Bitmap.createBitmap(WIDE, HIGH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        val sky = skyOf(card.sky)
        canvas.drawBitmap(sky, null, Rect(0, 0, WIDE, HIGH), Paint(Paint.FILTER_BITMAP_FLAG))
        sky.recycle()
        val isAlone = card.clock.isEmpty()
        val unit = HIGH * MASCOT_PART / Mascot.TALL.toFloat()
        val foot = Offset(if (isAlone) WIDE / 2f else WIDE * 0.79f, HIGH * 0.93f)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(picture.asImageBitmap()), Size(WIDE.toFloat(), HIGH.toFloat())) {
            with(mascotPainter(resources)) { mascot(still(card.mood), foot, unit) }
        }
        if (!isAlone) {
            val color = if (card.sky.dark) WHITE else Fixed.nameInk.toArgb()
            canvas.drawText(card.clock, WIDE * 0.055f, HIGH * 0.72f, ink(HIGH * 0.32f, color).apply { letterSpacing = -0.04f })
            canvas.drawText(card.day, WIDE * 0.058f, HIGH * 0.89f, ink(HIGH * 0.105f, color))
        }
        return picture
    }

    private fun ink(size: Float, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = letters
        textSize = size
        this.color = color
        // One file holds every weight. Set after the typeface, which it changes.
        fontVariationSettings = "'wght' 700"
    }

    /** The strip of the tall sky where the clouds begin. */
    private fun skyOf(mood: SkyMood): Bitmap {
        val id = when (mood) {
            SkyMood.MORNING, SkyMood.MORNING_DARK -> R.drawable.sky_detail_morning
            SkyMood.NOON, SkyMood.NOON_DARK -> R.drawable.sky_detail_noon
            SkyMood.AFTERNOON, SkyMood.AFTERNOON_DARK -> R.drawable.sky_detail_afternoon
            SkyMood.NIGHT -> R.drawable.sky_detail_night
        }
        return resources.openRawResource(id).use { stream ->
            @Suppress("DEPRECATION")
            val whole = checkNotNull(BitmapRegionDecoder.newInstance(stream, false))
            try {
                val high = whole.width * HIGH / WIDE
                val top = (whole.height * SKY_FROM).toInt()
                whole.decodeRegion(Rect(0, top, whole.width, top + high), BitmapFactory.Options())
            } finally {
                whole.recycle()
            }
        }
    }

    private companion object {
        const val WHITE = -1
        const val TILE = 144

        /** A little wider than two to one, which phones show without cutting. */
        const val WIDE = 1032
        const val HIGH = 480
        const val MASCOT_PART = 0.78f
        const val SKY_FROM = 0.46f
    }
}
