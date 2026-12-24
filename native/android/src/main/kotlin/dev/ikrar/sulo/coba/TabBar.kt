package dev.ikrar.sulo.coba

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

enum class Tab(val label: String, private val outline: ImageVector, private val filled: ImageVector) {
    TODAY("Hari ini", Icons.today, Icons.todayFilled),
    TASKS("Tugas", Icons.tasks, Icons.tasksFilled),
    CALENDAR("Kalender", Icons.calendar, Icons.calendarFilled),
    COURSES("Kuliah", Icons.courses, Icons.coursesFilled),
    ;

    fun icon(open: Boolean): ImageVector = if (open) filled else outline
}

/** Phone: icons in a floating pill, the open tab also by name. */
@Composable
fun TabBar(tab: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val pill = RoundedCornerShape(31.dp)
    Row(
        modifier
            .shade(pill, Fixed.shade, 0.28f, 12.dp, 26.dp, (-10).dp)
            .clip(pill)
            .background(colors.bar)
            .border(1.dp, colors.barLine, pill)
            .padding(7.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Tab.entries.forEach { item ->
            val chosen = item == tab
            val ground by animateColorAsState(if (chosen) colors.chosen else colors.bar, label = "tab ground")
            Row(
                Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(ground)
                    .selectable(chosen, role = Role.Tab) { onSelect(item) }
                    .animateContentSize()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 15.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    item.icon(chosen),
                    contentDescription = if (chosen) null else item.label,
                    tint = if (chosen) colors.onChosen else colors.body,
                    modifier = Modifier.size(24.dp),
                )
                if (chosen) Text(item.label, style = Type.tab, color = colors.onChosen, maxLines = 1)
            }
        }
    }
}

/** Tablet: the same four places, standing at the left edge with every name shown. */
@Composable
fun Rail(tab: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val pill = RoundedCornerShape(40.dp)
    Column(
        modifier
            .width(80.dp)
            .shade(pill, Fixed.railShade, 0.14f, 8.dp, 24.dp, 0.dp)
            .clip(pill)
            .background(colors.bar)
            .border(1.dp, colors.railLine, pill)
            .padding(vertical = 8.dp)
            .selectableGroup(),
    ) {
        Tab.entries.forEach { item ->
            val chosen = item == tab
            Column(
                Modifier.width(80.dp).selectable(chosen, role = Role.Tab) { onSelect(item) }.heightIn(min = 72.dp).padding(top = 8.dp, bottom = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier.size(56.dp, 36.dp).clip(RoundedCornerShape(18.dp)).background(if (chosen) colors.chosen else colors.bar),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(item.icon(chosen), contentDescription = null, tint = if (chosen) colors.onChosen else colors.text, modifier = Modifier.size(24.dp))
                }
                Text(
                    item.label,
                    style = if (chosen) Type.railChosen else Type.rail,
                    color = if (chosen) colors.text else colors.muted,
                    maxLines = 1,
                )
            }
        }
    }
}
