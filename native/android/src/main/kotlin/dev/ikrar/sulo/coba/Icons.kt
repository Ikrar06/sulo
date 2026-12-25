package dev.ikrar.sulo.coba

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Sulo's own line icons: 24 by 24, 2 wide, round ends. Always tinted where they are used. */
object Icons {
    private val ink = SolidColor(Color.Black)

    private fun icon(name: String, lines: List<String> = emptyList(), fills: List<String> = emptyList()): ImageVector {
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        lines.forEach {
            builder.addPath(
                addPathNodes(it),
                stroke = ink,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        fills.forEach { builder.addPath(addPathNodes(it), pathFillType = PathFillType.EvenOdd, fill = ink) }
        return builder.build()
    }

    val back = icon("back", listOf("M14.6 5.8L8.4 12L14.6 18.2"))
    val more = icon(
        "more",
        fills = listOf(5.4, 12.0, 18.6).map { "M${it - 1.6} 12A1.6 1.6 0 1 1 ${it + 1.6} 12A1.6 1.6 0 1 1 ${it - 1.6} 12Z" },
    )
    val check = icon("check", listOf("M4.8 12.8L9.6 17.4L19.2 7"))
    val search = icon("search", listOf("M3.8 10.8A7 7 0 1 1 17.8 10.8A7 7 0 1 1 3.8 10.8Z", "M16 16L20.6 20.6"))
    val close = icon("close", listOf("M5.6 5.6L18.4 18.4M18.4 5.6L5.6 18.4"))
    val add = icon("add", listOf("M12 4.6V19.4M4.6 12H19.4"))
    val external = icon("external", listOf("M10.4 4.8H7.8A3.8 3.8 0 0 0 4 8.6V16.2A3.8 3.8 0 0 0 7.8 20H15.4A3.8 3.8 0 0 0 19.2 16.2V13.6", "M14.4 3.8H20.2V9.6M19.8 4.2L11.6 12.4"))
    val calendarAdd = icon("calendarAdd", listOf("M12 21H7A4 4 0 0 1 3 17V9A4 4 0 0 1 7 5H20.4A0.6 0.6 0 0 1 21 5.6V12", "M3.4 10.4H20.6M8 3V6.4M16 3V6.4", "M18 15.4V21.4M15 18.4H21"))
    val clock = icon("clock", listOf("M3 12A9 9 0 1 1 21 12A9 9 0 1 1 3 12Z", "M12 7.2V12.2L15.2 14.2"))
    val down = icon("down", listOf("M5.8 9.2L12 15.4L18.2 9.2"))
    val next = icon("next", listOf("M9.4 5.8L15.6 12L9.4 18.2"))
    val task = icon("task", listOf("M8.5 3H18.9A0.6 0.6 0 0 1 19.5 3.6V17A4 4 0 0 1 15.5 21H8.5A4 4 0 0 1 4.5 17V7A4 4 0 0 1 8.5 3Z", "M8.6 9.6L10.2 11.1L13 8M8.7 16H15.3"))
    val info = icon("info", listOf("M3 12A9 9 0 1 1 21 12A9 9 0 1 1 3 12Z", "M12 11.6V16.4"), listOf("M10.75 8A1.25 1.25 0 1 1 13.25 8A1.25 1.25 0 1 1 10.75 8Z"))
    val received = icon("received", listOf("M3 12A9 9 0 1 1 21 12A9 9 0 1 1 3 12Z", "M8 12.4L10.8 15L16 9.4"))

    val lock = icon(
        "lock",
        listOf(
            "M8.2 10H19A0.6 0.6 0 0 1 19.6 10.6V17.2A3.8 3.8 0 0 1 15.8 21H8.2A3.8 3.8 0 0 1 4.4 17.2V13.8A3.8 3.8 0 0 1 8.2 10Z",
            "M7.8 9.8V7.4A4.2 4.2 0 0 1 16.2 7.4V9.8",
        ),
        listOf("M10.6 15.5A1.4 1.4 0 1 1 13.4 15.5A1.4 1.4 0 1 1 10.6 15.5Z"),
    )
    val scan = icon("scan", listOf("M3.4 8V6.6C3.4 5.75 3.74 4.94 4.34 4.34C4.94 3.74 5.75 3.4 6.6 3.4H8M16 3.4H20C20.16 3.4 20.31 3.46 20.42 3.58C20.54 3.69 20.6 3.84 20.6 4V8M20.6 16V17.4C20.6 18.25 20.26 19.06 19.66 19.66C19.06 20.26 18.25 20.6 17.4 20.6H16M8 20.6H6.6C5.75 20.6 4.94 20.26 4.34 19.66C3.74 19.06 3.4 18.25 3.4 17.4V16"), listOf("M8.2 7.4H10.2C10.64 7.4 11 7.76 11 8.2V10.2C11 10.64 10.64 11 10.2 11H8.2C7.76 11 7.4 10.64 7.4 10.2V8.2C7.4 7.76 7.76 7.4 8.2 7.4Z", "M13.8 7.4H15.8C16.24 7.4 16.6 7.76 16.6 8.2V10.2C16.6 10.64 16.24 11 15.8 11H13.8C13.36 11 13 10.64 13 10.2V8.2C13 7.76 13.36 7.4 13.8 7.4Z", "M8.2 13H10.2C10.64 13 11 13.36 11 13.8V15.8C11 16.24 10.64 16.6 10.2 16.6H8.2C7.76 16.6 7.4 16.24 7.4 15.8V13.8C7.4 13.36 7.76 13 8.2 13Z", "M13.2 14.8C13.2 13.92 13.92 13.2 14.8 13.2C15.68 13.2 16.4 13.92 16.4 14.8C16.4 15.68 15.68 16.4 14.8 16.4C13.92 16.4 13.2 15.68 13.2 14.8Z"))
    val code = icon("code", listOf("M7 5H20.4C20.56 5 20.71 5.06 20.82 5.17C20.94 5.29 21 5.44 21 5.6V15C21 16.06 20.58 17.08 19.83 17.83C19.08 18.58 18.06 19 17 19H7C5.94 19 4.92 18.58 4.17 17.83C3.42 17.08 3 16.06 3 15V9C3 7.94 3.42 6.92 4.17 6.17C4.92 5.42 5.94 5 7 5Z", "M16 9.6V14.4"), listOf("M6.4 12C6.4 11.23 7.03 10.6 7.8 10.6C8.57 10.6 9.2 11.23 9.2 12C9.2 12.77 8.57 13.4 7.8 13.4C7.03 13.4 6.4 12.77 6.4 12Z", "M10.4 12C10.4 11.23 11.03 10.6 11.8 10.6C12.57 10.6 13.2 11.23 13.2 12C13.2 12.77 12.57 13.4 11.8 13.4C11.03 13.4 10.4 12.77 10.4 12Z"))

    val bell = icon("bell", listOf("M12 3C8.4 3 6 5.7 6 9.1V12.4L4.3 15.6C3.9 16.4 4.4 17.3 5.3 17.3H18.7C19.6 17.3 20.1 16.4 19.7 15.6L18 12.4V9.1C18 5.7 15.6 3 12 3Z", "M9.6 20.4C10.2 21.1 11 21.5 12 21.5S13.8 21.1 14.4 20.4"))
    val refresh = icon("refresh", listOf("M19.6 14.5A8 8 0 1 1 17.7 6.4L20.2 8.8M20.2 3.8V8.8H15.2"))

    /** Not in the Figma set: drawn to its rules. */
    val shield = icon("shield", listOf("M12 3L19.4 5.7V11.4C19.4 16 16.5 19.4 12 21C7.5 19.4 4.6 16 4.6 11.4V5.7Z", "M8.8 12L11.2 14.3L15.4 9.9"))
    val show = icon("show", listOf("M2.8 12C4.6 8 8 5.6 12 5.6S19.4 8 21.2 12C19.4 16 16 18.4 12 18.4S4.6 16 2.8 12Z", "M9.1 12A2.9 2.9 0 1 1 14.9 12A2.9 2.9 0 1 1 9.1 12Z"))
    val hide = icon("hide", listOf("M3 9.4C5 12.8 8.2 14.8 12 14.8S19 12.8 21 9.4M12 14.8V18.4M6.6 13.2L4.7 16M17.4 13.2L19.3 16"))

    /** One of the stars around the mascot, in a frame of 22 by 22. */
    val starPath: Path = PathParser().parsePathString("M12.7191 1.25037C12.7647 7.96021 14.46 10.3814 20.7496 12.7191C14.0398 12.7646 11.6186 14.4599 9.28091 20.7496C9.23537 14.0397 7.54004 11.6185 1.25043 9.28085C7.96027 9.23531 10.3814 7.53998 12.7191 1.25037Z").toPath()

    /** Not in the Figma set: drawn to its rules. */
    val edit = icon("edit", listOf("M4.2 19.8L5.2 15.4L15.9 4.7A2 2 0 0 1 18.7 4.7L19.3 5.3A2 2 0 0 1 19.3 8.1L8.6 18.8Z", "M13.8 6.8L17.2 10.2"))
    val today = icon(
        "today",
        listOf("M10.6 3.9L4.1 9.2C3.4 9.8 3 10.6 3 11.5V17.4C3 19.4 4.6 21 6.6 21H17.4C19.4 21 21 19.4 21 17.4V11.5C21 10.6 20.6 9.8 19.9 9.2L13.4 3.9C12.6 3.2 11.4 3.2 10.6 3.9Z"),
        listOf("M12.3 11.4C14 12.7 15 14 15 15.6A3 3 0 0 1 9 15.6C9 14.6 9.4 13.8 10.2 13.2C10.3 13.9 10.6 14.3 11 14.5C11 13.3 11.3 12.2 12.3 11.4Z"),
    )
    val tasks = icon(
        "tasks",
        listOf("M8.5 3H18.9A0.6 0.6 0 0 1 19.5 3.6V17A4 4 0 0 1 15.5 21H8.5A4 4 0 0 1 4.5 17V7A4 4 0 0 1 8.5 3Z", "M8.6 9.6L10.2 11.1L13 8M8.7 16H15.3"),
    )
    val calendar = icon(
        "calendar",
        listOf("M7 5H20.4A0.6 0.6 0 0 1 21 5.6V17A4 4 0 0 1 17 21H7A4 4 0 0 1 3 17V9A4 4 0 0 1 7 5Z", "M3.4 10.4H20.6M8 3V6.4M16 3V6.4"),
        listOf("M6.75 15.4A1.25 1.25 0 1 1 9.25 15.4A1.25 1.25 0 1 1 6.75 15.4Z", "M10.75 15.4A1.25 1.25 0 1 1 13.25 15.4A1.25 1.25 0 1 1 10.75 15.4Z"),
    )
    val courses = icon(
        "courses",
        listOf("M12 6.6C9.8 4.9 7 4.2 4.2 4.3C3.5 4.3 3 4.8 3 5.5V17.3C3 18 3.5 18.5 4.2 18.5C7 18.5 9.8 19.1 12 20.7C14.2 19.1 17 18.5 19.8 18.5C20.5 18.5 21 18 21 17.3V4.3C17.8 4.1 14.4 4.8 12 6.6Z", "M12 6.8V20.4"),
    )

    // The same four filled, for the tab that is open.
    val todayFilled = icon(
        "todayFilled",
        fills = listOf("M10 2.9L3.5 8.3C2.5 9.1 2 10.1 2 11.3V17A5 5 0 0 0 7 22H17A5 5 0 0 0 22 17V11.3C22 10.1 21.5 9.1 20.5 8.3L14 2.9C12.8 1.9 11.2 1.9 10 2.9ZM12.3 11.4C14 12.7 15 14 15 15.6A3 3 0 0 1 9 15.6C9 14.6 9.4 13.8 10.2 13.2C10.3 13.9 10.6 14.3 11 14.5C11 13.3 11.3 12.2 12.3 11.4Z"),
    )
    val tasksFilled = icon(
        "tasksFilled",
        fills = listOf("M8.5 2H19.9A0.6 0.6 0 0 1 20.5 2.6V17A5 5 0 0 1 15.5 22H8.5A5 5 0 0 1 3.5 17V7A5 5 0 0 1 8.5 2ZM7.92 10.43L10.25 12.61L13.83 8.78A1 1 0 0 0 12.37 7.42L10.15 9.79L9.28 8.97A1 1 0 0 0 7.92 10.43ZM8.7 17L15.3 17A1 1 0 0 0 15.3 15L8.7 15A1 1 0 0 0 8.7 17Z"),
    )
    val calendarFilled = icon(
        "calendarFilled",
        fills = listOf("M8 2A1 1 0 0 1 9 3V4H15V3A1 1 0 0 1 17 3V4H21.2A.8 .8 0 0 1 22 4.8V8.6H2V9A5 5 0 0 1 7 4V3A1 1 0 0 1 8 2Z", "M2 10.6H22V17A5 5 0 0 1 17 22H7A5 5 0 0 1 2 17ZM6.6 15.8A1.4 1.4 0 1 1 9.4 15.8A1.4 1.4 0 1 1 6.6 15.8ZM11 15.8A1.4 1.4 0 1 1 13.8 15.8A1.4 1.4 0 1 1 11 15.8Z"),
    )
    val coursesFilled = icon(
        "coursesFilled",
        fills = listOf("M10.4 6.5C8.4 5.1 6.1 4.4 3.5 4.4C2.7 4.4 2 5 2 5.9V17.9C2 18.7 2.6 19.4 3.5 19.4C5.9 19.4 8 19.8 9.9 20.8C10.4 21.1 11 20.8 11 20.2V7.6C11 7.1 10.8 6.8 10.4 6.5Z", "M13.6 6.5C15.9 4.9 18.6 4.2 21.4 4.2A.6 .6 0 0 1 22 4.8V17.9C22 18.7 21.4 19.4 20.5 19.4C18.1 19.4 16 19.8 14.1 20.8C13.6 21.1 13 20.8 13 20.2V7.6C13 7.1 13.2 6.8 13.6 6.5Z"),
    )

    /** The orange sheet beside a file's name; keeps its own colours, so it is never tinted. */
    val file: ImageVector = ImageVector.Builder("file", 44.dp, 44.dp, 44f, 44f)
        .addGroup(translationX = -4.597f, translationY = -2.356f)
        .addPath(
            addPathNodes("M17.4837 7.80182L35.2607 5.93337C36.9929 5.75132 38.6048 7.05664 38.7869 8.78877L41.2302 32.0357C41.6518 36.047 38.7148 39.6738 34.7036 40.0954L21.0289 41.5327C17.0177 41.9543 13.3908 39.0173 12.9692 35.0061L10.957 15.8615C10.5354 11.8503 13.4724 8.22342 17.4837 7.80182Z"),
            fill = Brush.linearGradient(listOf(Color(0xFFFFB27A), Color(0xFFEE5A2A)), Offset(18.4f, 7.7f), Offset(33.9f, 41.1f)),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.83f,
        )
        .addPath(
            addPathNodes("M18.1776 18.7891L32.7639 17.256M18.8004 24.7148L33.3867 23.1817M19.4232 30.6404L27.628 29.7781"),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.75f,
            strokeLineCap = StrokeCap.Round,
        )
        .clearGroup()
        .build()
}
