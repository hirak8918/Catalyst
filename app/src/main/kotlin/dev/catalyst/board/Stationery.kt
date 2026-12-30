@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package dev.catalyst.board

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val ink = Color(0xff161618)
internal val cream = Color(0xfffafafa)
internal val field = Color(0xfff1f1ef)
internal val red = Color(0xffc52a20)
internal val signal = Color(0xffff5145)
internal val catalystFont = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(R.font.space_medium, weight = weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    }
)

private val catalystType = with(Typography()) {
    copy(
        displayLarge = displayLarge.copy(fontFamily = catalystFont),
        displayMedium = displayMedium.copy(fontFamily = catalystFont),
        displaySmall = displaySmall.copy(fontFamily = catalystFont),
        headlineLarge = headlineLarge.copy(fontFamily = catalystFont),
        headlineMedium = headlineMedium.copy(fontFamily = catalystFont),
        headlineSmall = headlineSmall.copy(fontFamily = catalystFont),
        titleLarge = titleLarge.copy(fontFamily = catalystFont),
        titleMedium = titleMedium.copy(fontFamily = catalystFont),
        titleSmall = titleSmall.copy(fontFamily = catalystFont),
        bodyLarge = bodyLarge.copy(fontFamily = catalystFont),
        bodyMedium = bodyMedium.copy(fontFamily = catalystFont),
        bodySmall = bodySmall.copy(fontFamily = catalystFont),
        labelLarge = labelLarge.copy(fontFamily = catalystFont),
        labelMedium = labelMedium.copy(fontFamily = catalystFont),
        labelSmall = labelSmall.copy(fontFamily = catalystFont),
    )
}

internal val snap = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

val paperColors = listOf(cream, Color(0xfff4dcd9), Color(0xffdbe7d9), Color(0xffdce5f3), Color(0xffe4e3e1))

@Composable
fun CatalystTheme(dark: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(
        typography = catalystType,
        colorScheme = if (dark) darkColorScheme(
            primary = Color(0xffff8c7e), onPrimary = ink,
            background = Color(0xff111113), onBackground = cream,
            surface = Color(0xff242427), onSurface = cream,
            surfaceContainerHigh = Color(0xff29292d),
            surfaceVariant = Color(0xff343437), onSurfaceVariant = Color(0xffd4d3d7),
        ) else lightColorScheme(
            primary = red,
            onPrimary = Color.White,
            surface = cream,
            onSurface = ink,
            background = field,
            onBackground = ink,
            surfaceContainerHigh = cream,
        ),
        content = content,
    )
}

@Composable
fun BoardSurface(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Spacer(modifier.fillMaxSize().background(colors.background).drawWithCache {
        val interval = 22.dp.toPx()
        val diameter = 1.7.dp.toPx()
        val bounds = size
        val dots = buildList {
            for (i in 0..(bounds.width / interval).toInt()) {
                for (j in 0..(bounds.height / interval).toInt()) {
                    add(Offset((i + .5f) * interval, (j + .5f) * interval))
                }
            }
        }
        onDrawBehind { drawPoints(dots, PointMode.Points, colors.onBackground.copy(.17f), diameter, StrokeCap.Round) }
    })
}

private val nightPapers = listOf(Color(0xff29292d), Color(0xff562f33), Color(0xff2c4439),
    Color(0xff2a3b56), Color(0xff444448))

@Composable
internal fun canvasPalette(): List<Color> =
    if (MaterialTheme.colorScheme.background.luminance() < .5f) nightPapers else paperColors

@Composable
internal fun cardColors(idea: Idea) = canvasPalette()[idea.color] to MaterialTheme.colorScheme.onBackground

internal fun Modifier.paper(color: Color, highlighted: Boolean = false): Modifier {
    val shape = RoundedCornerShape(14.dp)
    return background(color, shape).border(if (highlighted) 2.dp else 1.dp,
        if (highlighted) signal else (if (color.luminance() < .5f) cream else ink).copy(.16f), shape)
}

@Composable
fun StickyPaper(idea: Idea, highlighted: Boolean, lifted: Boolean, modifier: Modifier = Modifier) {
    val url = remember(idea.title, idea.body) { idea.webLink() }
    val (background, foreground) = cardColors(idea)
    val caption = idea.title.ifBlank { idea.body.trimStart().take(100).substringBefore('\n') }
    Column(
        modifier.paper(background, highlighted || lifted).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (idea.photo != null) {
            PinPhoto(idea.photo, Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(8.dp)))
            if (caption.isNotBlank()) Text(caption, color = foreground, fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else if (url != null) {
            LinkCard(url, caption, Modifier.fillMaxWidth().weight(1f), foreground = foreground)
        } else {
            val details = if (idea.title.isBlank()) idea.body.trimStart().drop(caption.length).trimStart() else idea.body
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (caption.isNotBlank()) Text(caption, color = foreground, fontSize = 19.sp,
                    lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = if (details.isBlank()) 4 else 2,
                    overflow = TextOverflow.Ellipsis)
                if (details.isNotBlank()) Text(details.take(500), color = foreground.copy(.81f), fontSize = 14.sp,
                    lineHeight = 18.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
            }
        }
        if (idea.voice != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Symbol(Mark.Mic, MaterialTheme.colorScheme.primary, 17.dp)
                Text("Voice note", fontWeight = FontWeight.SemiBold, color = foreground, fontSize = 13.sp, maxLines = 1)
            }
        }
    }
}
