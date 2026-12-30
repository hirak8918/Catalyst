package dev.catalyst.board

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import okhttp3.HttpUrl.Companion.toHttpUrl

// A compact pin is still laid out at full board size and then scaled by the camera.
@Composable
internal fun CompactPaper(idea: Idea, highlighted: Boolean, modifier: Modifier) {
    val (paper, text) = cardColors(idea)
    val host = remember(idea.title, idea.body) { idea.webLink()?.toHttpUrl()?.host?.removePrefix("www.") }
    val headline = remember(idea.title, idea.body, host) {
        val first = idea.title.ifBlank { idea.body.take(160).trimStart().substringBefore('\n') }
        if (host == null) first else first.linkCaption().ifBlank { host }
    }
    Column(modifier.paper(paper, highlighted).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
        if (idea.photo != null) {
            PinPhoto(idea.photo, Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(8.dp)))
        }
        if (idea.voice != null || (host != null && idea.photo == null)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Symbol(if (idea.voice != null) Mark.Mic else Mark.Connect, text, 22.dp)
                val detail = if (idea.voice != null) "Voice" else host?.takeUnless { it == headline }
                if (detail != null) Text(detail, color = text, fontWeight = FontWeight.Medium,
                    fontSize = 19.sp, lineHeight = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (headline.isNotBlank()) {
            Text(headline, color = text, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 29.sp,
                maxLines = if (idea.photo != null) 1 else 3, overflow = TextOverflow.Ellipsis)
        }
    }
}
