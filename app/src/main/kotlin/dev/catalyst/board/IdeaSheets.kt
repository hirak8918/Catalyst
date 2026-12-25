package dev.catalyst.board

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@Composable
private fun Sheet(label: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onClose)
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(190, easing = snap)) }
    Box(
        Modifier.fillMaxSize()
            .background(ink)
            .semantics { paneTitle = label }
            // Keep every part of the sheet, including the margins, above board gestures.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .safeDrawingPadding().imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 620.dp).fillMaxSize()
                .graphicsLayer {
                    scaleX = .965f + .035f * reveal.value
                    scaleY = scaleX
                    alpha = reveal.value
                }
                .padding(horizontal = 14.dp),
            content = content,
        )
    }
}

private val headingStyle = TextStyle(
    fontFamily = catalystFont,
    fontWeight = FontWeight.Bold,
    fontSize = 23.sp,
    lineHeight = 29.sp,
    letterSpacing = .7.sp,
    color = cream,
)

@Composable
fun IdeaEditor(
    idea: Idea,
    isNew: Boolean,
    linked: List<Idea>,
    clusters: List<String>,
    onChange: (Idea) -> Unit,
    onClose: () -> Unit,
    onDelete: () -> Unit,
    onConnect: () -> Unit,
    onRemove: (Long) -> Unit,
    onOpen: (Long) -> Unit,
) = key(idea.id) {
    val canSave = idea.hasContent
    var confirm by rememberSaveable { mutableStateOf(false) }
    val label = if (isNew) "New idea" else "Edit idea"
    Sheet(label, onClose) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MarkButton(Mark.Back, "Back to board", "closeEditor", onClose)
            Text(
                label.uppercase(),
                Modifier.weight(1f).padding(end = 8.dp).semantics { heading() },
                style = headingStyle,
            )
            if (!isNew) {
                MarkButton(Mark.Delete, "Delete idea", "delete", { confirm = true })
                Spacer(Modifier.width(6.dp))
            }
            LabelButton("Done", "save", onClose, enabled = canSave)
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val compact = maxHeight < 440.dp
            LazyColumn(
                contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 18.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item {
                    EditorPaper(idea, isNew, compact, onChange)
                    Spacer(Modifier.height(12.dp))
                    MediaEditor(idea, onChange)
                    remember(idea.title, idea.body) { idea.webLink() }?.let { LinkPreview(it) }
                    ClusterPicker(idea.cluster, clusters) { onChange(idea.copy(cluster = it)) }
                    if (!canSave && !isNew) {
                        Text(
                            "Add text or media. Going back keeps the last saved version.",
                            Modifier.padding(top = 14.dp),
                            color = cream,
                        )
                    }
                }
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(top = if (compact) 12.dp else 24.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "LINKS",
                            Modifier.weight(1f).padding(end = 8.dp).semantics { heading() },
                            style = headingStyle.copy(fontSize = 20.sp, lineHeight = 25.sp),
                        )
                        LabelButton("Connect", "connect", onConnect, Mark.Connect, canSave, red, Color.White)
                    }
                }
                if (linked.isEmpty() && !compact) {
                    item {
                        Text(
                            "Connect this idea to others on your board.",
                            Modifier.padding(vertical = 6.dp),
                            color = cream.copy(.8f),
                            fontSize = 15.sp,
                        )
                    }
                }
                items(linked, key = { it.id }) { link ->
                    IdeaRow(link, onClick = { onOpen(link.id) }, onRemove = { onRemove(link.id) })
                }
            }
        }
    }
    if (confirm) {
        DeleteConfirmation(
            onCancel = { confirm = false },
            onDelete = {
                confirm = false
                onDelete()
            },
        )
    }
}

@Composable
private fun EditorPaper(idea: Idea, isNew: Boolean, compact: Boolean, onChange: (Idea) -> Unit) {
    val title = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var warning by remember { mutableStateOf<String?>(null) }
    var focusNew by rememberSaveable { mutableStateOf(isNew) }
    LaunchedEffect(Unit) {
        if (focusNew) {
            focusNew = false
            title.requestFocus()
            keyboard?.show()
        }
    }
    Column(
        Modifier.fillMaxWidth().paper(paperColors[idea.color])
            .padding(start = 18.dp, end = 18.dp, top = if (compact) 8.dp else 16.dp, bottom = 8.dp),
    ) {
        val titleStyle = TextStyle(color = ink, fontFamily = catalystFont, fontWeight = FontWeight.SemiBold, fontSize = 25.sp, lineHeight = 30.sp)
        BasicTextField(
            value = idea.title,
            onValueChange = {
                if (it.length > MAX_TITLE) {
                    warning = "The title can have up to $MAX_TITLE characters."
                } else {
                    warning = null
                    onChange(idea.copy(title = it.replace('\n', ' ').replace('\r', ' ')))
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .testTag("title").semantics { contentDescription = "Title" }.focusRequester(title),
            textStyle = titleStyle,
            maxLines = 3,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next,
            ),
            cursorBrush = SolidColor(red),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (idea.title.isEmpty()) Text("Title", style = titleStyle, color = ink.copy(.62f))
                    field()
                }
            },
        )
        HorizontalDivider(color = ink.copy(.28f))
        val bodyStyle = TextStyle(color = ink, fontFamily = catalystFont, fontSize = 17.sp, lineHeight = 25.sp)
        BasicTextField(
            value = idea.body,
            onValueChange = {
                if (it.length > MAX_BODY) {
                    warning = "The note can have up to $MAX_BODY characters."
                } else {
                    warning = null
                    onChange(idea.copy(body = it))
                }
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                .testTag("body").semantics { contentDescription = "Idea details" },
            textStyle = bodyStyle,
            minLines = if (compact) 2 else 4,
            maxLines = if (compact) 5 else 10,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            cursorBrush = SolidColor(red),
            decorationBox = { field ->
                Box {
                    if (idea.body.isEmpty()) Text("Write your idea…", style = bodyStyle, color = ink.copy(.62f))
                    field()
                }
            },
        )
        warning?.let {
            Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = ink, fontWeight = FontWeight.SemiBold)
        }
        HorizontalDivider(color = ink.copy(.24f))
        PaperSwatches(idea.color) { onChange(idea.copy(color = it)) }
    }
}

@Composable
private fun PaperSwatches(current: Int, onChoose: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val names = listOf("White", "Rose", "Sage", "Blue", "Grey")
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        paperColors.forEachIndexed { index, color ->
            val checked = current == index
            Box(
                Modifier.size(48.dp).testTag("color$index")
                    .semantics {
                        selected = checked
                        contentDescription = names[index] + " paper"
                    }
                    .action({
                        if (!checked) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onChoose(index)
                        }
                    }),
                contentAlignment = Alignment.Center,
            ) {
                val shape = RoundedCornerShape(50)
                Box(
                    Modifier.size(31.dp).background(color, shape)
                        .border(if (checked) 2.dp else 1.dp, ink.copy(if (checked) 1f else .5f), shape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (checked) Symbol(Mark.Check, ink, 20.dp)
                }
            }
        }
    }
}

@Composable
private fun DeleteConfirmation(onCancel: () -> Unit, onDelete: () -> Unit) {
    Dialog(onDismissRequest = onCancel) {
        Column(Modifier.paper(cream).verticalScroll(rememberScrollState()).padding(22.dp)) {
            Text("Delete idea?", color = ink, fontWeight = FontWeight.SemiBold, fontSize = 24.sp)
            Text(
                "This removes the idea and its threads permanently. Other ideas stay on your board.",
                Modifier.padding(top = 10.dp, bottom = 22.dp),
                color = ink,
            )
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LabelButton("Cancel", "cancelDelete", onCancel, color = cream)
                LabelButton("Delete", "confirmDelete", onDelete, color = red, foreground = Color.White)
            }
        }
    }
}

@Composable
fun IdeaSearch(ideas: List<Idea>, onClose: () -> Unit, onPick: (Long) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(ideas, query) { searchIdeas(ideas, query) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    Sheet("Search ideas", onClose) {
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            MarkButton(Mark.Back, "Back to board", "closeSearch", onClose)
            Text("SEARCH IDEAS", Modifier.semantics { heading() }, style = headingStyle)
        }
        Row(
            Modifier.fillMaxWidth().paper(cream).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Symbol(Mark.Search, ink)
            val style = TextStyle(color = ink, fontFamily = catalystFont, fontSize = 18.sp)
            BasicTextField(
                value = query,
                onValueChange = { query = it.take(MAX_TITLE) },
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                    .testTag("query").semantics { contentDescription = "Search by title" }.focusRequester(focus),
                singleLine = true,
                textStyle = style,
                cursorBrush = SolidColor(red),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                decorationBox = { field ->
                    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text("Search by title", style = style, color = ink.copy(.65f))
                        field()
                    }
                },
            )
            if (query.isNotEmpty()) {
                MarkButton(Mark.Close, "Clear search", "clearSearch", { query = "" }, ink)
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
        ) {
            if (results.isEmpty()) {
                item {
                    Text(
                        if (ideas.isEmpty()) "No ideas yet." else "No matching titles.",
                        Modifier.testTag("noResults").padding(top = 12.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        color = cream,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 19.sp,
                    )
                    if (ideas.isNotEmpty()) {
                        Text("Try part of another title.", Modifier.padding(top = 8.dp), color = cream.copy(.8f))
                    }
                }
            }
            items(results, key = { it.id }) { idea ->
                IdeaRow(idea, onClick = { onPick(idea.id) }, term = query.trim())
            }
        }
    }
}

@Composable
private fun IdeaRow(
    idea: Idea,
    onClick: () -> Unit,
    onRemove: (() -> Unit)? = null,
    term: String = "",
) {
    val name = idea.displayName.take(MAX_TITLE)
    val snippet = if (idea.title.isBlank()) "" else idea.body.take(120)
    val match = name.indexOf(term, ignoreCase = true)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).testTag("result${idea.id}").action(onClick)
                .heightIn(min = 58.dp).padding(vertical = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(
                Modifier.size(24.dp)
                    .paper(paperColors[idea.color]),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    buildAnnotatedString {
                        append(name)
                        if (match >= 0 && term.isNotEmpty()) {
                            addStyle(SpanStyle(color = signal), match, match + term.length)
                        }
                    },
                    color = cream,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (snippet.isNotBlank()) {
                    Text(
                        snippet,
                        color = cream.copy(.78f),
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onRemove == null) Symbol(Mark.Next, cream, 19.dp)
        }
        if (onRemove != null) {
            MarkButton(Mark.Close, "Remove connection to $name", "remove${idea.id}", onRemove)
        }
    }
    HorizontalDivider(color = cream.copy(.2f))
}
