package dev.catalyst.board

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@Composable
internal fun Sheet(label: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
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
                    translationY = 12.dp.toPx() * (1f - reveal.value)
                    alpha = .55f + .45f * reveal.value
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
    color = cream,
)

@Composable
internal fun IdeaEditor(
    idea: Idea,
    isNew: Boolean,
    linked: List<Idea>,
    clusters: List<String>,
    boards: List<BoardSummary>,
    activeBoardId: Long,
    copyToBoard: Boolean,
    canChooseBoard: Boolean,
    onChooseBoard: (Long?, String?) -> Unit,
    onChange: (Idea) -> Unit,
    onClose: () -> Unit,
    onDelete: () -> Unit,
    onConnect: () -> Unit,
    onRemove: (Long) -> Unit,
    onOpen: (Long) -> Unit,
    onRelated: () -> Unit,
    canConnect: Boolean,
    capture: Capture,
    onCaptureHandled: () -> Unit,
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
                label,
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
                    EditorPaper(idea, isNew && capture == Capture.Text, compact, onChange)
                    if (canSave) {
                        FlowRow(
                            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            LabelButton("Add related", "related", onRelated, Mark.Plus, color = red, foreground = Color.White)
                            if (canConnect) LabelButton("Connect", "connect", onConnect, Mark.Connect)
                        }
                    }
                    MediaEditor(idea, capture, onCaptureHandled, onChange)
                    IdeaBoardPicker(boards, activeBoardId, copyToBoard, canChooseBoard, onChooseBoard)
                    if (canSave) ClusterPicker(idea.cluster, clusters) { onChange(idea.copy(cluster = it)) }
                    remember(idea.title, idea.body) { idea.webLink() }?.let { LinkPreview(it) }
                    if (!canSave && !isNew) {
                        Text(
                            "Add text or media. Going back keeps the last saved version.",
                            Modifier.padding(top = 14.dp),
                            color = cream,
                        )
                    }
                }
                if (linked.isNotEmpty()) {
                    item {
                        Text(
                            "Connected ideas",
                            Modifier.padding(top = if (compact) 12.dp else 24.dp, bottom = 8.dp).semantics { heading() },
                            style = headingStyle.copy(fontSize = 18.sp, lineHeight = 23.sp),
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
private fun EditorPaper(idea: Idea, focusBody: Boolean, compact: Boolean, onChange: (Idea) -> Unit) {
    val body = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var warning by remember { mutableStateOf<String?>(null) }
    var focusNew by rememberSaveable { mutableStateOf(focusBody) }
    LaunchedEffect(Unit) {
        if (focusNew) {
            focusNew = false
            body.requestFocus()
            keyboard?.show()
        }
    }
    val paper by animateColorAsState(paperColors[idea.color], tween(190), label = "Paper color")
    Column(
        Modifier.fillMaxWidth()
            // Only repaint the surface during color changes, keeping text layout stable.
            .drawBehind { drawRoundRect(paper, cornerRadius = CornerRadius(14.dp.toPx())) }
            .border(1.dp, ink.copy(.16f), RoundedCornerShape(14.dp))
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
                .testTag("title").semantics { contentDescription = "Title" },
            textStyle = titleStyle,
            maxLines = 3,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next,
            ),
            cursorBrush = SolidColor(red),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (idea.title.isEmpty()) Text("Title (optional)", style = titleStyle.copy(fontSize = 18.sp), color = ink.copy(.62f))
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
                .testTag("body").semantics { contentDescription = "Idea details" }.focusRequester(body),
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
            val selection by animateFloatAsState(if (checked) 1f else 0f, tween(170), label = "Paper selection")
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
                    Modifier.size(31.dp).graphicsLayer {
                        scaleX = 1f + selection * .12f
                        scaleY = scaleX
                    }.background(color, shape)
                        .border(if (checked) 2.dp else 1.dp, ink.copy(if (checked) 1f else .5f), shape),
                    contentAlignment = Alignment.Center,
                ) {
                    Symbol(Mark.Check, ink, 20.dp, Modifier.graphicsLayer { alpha = selection })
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
private fun IdeaRow(
    idea: Idea,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val name = idea.displayName.take(MAX_TITLE)
    val snippet = if (idea.title.isBlank()) "" else idea.body.take(120)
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
                    name,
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
        }
        MarkButton(Mark.Close, "Remove connection to $name", "remove${idea.id}", onRemove)
    }
    HorizontalDivider(color = cream.copy(.2f))
}
