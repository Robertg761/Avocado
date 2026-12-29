package app.daystride.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.daystride.data.Meal
import kotlin.math.min
import kotlin.random.Random

private fun DrawScope.shape(color: Long, draw: Path.() -> Unit) {
    drawPath(Path().apply(draw), Color(color))
}

/** An original layered landscape. The right-aligned art keeps the text area calm on narrow displays. */
private fun DrawScope.shape(color: Color, draw: Path.() -> Unit) {
    drawPath(Path().apply(draw), color)
}

@Composable
fun Hills(modifier: Modifier = Modifier, night: Boolean = colors.dark) {
    val theme = colors
    Canvas(modifier.clipToBounds()) {
        val dark = theme.landscape
        val skyCenter = Offset(289f, if (night) 49f else 57f)
        val sun = if (night) Color(0xFFFAEAC1) else Color(0xFFFFD089)
        drawRect(dark)
        val s = min(size.width / 351f, size.height / 150f)
        withTransform({
            translate(left = size.width - s * 351, top = size.height - s * 150)
            scale(s, s, Offset.Zero)
        }) {
            drawRect(
                Brush.radialGradient(
                    listOf(if (night) Color(0xFF788EB7) else Color(0xFFFFBC8A),
                        theme.ridge(if (night) .54f else .79f), dark),
                    center = Offset(291f, 72f), radius = 144f,
                ), size = Size(351f, 150f)
            )
            if (size.height > 150f * s + 4f) {
                drawRect(Brush.verticalGradient(listOf(dark, Color.Transparent), endY = 34f), size = Size(351f, 34f))
            }
            if (night) {
                val random = Random(17)
                repeat(30) { drawCircle(Color.White.copy(alpha = .55f), .65f, Offset(198 + random.nextFloat() * 149, random.nextFloat() * 78)) }
            }
            drawCircle(sun.copy(alpha = .12f), 40f, skyCenter)
            drawCircle(sun.copy(alpha = .18f), 32f, skyCenter)
            if (night) {
                val moon = Path().apply { addOval(Rect(Offset(289f, 49f), 21f)) }
                val shadow = Path().apply { addOval(Rect(Offset(280f, 42f), 19f)) }
                drawPath(Path.combine(PathOperation.Difference, moon, shadow), sun)
            } else drawCircle(sun, 24f, Offset(289f, 57f))
            if (!night) {
                shape(0x77FFF0BD) {
                    moveTo(233f, 43f); cubicTo(239f, 42f, 241f, 39f, 246f, 40f)
                    cubicTo(251f, 35f, 257f, 37f, 259f, 40f); quadraticTo(270f, 41f, 276f, 43f); close()
                }
                shape(0x80FFF2C1) {
                    moveTo(301f, 56f); quadraticTo(310f, 55f, 315f, 52f)
                    quadraticTo(321f, 49f, 326f, 53f); quadraticTo(337f, 54f, 343f, 56f); close()
                }
            }
            shape(theme.ridge(.69f)) {
                moveTo(171f, 111f); lineTo(214f, 74f); lineTo(225f, 76f); lineTo(251f, 57f)
                quadraticTo(255f, 54f, 258f, 56f); lineTo(272f, 68f); lineTo(284f, 72f)
                lineTo(305f, 63f); lineTo(321f, 65f); lineTo(351f, 49f); lineTo(352f, 151f)
                lineTo(151f, 151f); close()
            }
            shape(theme.ridge(.46f)) {
                moveTo(100f, 91f); quadraticTo(144f, 70f, 186f, 65f)
                cubicTo(227f, 60f, 247f, 91f, 273f, 88f)
                cubicTo(302f, 85f, 331f, 66f, 351f, 66f); lineTo(352f, 151f); lineTo(100f, 151f); close()
            }
            shape(theme.ridge(.32f)) {
                moveTo(166f, 94f); quadraticTo(207f, 68f, 243f, 82f)
                quadraticTo(269f, 93f, 292f, 88f); lineTo(324f, 90f); lineTo(352f, 81f)
                lineTo(352f, 150f); lineTo(166f, 151f); close()
            }
            val mid = theme.ridge(.19f)
            val pine = lerp(theme.landscape, Color(0xFF161123), .32f)
            fun tree(x: Float, y: Float, h: Float, color: Color) {
                val w = h * .205f
                drawLine(color, Offset(x, y - h + .5f), Offset(x, y), h * .043f)
                for (i in 0..3) {
                    val top = y - h + i * h * .15f
                    val bottom = top + h * (.36f + .022f * i)
                    val radius = w * (.49f + .19f * i)
                    drawPath(Path().apply {
                        moveTo(x, top); lineTo(x - radius, bottom)
                        quadraticTo(x, bottom - h * .048f, x + radius, bottom); close()
                    }, color)
                }
            }
            for (i in 0..17) {
                val x = 291 + i * 3.95f
                tree(x, 93 - .19f * (x - 290), 7 + (i * 13 % 9).toFloat(), mid)
            }
            shape(theme.ridge(.53f)) {
                moveTo(187f, 109f); quadraticTo(219f, 95f, 253f, 95f)
                cubicTo(311f, 95f, 331f, 78f, 352f, 78f); lineTo(352f, 151f); lineTo(180f, 151f); close()
            }
            shape(theme.ridge(.37f)) {
                moveTo(169f, 97f); cubicTo(232f, 88f, 262f, 109f, 317f, 109f)
                lineTo(351f, 100f); lineTo(352f, 151f); lineTo(159f, 151f); close()
            }
            shape(if (night) 0xFFB4CEF2 else 0xFFFFD59E) {
                moveTo(296f, 91f); cubicTo(259f, 97f, 255f, 100f, 281f, 104f)
                cubicTo(330f, 111f, 309f, 120f, 291f, 128f)
                quadraticTo(252f, 142f, 263f, 151f); lineTo(220f, 151f)
                cubicTo(226f, 137f, 245f, 134f, 280f, 123f)
                cubicTo(305f, 114f, 304f, 110f, 273f, 106f)
                cubicTo(240f, 101f, 261f, 95f, 296f, 91f); close()
            }
            for (i in 0..13) {
                val x = 158f + i * 5.6f
                tree(x, 109 + i * .8f, 13 + (i * 17 % 13).toFloat(), mid)
            }
            shape(theme.ridge(.21f)) {
                moveTo(145f, 85f); quadraticTo(196f, 95f, 214f, 109f)
                quadraticTo(236f, 121f, 266f, 125f); quadraticTo(228f, 138f, 222f, 151f)
                lineTo(145f, 151f); close()
            }
            tree(207f, 119f, 47f, pine)
            tree(221f, 126f, 33f, pine)
            tree(191f, 121f, 58f, pine)
            tree(330f, 115f, 47f, pine)
            tree(345f, 117f, 61f, pine)
            tree(318f, 119f, 28f, pine)
            shape(pine) {
                moveTo(261f, 151f); cubicTo(272f, 132f, 309f, 126f, 321f, 109f)
                quadraticTo(334f, 102f, 352f, 100f); lineTo(352f, 151f); close()
            }
            shape(dark) {
                moveTo(0f, 101f); lineTo(145f, 101f); quadraticTo(208f, 118f, 242f, 137f)
                quadraticTo(227f, 141f, 222f, 151f); lineTo(0f, 151f); close()
            }
            if (!night) {
                for ((x, y) in listOf(226f to 31f, 213f to 40f, 235f to 45f)) {
                    drawPath(Path().apply {
                        moveTo(x - 4f, y); quadraticTo(x - 1f, y, x, y + 2f)
                        quadraticTo(x + 1f, y - 1f, x + 4f, y - 1f)
                    }, pine, style = Stroke(1.3f, cap = StrokeCap.Round))
                }
            }
            drawRect(Brush.horizontalGradient(0f to dark, .39f to dark, .64f to dark.copy(alpha = .06f), 1f to Color.Transparent,
                endX = 351f), size = Size(351f, 151f))
        }
    }
}

/** Tiny hand-drawn food illustrations, sized to keep the meal list easy to scan. */
@Composable
fun MealArt(meal: Meal, size: Dp = 48.dp) {
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 48f, pivot = Offset.Zero) {
            val cream = Color(0xFFFFFAE9)
            val orange = Color(0xFFFFAC34)
            val green = Color(0xFF61A761)
            val red = Color(0xFFE56A4F)
            fun oval(c: Color, x: Int, y: Int, w: Int, h: Int) =
                drawOval(c, Offset(x.toFloat(), y.toFloat()), Size(w.toFloat(), h.toFloat()))
            fun dot(c: Color, x: Int, y: Int, radius: Float) = drawCircle(c, radius, Offset(x.toFloat(), y.toFloat()))
            fun stick(c: Color, x: Int, y: Int, a: Int, b: Int, width: Float) =
                drawLine(c, Offset(x.toFloat(), y.toFloat()), Offset(a.toFloat(), b.toFloat()), width, StrokeCap.Round)
            when (meal) {
                Meal.Breakfast -> {
                    dot(Color(0xFFFFE7C6), 24, 24, 23f)
                    rotate(-16f, Offset(24f, 24f)) {
                        fun bread(c: Long, bottom: Float, inset: Float) {
                            shape(c) {
                                moveTo(12f + inset, 20f); cubicTo(0f + inset, 9f, 20f, 6f + inset, 24f, 8f + inset)
                                cubicTo(36f, 6f + inset, 45f - inset, 14f, 36f - inset, 20f)
                                lineTo(36f - inset, bottom); quadraticTo(36f - inset, bottom + 3, 32f, bottom + 3)
                                lineTo(16f, bottom + 3); quadraticTo(12f + inset, bottom + 3, 12f + inset, bottom); close()
                            }
                        }
                        bread(0xFFBA6F34, 35f, 0f)
                        bread(0xFFF3B964, 32.5f, 2.5f)
                        oval(cream, 13, 16, 20, 14); oval(cream, 19, 12, 12, 21)
                        dot(orange, 24, 22, 5.3f); dot(Color(0xFFFFD266), 22, 20, 1.6f)
                    }
                }
                Meal.Lunch -> {
                    dot(Color(0xFFDBF0D9), 24, 24, 23f)
                    oval(Color(0xFF327661), 6, 18, 36, 12)
                    dot(green, 15, 19, 7.5f); dot(Color(0xFF448E54), 23, 15, 6.5f)
                    dot(Color(0xFFA2C94E), 32, 18, 7f); dot(red, 20, 21, 5.5f)
                    dot(Color(0xFFF58A56), 18, 19, 1.6f); dot(orange, 30, 22, 4f)
                    stick(Color(0xFF589754), 10, 16, 17, 23, 2f)
                    shape(0xFF2D8D79) {
                        moveTo(6f, 22f); quadraticTo(24f, 28f, 42f, 22f)
                        quadraticTo(39f, 39f, 24f, 39f); quadraticTo(9f, 39f, 6f, 22f); close()
                    }
                    stick(Color(0xFF95D1B4), 12, 27, 16, 32, 2.2f)
                }
                Meal.Dinner -> {
                    dot(Color(0xFFDEEAF4), 24, 24, 23f)
                    dot(Color(0xFFABC5D4), 24, 25, 17f); dot(cream, 24, 23, 17f)
                    dot(green, 17, 16, 5.5f); dot(Color(0xFF82BD5E), 24, 15, 5f)
                    dot(orange, 31, 17, 4f); dot(orange, 33, 24, 3.5f)
                    rotate(26f, Offset(21f, 26f)) {
                        drawRoundRect(Color(0xFFBC523D), Offset(11f, 22f), Size(22f, 12f), CornerRadius(5f))
                        drawRoundRect(Color(0xFFF78963), Offset(11f, 20f), Size(22f, 12f), CornerRadius(5f))
                        for (x in listOf(17, 22, 27)) stick(Color(0xFFFFCA92), x, 22, x - 2, 29, 1.8f)
                    }
                }
                Meal.Snacks -> {
                    dot(Color(0xFFFFE1DA), 24, 24, 23f)
                    stick(Color(0xFF835F42), 24, 19, 21, 9, 2.6f)
                    rotate(-27f, Offset(30f, 12f)) { oval(green, 24, 9, 12, 6) }
                    oval(red, 10, 15, 19, 22); oval(red, 20, 15, 18, 22)
                    oval(red, 14, 24, 13, 16); oval(red, 21, 24, 13, 16)
                    rotate(25f, Offset(16f, 22f)) { oval(Color(0xFFFFB5A0), 14, 19, 3, 7) }
                }
            }
        }
    }
}
