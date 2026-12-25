package dev.ikrar.sulo.coba

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.NewsArticle
import dev.ikrar.sulo.shared.NewsCategory
import dev.ikrar.sulo.shared.NewsState
import dev.ikrar.sulo.shared.NewsStore
import dev.ikrar.sulo.shared.NewsTexts
import dev.ikrar.sulo.shared.Texts

/** What is chosen here counts only after "Tampilkan", so the list behind it does not jump with every tap. */
@Composable
fun NewsFilterSheet(state: NewsState, wide: Boolean, onShow: (NewsCategory?, String?) -> Unit, onClose: () -> Unit) {
    var category by rememberSaveable { mutableStateOf(state.category) }
    var course by rememberSaveable { mutableStateOf(state.courseId) }
    SuloSheet(NewsTexts.FILTER, wide, onClose) { leave ->
        ChipLabel(NewsTexts.KIND)
        Chips(listOf(null) + NewsCategory.entries, NewsTexts::label, category) { category = it }
        if (state.courses.isNotEmpty()) {
            ChipLabel(NewsTexts.COURSE, Modifier.padding(top = 10.dp))
            Chips(listOf(null) + state.courses.map { it.id }, { id -> state.courses.firstOrNull { it.id == id }?.name ?: NewsTexts.ALL }, course) { course = it }
        }
        EmberButton(NewsTexts.SHOW, Modifier.padding(top = 18.dp).fillMaxWidth()) { leave { onShow(category, course) } }
        if (state.category != null || state.courseId != null) {
            PlainButton(NewsTexts.CLEAR, Modifier.padding(top = 4.dp)) { leave { onShow(null, null) } }
        }
    }
}

@Composable
fun ChipLabel(text: String, modifier: Modifier = Modifier) = Text(text, modifier.padding(bottom = 4.dp), style = Type.time, color = colors.text)

@Composable
fun <T> Chips(all: List<T>, name: (T) -> String, chosen: T, onChoose: (T) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        all.forEach { item ->
            val on = item == chosen
            // The chip is 41 high; the touch area around it is 48.
            Box(
                Modifier.selectable(on, interactionSource = null, indication = null, role = Role.RadioButton) { onChoose(item) }.heightIn(min = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.clip(CircleShape).background(if (on) colors.chosen else colors.sheetCard).heightIn(min = 41.dp).padding(horizontal = 15.dp),
                    contentAlignment = Alignment.Center,
                ) { NameText(name(item), style = Type.time, color = if (on) colors.onChosen else colors.text, maxLines = 1) }
            }
        }
    }
}

/** Which news may also come as a notification. Every switch counts at once. */
@Composable
fun NewsNoticesSheet(state: NewsState, store: NewsStore, wide: Boolean, onClose: () -> Unit) {
    SuloSheet(NewsTexts.NOTICES, wide, onClose) { leave ->
        state.notices.forEach { notice ->
            Row(
                Modifier.fillMaxWidth().switchRow(notice.on) { store.notify(notice.category, it) }.heightIn(min = 57.dp),
                horizontalArrangement = Arrangement.spacedBy(13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(notice.title, style = Type.row, color = colors.text)
                    if (notice.hint.isNotEmpty()) Text(notice.hint, style = Type.caption, color = colors.muted)
                }
                SwitchFace(notice.on)
            }
        }
        Text(NewsTexts.NOTICES_NOTE, Modifier.padding(top = 8.dp), style = Type.caption, color = colors.muted)
        SoftButton(NewsTexts.DONE, Modifier.padding(top = 16.dp).fillMaxWidth(), ground = colors.sheetCard) { leave {} }
    }
}

@Composable
fun NewsArticleSheet(article: NewsArticle, onLink: (String) -> Unit, onClose: () -> Unit) {
    SuloSheet(article.title, wide = false, onClose) { leave ->
        ArticleWords(article)
        if (article.link.isNotEmpty()) {
            SoftButton(Texts.OPEN_SIKOLA, Modifier.padding(top = 20.dp).fillMaxWidth(), Icons.external, colors.sheetCard) { leave { onLink(article.link) } }
        }
    }
}

/** The same on a tablet's right sheet. */
@Composable
fun NewsArticlePanel(article: NewsArticle, onLink: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 31.dp)) {
        Text(article.title, Modifier.padding(bottom = 14.dp).semantics { heading() }, style = Type.panelTitle, color = colors.text)
        ArticleWords(article)
        if (article.link.isNotEmpty()) {
            SoftButton(Texts.OPEN_SIKOLA, Modifier.padding(top = 24.dp).fillMaxWidth(), Icons.external) { onLink(article.link) }
        }
    }
}

@Composable
private fun ArticleWords(article: NewsArticle) {
    if (article.author.isNotEmpty()) Text(article.author, style = Type.row, color = colors.text)
    Text(article.line, style = Type.caption, color = colors.muted)
    if (article.body.isNotEmpty()) Text(article.body, Modifier.padding(top = 14.dp), style = Type.point, color = colors.text)
}
