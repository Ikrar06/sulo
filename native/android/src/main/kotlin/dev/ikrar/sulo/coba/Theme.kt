@file:OptIn(ExperimentalTextApi::class)

package dev.ikrar.sulo.coba

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.ikrar.sulo.shared.CourseColor

/** Read from the Figma frames "Daftar tugas" and "Rincian tugas"; Style.swift holds the same values. */
@Immutable
data class SuloColors(
    val dark: Boolean,
    val page: Color,
    val card: Color,
    val text: Color,
    val muted: Color,
    val body: Color,
    val late: Color,
    val soon: Color,
    val ring: Color,
    val ringFill: Color,
    val bar: Color,
    val barLine: Color,
    val railLine: Color,
    val glass: Color,
    val chosen: Color,
    val onChosen: Color,
    val toast: Color,
    val field: Color,
    val bone: Color,
    val boneLight: Color,
    val boneSky: Color,
    val boneSkyLight: Color,
    val pill: Color,
    val sheet: Color,
    val sheetCard: Color,
    val input: Color,
    val grab: Color,
    val tick: Color,
    val link: Color,
    val onTime: Color,
    val received: Color,
    val dash: Color,
    val momentGlass: Color,
    val momentLine: Color,
    val momentHint: Color,
    val track: Color,
    val switchOff: Color,
    val goodGround: Color,
    val goodInk: Color,
    val lateGround: Color,
    val lateInk: Color,
    val badGround: Color,
    val badInk: Color,
    val examGround: Color,
    val examInk: Color,
    val nowGround: Brush,
    val cardGlass: Color,
    val cardHint: Color,
    val softGlass: Color,
    val skyTrack: Color,
    val live: Color,
    val dueGround: Color,
    val dueInk: Color,
    val tileFill: Color,
    val weekPast: Color,
    val weekNow: Color,
    val weekAhead: Color,
    val dayDot: Color,
    val onChosenHint: Color,
    val markGround: Color,
    val markInk: Color,
    val rowChosen: Color,
    val radio: Color,
    val rule: Color,
    val veil: Color,
)

private val Light = SuloColors(
    dark = false,
    page = Color.White,
    card = Color(0xFFEDF2F9),
    text = Color(0xFF0F2547),
    muted = Color(0xFF54698C),
    body = Color(0xFF33496E),
    late = Color(0xFFC4232C),
    soon = Color(0xFFB93A08),
    ring = Color(0xFF9DB2D2),
    ringFill = Color.Transparent,
    bar = Color.White,
    barLine = Color(0xFFCBD7E9),
    railLine = Color(0x1A0F2547),
    glass = Color.White.copy(alpha = 0.46f),
    chosen = Color(0xFF0F2547),
    onChosen = Color.White,
    toast = Color(0xFF101B33),
    field = Color.White,
    bone = Color(0xFFE6EDF6),
    boneLight = Color(0xFFF5F8FC),
    boneSky = Color.White.copy(alpha = 0.42f),
    boneSkyLight = Color.White.copy(alpha = 0.80f),
    pill = Color.White,
    sheet = Color.White,
    sheetCard = Color(0xFFEDF2F9),
    input = Color(0xFFEFF5FD),
    grab = Color(0xFFCBD6E6),
    tick = Color(0xFF2467D8),
    link = Color(0xFF2061CB),
    onTime = Color(0xFF0B6B40),
    received = Color(0xFF0E8450),
    dash = Color(0xFFDCE6F3),
    momentGlass = Color.White.copy(alpha = 0.66f),
    momentLine = Color.White.copy(alpha = 0.55f),
    momentHint = Color(0xFF3A5279),
    track = Color(0xFFE3EAF5),
    switchOff = Color(0xFFC3CFE0),
    goodGround = Color(0xFFE2F6EC),
    goodInk = Color(0xFF0B6B40),
    lateGround = Color(0xFFFFF1CF),
    lateInk = Color(0xFF7A4E00),
    badGround = Color(0xFFFDE8E8),
    badInk = Color(0xFFA81C24),
    examGround = Color(0xFFFFE6E3),
    examInk = Color(0xFFA81E27),
    nowGround = Brush.verticalGradient(listOf(Color(0xFFE4F0FF), Color(0xFFEFF6FF))),
    cardGlass = Color.White.copy(alpha = 0.62f),
    cardHint = Color(0xFF3F5B86),
    softGlass = Color.White.copy(alpha = 0.82f),
    skyTrack = Color.White.copy(alpha = 0.50f),
    live = Color(0xFF12935A),
    dueGround = Color(0xFFFFEBE1),
    dueInk = Color(0xFFAE3206),
    tileFill = Color(0xFF2F74EC),
    weekPast = Color(0xFF9CC6FB),
    weekNow = Color(0xFF2467D8),
    weekAhead = Color(0xFFE6EDF7),
    dayDot = Color(0xFFE8551C),
    onChosenHint = Color(0xFFC3D0E6),
    markGround = Color(0xFFE4EDFB),
    markInk = Color(0xFF1D55BE),
    rowChosen = Color(0xFFE9F2FE),
    radio = Color(0xFF2467D8),
    rule = Color(0xFFE3EAF4),
    veil = Color(0xFFF3F7FD),
)

private val Dark = SuloColors(
    dark = true,
    page = Color(0xFF101B33),
    card = Color(0xFF1C2A48),
    text = Color(0xFFF1F5FE),
    muted = Color(0xFFA9B8D6),
    body = Color(0xFFC9D6EE),
    late = Color(0xFFFF9A9A),
    soon = Color(0xFFFFB27D),
    ring = Color(0xFF6F84AD),
    ringFill = Color.White.copy(alpha = 0.14f),
    bar = Color(0xFF1B2948),
    barLine = Color(0xFF3A4C73),
    railLine = Color.White.copy(alpha = 0.10f),
    glass = Color.White.copy(alpha = 0.14f),
    chosen = Color(0xFFF1F5FE),
    onChosen = Color(0xFF101B33),
    // Figma has #101B33 here too, which cannot be seen on a page of the same colour.
    toast = Color(0xFF1B2948),
    field = Color(0xFF24345A),
    bone = Color(0xFF23314F),
    boneLight = Color(0xFF33446A),
    boneSky = Color.White.copy(alpha = 0.14f),
    boneSkyLight = Color.White.copy(alpha = 0.28f),
    pill = Color(0xFF33446A),
    sheet = Color(0xFF1A2744),
    sheetCard = Color(0xFF26365A),
    input = Color(0xFF26365A),
    grab = Color(0xFF4A5A7C),
    tick = Color(0xFF2F74EC),
    link = Color(0xFF8DB8FF),
    onTime = Color(0xFF8DE4BB),
    received = Color(0xFF6FD9A6),
    dash = Color(0xFF263657),
    momentGlass = Color(0xFF1E2E60).copy(alpha = 0.62f),
    momentLine = Color(0xFFCDE0FF).copy(alpha = 0.17f),
    momentHint = Color(0xFFECF1FF),
    track = Color(0xFF33446A),
    switchOff = Color(0xFF3A4C73),
    goodGround = Color(0xFF153B33),
    goodInk = Color(0xFF7EE0B0),
    lateGround = Color(0xFF4A3A14),
    lateInk = Color(0xFFFFD27A),
    badGround = Color(0xFF4A2128),
    badInk = Color(0xFFFFB3AE),
    examGround = Color(0xFF4A2128),
    examInk = Color(0xFFFFB3AE),
    nowGround = SolidColor(Color(0xFF1C3052)),
    cardGlass = Color(0xFF0E1A38).copy(alpha = 0.56f),
    cardHint = Color(0xFFEAF2FE),
    softGlass = Color(0xFF08142D).copy(alpha = 0.46f),
    skyTrack = Color.White.copy(alpha = 0.26f),
    live = Color(0xFF4AD991),
    dueGround = Color(0xFF4A2519),
    dueInk = Color(0xFFFFBE9E),
    tileFill = Color(0xFF6FA8FF),
    weekPast = Color(0xFF3C6FB4),
    weekNow = Color(0xFF8EC0FF),
    weekAhead = Color(0xFF24345A),
    dayDot = Color(0xFFFF7A3D),
    onChosenHint = Color(0xFF4A5A7C),
    markGround = Color(0xFF1D3563),
    markInk = Color(0xFFA9C8FF),
    rowChosen = Color(0xFF1C3052),
    radio = Color(0xFF6FA5FF),
    rule = Color(0xFF24334F),
    veil = Color(0xFF1C2A48),
)

/** The same in both looks. */
object Fixed {
    /** A button that erases. White stands on it in both looks. */
    val erase = Color(0xFFB9212A)
    val done = Color(0xFF138050)
    val toastText = Color(0xFFF1F5FE)
    val toastAction = Color(0xFF9CC4FF)
    val emberShade = Color(0xFFD43C08)
    val shade = Color(0xFF14285A)
    val railShade = Color(0xFF0F2547)
    val avatarShade = Color(0xFF143278)
    val paperShade = Color(0xFF102C60)
    val paperLine = Color(0xFFC9D8EC)
    val scrim = Color(0x800A1836)

    val nameInk = Color(0xFF0B0B10)
    val point = Color(0xFF2F74EC)
    val starGold = Color(0xFFFFC13B)
    val starOrange = Color(0xFFFF7A2E)
    val pageShade = Color(0xFF14326E)
    val knobShade = Color(0xFF0A1E46)
    val present = Color(0xFF2FA873)
    val late = Color(0xFFF5B942)
    val absent = Color(0xFFE5535A)

    val bellDot = Color(0xFFF04E1E)
    val stepDone = Color(0xFF12935A)

    /** The camera's screen, the same by day and by night. */
    val lensGround = Color(0xFF2B3345)
    val lensDim = Color(0x9E0A1020)
    val lensFrame = Color(0xFFFF7A3D)
    val lensRefused = Color(0xFFFF7A70)
    val lensRefusedInk = Color(0xFFFFB4B0)
    val lensHint = Color(0xFFCFDBEE)
    val lensGlass = Color(0x2EFFFFFF)
    val lensInk = Color(0xFF0F2547)

    /** A deadline in the calendar. */
    val due = Color(0xFFEA5418)

    /** The eight course tiles, the same in both looks. Teal and pink are flat in Figma. */
    fun tile(color: CourseColor): Brush = Brush.verticalGradient(tileColors(color))

    /** From top to bottom. */
    fun tileColors(color: CourseColor): List<Color> =
        when (color) {
            CourseColor.ORANGE -> listOf(Color(0xFFFF8A50), Color(0xFFE0450F))
            CourseColor.YELLOW -> listOf(Color(0xFFFFC24D), Color(0xFFD98200))
            CourseColor.GREEN -> listOf(Color(0xFF4CCB8C), Color(0xFF12935A))
            CourseColor.TEAL -> listOf(Color(0xFF0E8F97), Color(0xFF0E8F97))
            CourseColor.BLUE -> listOf(Color(0xFF6DB3FF), Color(0xFF2F74EC))
            CourseColor.PURPLE -> listOf(Color(0xFFA98BFF), Color(0xFF6C48E0))
            CourseColor.PINK -> listOf(Color(0xFFD64A8B), Color(0xFFD64A8B))
            CourseColor.RED -> listOf(Color(0xFFFF7D74), Color(0xFFD42B34))
        }

    /** The main button. White on it stays above 4.5:1 from end to end. */
    val ember = Brush.verticalGradient(listOf(Color(0xFFDD4B12), Color(0xFFC73706)))
    val chosenDay = Brush.verticalGradient(listOf(Color(0xFF2F70E2), Color(0xFF1D55BE)))
    val avatar = Brush.verticalGradient(listOf(Color(0xFF3E7FE8), Color(0xFF1F57C2)))
    val paper = Brush.verticalGradient(listOf(Color.White, Color(0xFFEAF1FB)))
    val tag = Brush.verticalGradient(listOf(Color(0xFFFF7E50), Color(0xFFEF4B2B)))
}

private fun face(weight: Int) = Font(
    R.font.instrument_sans,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

private val Instrument = FontFamily(face(500), face(600), face(700))

object Type {
    /** Tracking in pixels at the drawn size, as Figma gives it; it grows with the text. */
    private fun of(size: Double, weight: Int, tracking: Double = 0.0, line: Double = size * 1.22, breaks: LineBreak = LineBreak.Heading) = TextStyle(
        fontFamily = Instrument,
        fontSize = size.sp,
        fontWeight = FontWeight(weight),
        letterSpacing = (tracking / size).em,
        lineHeight = line.sp,
        // Lines of about the same length, so that no single word is left over on the last one.
        lineBreak = breaks,
    )

    val large = of(39.0, 600, -2.0, 39.0)
    val count = of(16.0, 500)
    val title = of(27.0, 600, -1.1, 29.7)
    val figure = of(21.0, 600, -0.6)
    val section = of(18.0, 600, -0.4)
    val heading = of(16.0, 600)
    val row = of(16.5, 600, -0.3)
    val body = of(16.0, 500, 0.0, 22.7, LineBreak.Paragraph)
    val button = of(16.5, 600)
    val time = of(14.5, 600)
    val timeDone = of(14.5, 500)
    val caption = of(14.0, 500)

    /** A remark under what it is about: where a figure is from, how old it is, whom to ask. */
    val note = of(12.0, 500, 0.0, 16.5, LineBreak.Paragraph)
    val pill = of(14.0, 600)
    val tab = of(15.0, 600)
    val rail = of(12.0, 500)
    val railChosen = of(12.0, 600)
    val avatar = of(18.0, 600)
    val toast = of(15.5, 500)
    val toastAction = of(15.5, 600)
    val field = of(16.5, 600, breaks = LineBreak.Simple)
    val emptyTitle = of(22.0, 600, -0.7, 28.0)
    val emptyHint = of(15.5, 500, 0.0, 22.0)
    val emptyTitleLarge = of(27.5, 600, -0.875, 35.0)
    val emptyHintLarge = of(19.375, 500, 0.0, 27.5)
    val tag = of(14.0, 700)
    val step = of(16.5, 500)
    val input = of(16.5, 500, breaks = LineBreak.Simple)
    val lensHint = of(16.5, 600, -0.33)
    val panelTitle = of(30.0, 600, -1.2, 37.0)
    val sheetTitle = of(27.0, 600, -1.1, 31.0)
    val point = of(15.5, 500, 0.0, 21.0)
    val change = of(15.0, 600)
    val moment = of(42.0, 600, -2.1, 44.0)
    val fact = of(15.0, 500)
    val factValue = of(15.0, 600, -0.2)
    val momentHint = of(13.5, 500)
    val link = of(16.0, 600)
    val course = of(38.0, 600, -2.0, 38.0)
    val courseLine = of(17.0, 500)
    val mark = of(13.5, 600)
    val tile = of(15.5, 600)
    val small = of(15.0, 600, -0.2)
    val dayWide = of(21.0, 600)
    val entry = of(34.0, 600, -1.5, 38.0)
    val entryClock = of(84.0, 600, -4.0, 88.0)
    val accounts = of(36.0, 600, -1.8, 38.0)
    val question = of(37.0, 600, -1.8, 42.0)
    val hero = of(43.0, 600, -2.2, 44.0)
    val cardTitle = of(17.0, 600, -0.3)
    val tileValue = of(34.0, 600, -1.5, 38.0)
    val tileUnit = of(17.0, 600, -0.3)
    val tileLabel = of(14.0, 500)
    val dayName = of(13.5, 500)
    val gradeHero = of(58.0, 600, -3.02, 58.0)
    val youName = of(32.0, 600, -1.44, 36.0)
    val pageTitle = of(28.0, 600, -1.1, 34.0)
    val estimate = of(24.0, 600, -0.7)
    val ringValue = of(30.0, 600, -1.2, 30.0)
    val point17 = of(17.0, 700)
    val axis = of(12.5, 500)
}

private val LocalColors = staticCompositionLocalOf { Light }

val colors: SuloColors
    @Composable get() = LocalColors.current

@Composable
fun SuloTheme(dark: Boolean = isDark(), content: @Composable () -> Unit) {
    val palette = if (dark) Dark else Light
    MaterialTheme(colorScheme = pickers(palette), typography = PickerType) {
        CompositionLocalProvider(LocalColors provides palette, content = content)
    }
}

/** Only the system's date and time pickers and its question boxes read these; everything else uses [colors]. */
private fun pickers(palette: SuloColors): ColorScheme {
    val base = if (palette.dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = palette.tick,
        onPrimary = Color.White,
        primaryContainer = palette.tick,
        onPrimaryContainer = Color.White,
        // The "AM or PM" half of the clock is never shown, but keeps to the same colours.
        tertiaryContainer = palette.sheetCard,
        onTertiaryContainer = palette.text,
        surface = palette.page,
        onSurface = palette.text,
        onSurfaceVariant = palette.muted,
        surfaceContainer = palette.sheet,
        surfaceContainerHigh = palette.sheet,
        surfaceContainerHighest = palette.sheetCard,
        outline = palette.ring,
        outlineVariant = palette.barLine,
    )
}

private val PickerType = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = Instrument),
        displayMedium = displayMedium.copy(fontFamily = Instrument),
        headlineLarge = headlineLarge.copy(fontFamily = Instrument),
        titleSmall = titleSmall.copy(fontFamily = Instrument),
        bodyLarge = bodyLarge.copy(fontFamily = Instrument),
        bodyMedium = bodyMedium.copy(fontFamily = Instrument),
        bodySmall = bodySmall.copy(fontFamily = Instrument),
        labelLarge = labelLarge.copy(fontFamily = Instrument),
        labelMedium = labelMedium.copy(fontFamily = Instrument),
    )
}
