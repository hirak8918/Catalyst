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
fun CatalystTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        typography = catalystType,
        colorScheme = lightColorScheme(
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
    Spacer(modifier.fillMaxSize().background(field).drawWithCache {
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
        onDrawBehind { drawPoints(dots, PointMode.Points, ink.copy(.17f), diameter, StrokeCap.Round) }
    })
}

internal fun Modifier.paper(color: Color, highlighted: Boolean = false): Modifier {
    val shape = RoundedCornerShape(14.dp)
    return background(color, shape).border(if (highlighted) 2.dp else 1.dp,
        if (highlighted) red else ink.copy(.16f), shape)
}

@Composable
fun StickyPaper(idea: Idea, highlighted: Boolean, lifted: Boolean, modifier: Modifier = Modifier) {
    val url = remember(idea.title, idea.body) { idea.webLink() }
    val caption = idea.title.ifBlank { idea.body.take(120) }
    Column(
        modifier.paper(paperColors[idea.color], highlighted || lifted).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (idea.photo != null) {
            PinPhoto(idea.photo, Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(8.dp)))
            if (caption.isNotBlank()) Text(caption, color = ink, fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else if (url != null) {
            LinkCard(url, idea.title, Modifier.fillMaxWidth().weight(1f))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("N° " + idea.id.toString().padStart(2, '0'), color = ink.copy(.7f),
                    fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (idea.title.isNotBlank()) Text(idea.title, color = ink, fontSize = 18.sp,
                    lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = if (idea.body.isBlank()) 4 else 2,
                    overflow = TextOverflow.Ellipsis)
                if (idea.body.isNotBlank()) Text(idea.body.take(500), color = ink.copy(.81f), fontSize = 14.sp,
                    lineHeight = 18.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
            }
        }
        if (idea.voice != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Symbol(Mark.Mic, red, 17.dp)
                Text("Voice note", fontWeight = FontWeight.SemiBold, color = ink, fontSize = 13.sp, maxLines = 1)
            }
        }
    }
}
