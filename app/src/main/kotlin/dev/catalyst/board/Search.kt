package dev.catalyst.board

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException

internal data class SearchHit(val boardId: Long, val board: String, val ideaId: Long, val title: String, val detail: String)

internal fun searchBoard(id: Long, name: String, ideas: List<Idea>, query: String): List<SearchHit> {
    val term = query.trim()
    return searchIdeas(ideas, term).map { idea ->
        val offset = idea.body.indexOf(term, ignoreCase = true)
        var start = if (offset <= 50) 0 else offset - 30
        if (start > 0) {
            val boundary = (start until offset).firstOrNull { idea.body[it - 1].isWhitespace() }
            if (boundary != null) start = boundary
            else if (idea.body[start].isLowSurrogate()) start++
        }
        val detail = if (offset < 0 && idea.cluster?.contains(term, true) == true) "Cluster · " + idea.cluster
            else (if (start > 0) "…" else "") +
                idea.body.substring(start, minOf(start + 165, idea.body.length)).replace('\n', ' ').trim()
        SearchHit(id, name, idea.id, idea.displayName, detail.takeUnless { it == idea.displayName }.orEmpty())
    }
}

private fun highlight(text: String, term: String) = buildAnnotatedString {
    append(text)
    val index = text.indexOf(term, ignoreCase = true)
    if (index >= 0 && term.isNotEmpty()) {
        addStyle(SpanStyle(color = signal, fontWeight = FontWeight.Bold), index, index + term.length)
    }
}

@Composable
internal fun IdeaSearch(model: BoardViewModel, allInitially: Boolean, onClose: () -> Unit, onPick: (SearchHit) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var all by rememberSaveable { mutableStateOf(allInitially) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val term = query.trim()
    var hits by remember(term, all) { mutableStateOf<List<SearchHit>?>(null) }
    var failed by remember(term, all) { mutableStateOf(false) }
    LaunchedEffect(term, all) {
        try {
            hits = model.search(term, all)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    LaunchedEffect(Unit) {
        if (!allInitially) {
            focus.requestFocus()
            keyboard?.show()
        }
    }
    Sheet("Find an idea", onClose) {
        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            MarkButton(Mark.Back, "Back", "closeSearch", onClose)
            Text("Find an idea", Modifier.semantics { heading() }, color = cream, fontWeight = FontWeight.Bold, fontSize = 24.sp)
        }
        Row(Modifier.fillMaxWidth().paper(cream).padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Symbol(Mark.Search, ink)
            val style = TextStyle(color = ink, fontFamily = catalystFont, fontSize = 17.sp)
            BasicTextField(query, { query = it.take(MAX_TITLE) },
                modifier = Modifier.weight(1f).testTag("query").focusRequester(focus)
                    .semantics { contentDescription = "Search ideas, links and clusters" },
                textStyle = style, singleLine = true, cursorBrush = SolidColor(red),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                decorationBox = { field ->
                    Box(Modifier.heightIn(min = 54.dp), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text("Text, links or clusters", style = style, color = ink.copy(.65f))
                        field()
                    }
                })
            if (query.isNotEmpty()) MarkButton(Mark.Close, "Clear", "clearSearch", { query = "" }, ink)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (scope in listOf(false, true)) {
                val active = all == scope
                Row(Modifier.weight(1f).paper(if (active) cream else ink).action({ all = scope })
                    .semantics { selected = active }.testTag(if (scope) "allBoards" else "thisBoard")
                    .heightIn(min = 48.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    if (active) Symbol(Mark.Check, red, 18.dp)
                    Text(if (scope) "All boards" else "This board", Modifier.padding(horizontal = 5.dp),
                        color = if (active) ink else cream, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        val results = hits
        if (results.isNullOrEmpty()) {
            Text(when {
                failed -> "Couldn’t read the boards. Reopen search to try again."
                results == null -> "Searching…"
                term.isEmpty() -> "No ideas yet."
                else -> "No matching ideas."
            }, Modifier.testTag("noResults").semantics { liveRegion = LiveRegionMode.Polite }.padding(12.dp), color = cream)
        } else key(term, all) {
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                items(results, key = { "${it.boardId}/${it.ideaId}" }) { hit ->
                    val tag = if (hit.boardId == model.activeBoardId) "result${hit.ideaId}" else "result${hit.boardId}-${hit.ideaId}"
                    Column(Modifier.fillMaxWidth().testTag(tag).action({ onPick(hit) }).padding(12.dp)) {
                        Text(hit.board, fontSize = 13.sp, color = cream.copy(.74f))
                        Text(highlight(hit.title, term), color = cream, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (hit.detail.isNotBlank()) Text(highlight(hit.detail, term), color = cream.copy(.86f),
                            maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    androidx.compose.material3.HorizontalDivider(color = cream.copy(.16f))
                }
            }
        }
    }
}
