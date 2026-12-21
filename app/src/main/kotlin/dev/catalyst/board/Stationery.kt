package dev.catalyst.board

import androidx.core.graphics.createBitmap
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

internal val ink = Color(0xff201c18)
internal val cream = Color(0xfff6ebd1)
internal val yellow = Color(0xffffd85c)
internal val red = Color(0xffaa2021)
internal val typewriter = FontFamily(Font(R.font.courier_prime_bold, FontWeight.Bold))
internal val headline = FontFamily(Font(R.font.anton))
internal val snap = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

val paperColors = listOf(
    Color(0xfff7dc80),
    Color(0xffefada4),
    Color(0xffbcd0a2),
    Color(0xffacd1df),
    cream,
)

@Composable
fun CatalystTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = red,
            onPrimary = Color.White,
            surface = cream,
            onSurface = ink,
            background = ink,
            onBackground = cream,
        ),
        content = content,
    )
}

// One tile shared by the board and every piece of paper. No random work during pan or zoom.
internal val grain by lazy {
    val side = 256
    val random = Random(35)
    val pixels = IntArray(side * side) {
        val value = random.nextInt(256)
        android.graphics.Color.rgb(value, value, value)
    }
    val tile = createBitmap(side, side)
    tile.setPixels(pixels, 0, side, 0, 0, side, side)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    val canvas = android.graphics.Canvas(tile)
    repeat(1900) {
        val x = random.nextFloat() * side
        val y = random.nextFloat() * side
        paint.color = if (random.nextBoolean()) 0xaa000000.toInt() else 0xaaffffff.toInt()
        paint.strokeWidth = random.nextFloat() * 2f
        canvas.drawLine(x, y, x + random.nextFloat() * 8f - 4f, y + random.nextFloat() * 6f - 3f, paint)
    }
    ShaderBrush(ImageShader(tile.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

@Composable
fun BoardSurface(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(
            Brush.radialGradient(
                colors = listOf(Color(0xff443124), Color(0xff30221b), Color(0xff15110e)),
                center = Offset(size.width * .43f, size.height * .43f),
                radius = size.maxDimension * .64f,
            )
        )
        drawRect(grain, alpha = .115f)
        val interval = 54.dp.toPx()
        val radius = 2.3.dp.toPx()
        val registration = cream.copy(alpha = .16f)
        for (i in 0..(size.width / interval).toInt()) {
            for (j in 0..(size.height / interval).toInt()) {
                val point = Offset((i + .5f) * interval, (j + .5f) * interval)
                val dx = Offset(radius, 0f)
                val dy = Offset(0f, radius)
                drawLine(registration, point - dx, point + dx, .7.dp.toPx())
                drawLine(registration, point - dy, point + dy, .7.dp.toPx())
            }
        }
    }
}

internal fun DrawScope.drawPin(at: Offset, radius: Float) {
    val light = at - Offset(radius * .35f, radius * .4f)
    drawCircle(Color(0x38000000), radius * 1.13f, at + Offset(radius * .32f, radius * .53f))
    drawCircle(Color(0x65000000), radius, at + Offset(radius * .15f, radius * .34f))
    drawCircle(Color(0xff640e0e), radius, at + Offset(0f, radius * .16f))
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xffff8c75), Color(0xffe52c28), Color(0xff991418)),
            center = light,
            radius = radius * 1.4f,
        ),
        radius,
        at,
    )
    drawCircle(Color(0xaffffbec), radius * .21f, light)
}

internal fun Modifier.paper(
    color: Color,
    pin: Boolean = false,
    highlighted: Boolean = false,
    lift: () -> Float = { 0f },
) = drawWithCache {
    val (w, h) = size
    val nick = 1.2.dp.toPx()
    val edge = Path().apply {
        moveTo(0f, nick)
        lineTo(w * .47f, 0f)
        lineTo(w, nick)
        lineTo(w - nick * .4f, h * .53f)
        lineTo(w, h - nick * 2f)
        lineTo(w * .77f, h)
        lineTo(w * .36f, h - nick)
        lineTo(nick, h)
        close()
    }
    val lighting = Brush.linearGradient(
        listOf(Color(0x2ffefbe9), Color.Transparent, Color(0x0f502e06), Color(0x2bfff8dc)),
        start = Offset(0f, 0f),
        end = Offset(w * .3f, h),
    )
    onDrawBehind {
        val extra = lift() * 7.dp.toPx()
        translate(2.dp.toPx() + extra * .5f, 4.dp.toPx() + extra) {
            drawPath(edge, Color(0x38000000), style = Stroke(2.dp.toPx() + extra))
            drawPath(edge, Color(0x38000000))
        }
        translate(1.dp.toPx(), 1.8.dp.toPx()) { drawPath(edge, Color(0x55000000)) }
        if (highlighted) {
            drawPath(edge, cream, style = Stroke(10.dp.toPx()))
            drawPath(edge, red, style = Stroke(6.dp.toPx()))
        }
        drawPath(edge, color)
        drawPath(edge, lighting)
        clipPath(edge) { drawRect(grain, alpha = .055f) }
        if (pin) drawPin(Offset(w / 2, 12.dp.toPx()), 7.dp.toPx())
    }
}

@Composable
fun StickyPaper(
    idea: Idea,
    highlighted: Boolean,
    lifted: Boolean,
    modifier: Modifier = Modifier,
) {
    val lift by animateFloatAsState(if (lifted) 1f else 0f, tween(140, easing = snap), label = "Shadow")
    Column(
        modifier
            .paper(paperColors[idea.color], pin = true, highlighted = highlighted, lift = { lift })
            .padding(start = 13.dp, end = 13.dp, top = 26.dp, bottom = 11.dp),
    ) {
        if (idea.title.isNotBlank()) {
            Text(
                idea.title,
                color = ink,
                fontSize = 18.sp,
                lineHeight = 20.sp,
                fontFamily = typewriter,
                letterSpacing = (-.55).sp,
                maxLines = if (idea.body.isBlank()) 5 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(5.dp))
        }
        if (idea.body.isNotBlank()) {
            Text(
                idea.body.take(500),
                color = ink,
                fontSize = 14.sp,
                lineHeight = 17.sp,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
