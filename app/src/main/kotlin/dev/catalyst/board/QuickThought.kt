package dev.catalyst.board

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun QuickThought(draft: Idea, change: (Idea) -> Unit, onFinish: () -> Unit, onMore: (Capture) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val finish = closeWithPreview(draft, onFinish)
    var tooLong by remember { mutableStateOf(false) }
    BackHandler(onBack = finish)
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(Modifier.fillMaxSize().background(colors.background)
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
        BoardSurface()
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(18.dp),
            contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 440.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .background(colors.surface, RoundedCornerShape(24.dp)).padding(18.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("First idea", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                    TextButton(finish, Modifier.testTag("closeEditor")) { Text(if (draft.hasContent) "Close" else "Cancel") }
                }
                BasicTextField(draft.body, {
                    tooLong = it.length > MAX_BODY
                    if (!tooLong) change(draft.copy(body = it))
                }, Modifier.fillMaxWidth().background(colors.background, RoundedCornerShape(14.dp))
                    .padding(14.dp).testTag("body").focusRequester(focus).semantics { contentDescription = "Idea details" },
                    minLines = 3, maxLines = 6, cursorBrush = SolidColor(colors.primary),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onBackground, fontSize = 18.sp),
                    decorationBox = { input ->
                        Box {
                            if (draft.body.isEmpty()) Text("Write a thought…", color = colors.onBackground.copy(.7f))
                            input()
                        }
                    })
                if (tooLong) Text("Limit of $MAX_BODY characters reached.", color = colors.error)
                FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (type in listOf(Capture.Photo, Capture.Voice)) {
                        TextButton({ onMore(type) }) { Text(type.name) }
                    }
                    LabelButton("Save", "save", finish, enabled = draft.hasContent,
                        color = colors.primary, foreground = colors.onPrimary)
                }
                TextButton({ onMore(Capture.Text) }) { Text("Full editor") }
            }
        }
    }
}
