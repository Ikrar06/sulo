package dev.ikrar.sulo.coba

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** A small page behind another: the way back on a strip of sky, and everything else, its title too, under it. [title] moves up beside the way back once it has scrolled away. */
@Composable
fun HeadPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val scroll = rememberScrollState()
    val away = with(LocalDensity.current) { 64.dp.roundToPx() }
    val leftSky by remember(away) { derivedStateOf { scroll.value > away } }
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(scroll)) {
            Box {
                Sky(SkyShape.HEAD, Modifier.fillMaxWidth().height(top + 143.dp))
                val words = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 24.dp).navigationBarsPadding()
                if (nightOverWhite()) {
                    // The title is dark here, so the page lies over the sky as a sheet.
                    Column(Modifier.padding(top = top + 65.dp).fillMaxWidth().clip(HeadSheet).background(colors.page).padding(top = 22.dp).then(words), content = content)
                } else {
                    Column(Modifier.padding(top = top + 75.dp).then(words), content = content)
                }
            }
        }
        PageBar(title, "", leftSky, onBack, onMore = null)
    }
}

/** The same page on a tablet's right sheet. */
@Composable
fun SidePage(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 31.dp), content = content)
