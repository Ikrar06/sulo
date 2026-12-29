package dev.ikrar.sulo.coba

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A shadow in Figma's own four numbers. */
fun Modifier.shade(shape: Shape, color: Color, alpha: Float, y: Dp, blur: Dp, spread: Dp): Modifier =
    dropShadow(shape, Shadow(radius = blur, spread = spread, color = color.copy(alpha = alpha), offset = DpOffset(0.dp, y)))

/** The thin light along the top edge of a raised button. */
fun Modifier.topLight(shape: Shape, alpha: Float, y: Dp): Modifier =
    innerShadow(shape, Shadow(radius = 0.dp, color = Color.White.copy(alpha = alpha), offset = DpOffset(0.dp, y)))

/** Drawn only outside the circle: under see-through glass a shadow would look like dirt. */
private fun Modifier.outsideCircle(): Modifier = drawWithContent {
    val circle = Path().apply { addOval(Rect(0f, 0f, size.width, size.height)) }
    clipPath(circle, ClipOp.Difference) { this@drawWithContent.drawContent() }
}

/** Round button on the sky. No blur behind it: see the page note on differences from Figma. */
@Composable
fun GlassButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.size(44.dp)) {
        Spacer(Modifier.matchParentSize().outsideCircle().shade(CircleShape, Fixed.shade, 0.35f, 14.dp, 30.dp, (-14).dp))
        RoundButton(icon, label, colors.glass, Modifier.border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape), onClick)
    }
}

@Composable
fun RoundButton(icon: ImageVector, label: String, ground: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(44.dp).clip(CircleShape).background(ground).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = colors.text, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun Avatar(initial: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .size(44.dp)
            .shade(CircleShape, Fixed.avatarShade, 0.6f, 8.dp, 16.dp, (-8).dp)
            .shade(CircleShape, Color.White, 0.75f, 0.dp, 0.dp, 2.dp)
            .clip(CircleShape)
            .background(Fixed.avatar)
            .topLight(CircleShape, 0.45f, 1.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Kamu" },
        contentAlignment = Alignment.Center,
    ) {
        Text(initial, style = Type.avatar, color = Color.White)
    }
}

@Composable
fun AddButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .size(58.dp)
            .shade(CircleShape, Fixed.emberShade, 0.75f, 14.dp, 24.dp, (-8).dp)
            .clip(CircleShape)
            .background(Fixed.ember)
            .topLight(CircleShape, 0.5f, 1.5.dp)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.add, contentDescription = "Tambah tugas", tint = Color.White)
    }
}

private val Wide = RoundedCornerShape(26.dp)

@Composable
fun EmberButton(label: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, height: Dp = 55.dp, inRow: Boolean = false, onClick: () -> Unit) {
    WideBox(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .shade(Wide, Fixed.emberShade, 0.8f, 12.dp, 20.dp, (-10).dp)
            .clip(Wide)
            .background(Fixed.ember)
            .topLight(Wide, 0.5f, 1.5.dp),
        label, Color.White, icon, enabled, height, inRow, onClick,
    )
}

@Composable
fun SoftButton(label: String, modifier: Modifier = Modifier, icon: ImageVector? = null, ground: Color = colors.card, ink: Color = colors.text, height: Dp = 55.dp, inRow: Boolean = false, onClick: () -> Unit) {
    WideBox(modifier.clip(CircleShape).background(ground), label, ink, icon, enabled = true, height, inRow, onClick)
}

/** [inRow]: its words are as small as those of a mark, because marks and buttons end the rows of one list. */
@Composable
private fun WideBox(modifier: Modifier, label: String, ink: Color, icon: ImageVector?, enabled: Boolean, height: Dp, inRow: Boolean, onClick: () -> Unit) {
    Row(
        // The words stand in the middle, so the edge only counts for the longest of three side by side.
        modifier.clickable(enabled, role = Role.Button, onClick = onClick).heightIn(min = height).padding(horizontal = if (inRow) 14.dp else 8.dp, vertical = if (inRow) 6.dp else 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
        PressLabel(label, if (inRow) Type.mark else Type.button, ink)
    }
}

/** The two sheets of paper above the detail, placed by their centres as drawn. */
@Composable
fun Papers(kind: String?, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        Paper(Modifier.offset((-36.5).dp, (-24.5).dp).rotate(-13f).alpha(0.96f), kind = null)
        Paper(Modifier.offset(43.dp, (-41.5).dp).rotate(8f), kind)
    }
}

@Composable
private fun Paper(modifier: Modifier, kind: String?) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .size(132.dp, 170.dp)
            .shade(shape, Fixed.paperShade, 0.45f, 30.dp, 40.dp, (-16).dp)
            .clip(shape)
            .background(Fixed.paper)
            .border(1.dp, Color.White, shape),
    ) {
        val first = if (kind == null) 26 else 66
        val widths = if (kind == null) listOf(96, 96, 96, 53) else listOf(96, 96, 53)
        widths.forEachIndexed { i, width ->
            Spacer(
                Modifier.offset(18.dp, (first + 18 * i).dp).width(width.dp).height(7.dp).clip(CircleShape).background(Fixed.paperLine),
            )
        }
        if (kind != null) {
            Box(
                Modifier.offset(18.dp, 26.dp).size(46.dp, 26.dp).clip(RoundedCornerShape(7.dp)).background(Fixed.tag),
                contentAlignment = Alignment.Center,
            ) { Text(kind, style = Type.tag, color = Color.White, maxLines = 1) }
        }
    }
}

@Composable
fun FileIcon(modifier: Modifier = Modifier, icon: ImageVector = Icons.file) {
    Box(modifier.size(44.dp), contentAlignment = Alignment.Center) {
        Spacer(Modifier.size(28.dp, 34.dp).rotate(-6f).shade(RoundedCornerShape(7.dp), Fixed.shade, 0.24f, 5.dp, 10.dp, 0.dp))
        Image(icon, contentDescription = null, modifier = Modifier.size(44.dp))
    }
}

/** From here on two buttons no longer fit side by side. */
private const val LARGE_TEXT = 1.3f

@Composable
fun largeText(): Boolean = LocalDensity.current.fontScale > LARGE_TEXT

/** For letters inside a fixed shape, whose words also stand beside it or are spoken: they grow only as far as the shape allows. */
@Composable
fun GrowsAtMost(scale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, scale)), content = content)
}

/** The words of a button. Two of them side by side on a narrow phone: a little smaller reads better than a name broken in two. */
@Composable
fun PressLabel(label: String, style: TextStyle, color: Color) {
    Text(
        label,
        style = style,
        color = color,
        textAlign = TextAlign.Center,
        maxLines = if (largeText()) 2 else 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = style.fontSize, stepSize = 0.25.sp),
    )
}
