package dev.ikrar.sulo.coba

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** One leaning sheet per kind of file, from the Figma set "Ikon/Berkas"; the PDF is [Icons.file]. They keep their own colours. */
object FileIcons {
    private const val PAGE = "M14.0577 5.94032L33.4509 3.90202C35.3405 3.70341 37.099 5.1274 37.2976 7.01699L39.9631 32.3773C40.423 36.7532 37.219 40.7098 32.8431 41.1697L17.9253 42.7376C13.5494 43.1976 9.59281 39.9936 9.13289 35.6177L6.93779 14.7327C6.47786 10.3568 9.68184 6.40025 14.0577 5.94032Z"
    private val white = SolidColor(Color.White)

    private fun page(name: String, top: Color, bottom: Color, width: Float, lines: String, fill: String? = null): ImageVector {
        val builder = ImageVector.Builder(name, 44.dp, 44.dp, 48f, 48f).addPath(
            addPathNodes(PAGE),
            fill = Brush.linearGradient(listOf(top, bottom), Offset(15.05f, 5.84f), Offset(31.95f, 42.27f)),
            stroke = white,
            strokeLineWidth = 2f,
        )
        if (fill != null) builder.addPath(addPathNodes(fill), fill = white)
        return builder.addPath(
            addPathNodes(lines),
            stroke = white,
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
    }

    val document = page(
        "document", Color(0xFF8CC0FF), Color(0xFF2F6FE6), 3f,
        "M14.8148 17.9269L23.7655 16.9861M15.4943 24.3913L31.4066 22.7188M16.1737 30.8557L29.1025 29.4968",
    )

    val slides = page(
        "slides", Color(0xFFFFD773), Color(0xFFE08A00), 2.6f,
        "M23.9208 28.0304L24.3911 32.5057M19.9158 32.9761L28.8665 32.0353M14.3175 17.9791L31.2244 16.2021L32.3742 27.1419L15.4673 28.9189L14.3175 17.9791Z",
    )

    val spreadsheet = page(
        "spreadsheet", Color(0xFF7ADBAC), Color(0xFF168F5C), 2.6f,
        "M15.4943 24.3912L31.4066 22.7188M22.7187 16.5933L24.1821 30.5166M14.7626 17.4296L30.6749 15.7571L32.1383 29.6804L16.226 31.3529L14.7626 17.4296Z",
    )

    val picture = page(
        "picture", Color(0xFFC3A8FF), Color(0xFF6C48E0), 2.4f,
        "M15.7288 31.4051L20.912 23.3191L25.3604 27.3763L28.0304 24.0791L33.1329 29.5759L15.7288 31.4051Z",
        fill = "M15.7288 31.4051L20.912 23.3191L25.3604 27.3763L28.0304 24.0791L33.1329 29.5759L15.7288 31.4051ZM28.0885 19.8499C29.5715 19.694 30.6474 18.3655 30.4915 16.8825C30.3356 15.3995 29.0071 14.3236 27.5241 14.4795C26.0411 14.6354 24.9652 15.9639 25.1211 17.4469C25.277 18.9299 26.6055 20.0058 28.0885 19.8499Z",
    )

    val other = page(
        "other", Color(0xFFB9C6DB), Color(0xFF64779B), 4.4f,
        "M16.4888 24.2867L16.5087 24.2847M23.4504 23.555L23.4703 23.553M30.4121 22.8233L30.432 22.8213",
    )
}
