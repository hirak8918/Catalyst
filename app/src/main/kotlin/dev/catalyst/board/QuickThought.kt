package dev.catalyst.board

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun QuickThought(draft: Idea, change: (Idea) -> Unit, onFinish: () -> Unit, onMore: (Capture) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val finish = closeWithPreview(draft, onFinish)
    var tooLong by remember { mutableStateOf(false) }
    val reveal = remember { Animatable(0f) }
    BackHandler(onBack = finish)
    LaunchedEffect(Unit) {
        focus.requestFocus()
        reveal.animateTo(1f, tween(170, easing = snap))
    }
    Box(Modifier.fillMaxSize().background(colors.background)
        .semantics { paneTitle = "First idea" }
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
        BoardSurface()
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(18.dp),
            contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 440.dp).fillMaxWidth()
                .graphicsLayer {
                    alpha = reveal.value
                    scaleX = .97f + .03f * reveal.value
                    scaleY = scaleX
                }
                .background(colors.surface, RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState()).padding(14.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    MarkButton(Mark.Back, "Back to board", "closeEditor", finish, colors.onSurface)
                    Text("First idea", Modifier.weight(1f).semantics { heading() }, fontSize = 21.sp,
                        lineHeight = 25.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                    LabelButton("Save", "save", finish, enabled = draft.hasContent,
                        color = colors.primary, foreground = colors.onPrimary)
                }
                BasicTextField(draft.body, {
                    tooLong = it.length > MAX_BODY
                    if (!tooLong) change(draft.copy(body = it))
                }, Modifier.fillMaxWidth().background(colors.background, RoundedCornerShape(14.dp))
                    .padding(14.dp).testTag("body").focusRequester(focus).semantics { contentDescription = "Idea details" },
                    minLines = 3, maxLines = 6, cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onBackground, fontSize = 18.sp),
                    decorationBox = { input ->
                        Box {
                            if (draft.body.isEmpty()) Text("Write a thought…", color = colors.onBackground.copy(.7f))
                            input()
                        }
                    })
                if (tooLong) Text("Limit of $MAX_BODY characters reached.", color = colors.error)
                FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    for (type in Capture.entries) {
                        val mark = when (type) {
                            Capture.Text -> Mark.Edit
                            Capture.Photo -> Mark.Photo
                            Capture.Voice -> Mark.Mic
                        }
                        TextButton({ onMore(type) }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                            Symbol(mark, colors.primary, 18.dp)
                            Spacer(Modifier.width(5.dp))
                            Text(if (type == Capture.Text) "Full editor" else type.name, color = colors.onSurface)
                        }
                    }
                }
            }
        }
    }
}
