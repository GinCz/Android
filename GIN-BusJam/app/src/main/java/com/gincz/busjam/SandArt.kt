package com.gincz.busjam

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.sin
import kotlin.math.roundToInt

internal val Ink = Color(0xFF214367)
internal val Gold = Color(0xFFFFCF51)

internal val Hue.paint get() = when (this) {
    Hue.RED -> Color(0xFFE32424)
    Hue.BLUE -> Color(0xFF136BE0)
    Hue.GREEN -> Color(0xFF54CA37)
    Hue.YELLOW -> Color(0xFFFFDE1A)
    Hue.VIOLET -> Color(0xFF8E33D6)
    Hue.ORANGE -> Color(0xFFFF921E)
    Hue.TEAL -> Color(0xFF0ED9E6)
    Hue.CREAM -> Color(0xFFF6E7CA)
    Hue.PINK -> Color(0xFFEF52A4)
}

internal val Hue.label get() = when (this) {
    Hue.RED -> "Красный"
    Hue.BLUE -> "Синий"
    Hue.GREEN -> "Зелёный"
    Hue.YELLOW -> "Жёлтый"
    Hue.VIOLET -> "Фиолетовый"
    Hue.ORANGE -> "Оранжевый"
    Hue.TEAL -> "Бирюзовый"
    Hue.CREAM -> "Кремовый"
    Hue.PINK -> "Розовый"
}

internal val Hue.artPaint: Int get() = when (this) {
    Hue.RED -> 0xFFD91818.toInt()
    Hue.BLUE -> 0xFF0F5FD6.toInt()
    Hue.GREEN -> 0xFF4ED42A.toInt()
    Hue.YELLOW -> 0xFFFFE31A.toInt()
    Hue.VIOLET -> 0xFF8B2ED4.toInt()
    Hue.ORANGE -> 0xFFFF931A.toInt()
    Hue.TEAL -> 0xFF08DCF0.toInt()
    Hue.CREAM -> 0xFFF9ECD4.toInt()
    Hue.PINK -> 0xFFF558A8.toInt()
}

internal val Hue.sandPaint: Color get() = Color(artPaint)

internal class SandPicture(private val level: Level) {
    private val width = SandPile.WIDTH * 3
    private val height = SandPile.HEIGHT * 3
    private val colors = Hue.entries.map { it.artPaint }

    fun bitmap(pile: SandPile): Bitmap {
        val painted = IntArray(width * height)
        for (y in 0 until height) {
            val fraction = y.toFloat() / height
            val warp = if (level.warpedArt) {
                (sin(fraction * 12f) * 5 + sin(fraction * 25f) * 2).roundToInt()
            } else 0
            val depth = SandPile.HEIGHT - 1 - y / 3
            val row = y / 3
            for (x in 0 until width) {
                val column = ((x + warp) / 3).coerceIn(pile.columns.indices)
                val grain = pile.columns[column].getOrNull(depth)
                val base = if (grain == null) cleared else colors[grain - 'A']
                val shade = if (grain == null) {
                    if (x % 3 == 0 || y % 3 == 0) -6 else 0
                } else ((column * 37 + depth * 71) xor (row * 13)) % 19 - 9
                val speck = if (grain != null && ((x * 31 + y * 17) xor (x * y)) % 29 == 0) -20 else 0
                painted[y * width + x] = jitter(base, shade + speck)
            }
        }
        return Bitmap.createBitmap(painted, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun jitter(color: Int, shift: Int): Int {
        val red = (((color shr 16) and 255) + shift).coerceIn(0, 255)
        val green = (((color shr 8) and 255) + shift).coerceIn(0, 255)
        val blue = ((color and 255) + shift).coerceIn(0, 255)
        return (255 shl 24) or (red shl 16) or (green shl 8) or blue
    }

    private companion object {
        val cleared = Color(0xFF3D454B).toArgb()
    }
}

internal class SandPattern(private val number: Int, private val palette: List<Hue>) {
    fun create(): SandPile = if (number == 1) {
        stripes(listOf(Hue.BLUE, Hue.TEAL, Hue.CREAM, Hue.YELLOW, Hue.ORANGE, Hue.ORANGE, Hue.RED))
    } else SandPile(List(SandPile.WIDTH) { column ->
        buildString {
            repeat(SandPile.HEIGHT) { depth ->
                val x = (column + .5f) * 100f / SandPile.WIDTH
                val y = (SandPile.HEIGHT - depth - .5f) * 100f / SandPile.HEIGHT
                val hue = pigment(x, y)
                append(SandPile.grain(if (hue in palette) hue else palette[hue.ordinal % palette.size]))
            }
        }
    })

    private fun pigment(x: Float, y: Float): Hue = when (number) {
        2 -> toucan(x, y)
        3 -> burger(x, y)
        10 -> temple(x, y)
        12 -> cherries(x, y)
        24 -> chick(x, y)
        else -> when (number % 5) {
            0 -> jewel(x, y)
            1 -> bands(x, y)
            2 -> sail(x, y)
            3 -> jewel(x, y)
            else -> sail(x, y)
        }
    }

    private fun bands(x: Float, y: Float): Hue {
        val wave = x + sin(y * .075f) * 7f + sin(y * .17f) * 2.2f
        return palette[(wave / 100f * palette.size).toInt().coerceIn(palette.indices)]
    }

    private fun toucan(x: Float, y: Float): Hue = when {
        ellipse(x, y, 13f, 16f, 7f, 9f) -> Hue.YELLOW
        ellipse(x, y, 60f, 31f, 2f, 2f) -> Hue.BLUE
        ellipse(x, y, 64f, 37f, 12f, 19f) -> Hue.CREAM
        ellipse(x, y, 74f, 63f, 16f, 25f) -> Hue.TEAL
        ellipse(x, y, 65f, 63f, 19f, 27f) && x < 60 -> Hue.YELLOW
        ellipse(x, y, 65f, 55f, 20f, 34f) -> Hue.BLUE
        ellipse(x, y, 34f, 38f, 21f, 15f) && y < 54 - (x - 14) * .23f ->
            if (y < 43 - (x - 17) * .18f) Hue.ORANGE else Hue.RED
        y > 75 + sin(x * .2f) * 9f && x < 35 -> Hue.TEAL
        y > 87 + sin(x * .24f) * 7f && x > 61 -> Hue.RED
        y > 89 - sin(x * .08f) * 3f && x in 29f..70f -> Hue.ORANGE
        else -> Hue.CREAM
    }

    private fun burger(x: Float, y: Float): Hue = when {
        ellipse(x, y, 90f, 16f, 13f, 14f) -> Hue.YELLOW
        ellipse(x, y, 50f, 32f, 31f, 20f) && y < 38f -> {
            val seed = ((x.toInt() / 6 + y.toInt() / 5) * 13) % 11 == 0 && y < 33f
            if (seed) Hue.YELLOW else Hue.ORANGE
        }
        x in 18f..82f && y in 38f..54f -> Hue.RED
        x in 18f..82f && y in 54f..63f -> Hue.GREEN
        x in 18f..82f && y in 63f..71f -> Hue.YELLOW
        ellipse(x, y, 50f, 70f, 31f, 12f) && y >= 71f -> Hue.ORANGE
        y in 75f..88f && x in 10f..90f -> Hue.BLUE
        y > 88f && x in 65f..92f -> Hue.RED
        else -> Hue.CREAM
    }

    private fun cherries(x: Float, y: Float): Hue = when {
        ellipse(x, y, 33f, 67f, 2.5f, 3f) || ellipse(x, y, 64f, 67f, 2.4f, 2.8f) -> Hue.CREAM
        ellipse(x, y, 38f, 77f, 12f, 19f) || ellipse(x, y, 70f, 77f, 13f, 18f) -> Hue.RED
        y in 7f..65f && (kotlin.math.abs(x - (60f - y * .31f)) < 1.2f ||
            kotlin.math.abs(x - (55f + y * .24f)) < 1.3f) -> Hue.GREEN
        ellipse(x, y, 42f, 25f, 11f, 5f) && kotlin.math.abs(y - (49f - x * .6f)) < 8f -> Hue.GREEN
        y > 84 + sin(x * .11f) * 6f -> Hue.PINK
        y > 66 -> Hue.CREAM
        else -> Hue.BLUE
    }

    private fun temple(x: Float, y: Float): Hue = when {
        x in 43f..57f && y > 53f && y < 80f -> Hue.BLUE
        y in 49f..78f && x in 27f..73f && (x < 37f || x > 63f) -> Hue.YELLOW
        y in 46f..85f && x in 24f..76f -> Hue.ORANGE
        y in 28f..47f && kotlin.math.abs(x - 50) < (y - 19) * 1.6f -> Hue.RED
        y in 12f..28f && kotlin.math.abs(x - 50) < (y - 7) * 1.3f -> Hue.RED
        ellipse(x, y, 50f, 15f, 7f, 13f) -> Hue.VIOLET
        y > 83f && kotlin.math.abs(x - 50) < (y - 66) * .55f -> Hue.CREAM
        y > 76f + sin(x * .17f) * 14f -> Hue.PINK
        else -> Hue.BLUE
    }

    private fun chick(x: Float, y: Float): Hue = when {
        x in 44f..55f && y in 49f..57f -> Hue.ORANGE
        (x in 32f..36f || x in 62f..66f) && y in 44f..50f -> Hue.VIOLET
        (x in 29f..37f || x in 62f..70f) && y in 53f..61f -> Hue.PINK
        ellipse(x, y, 49f, 73f, 28f, 16f) -> if ((x.toInt() / 8 + y.toInt() / 7) % 3 == 0) Hue.VIOLET else Hue.BLUE
        ellipse(x, y, 50f, 44f, 29f, 31f) || ellipse(x, y, 75f, 72f, 21f, 9f) -> Hue.YELLOW
        ellipse(x, y, 44f, 12f, 9f, 7f) || ellipse(x, y, 53f, 12f, 8f, 12f) -> Hue.ORANGE
        y > 83f && x % 22f < 7f -> Hue.GREEN
        else -> Hue.VIOLET
    }

    private fun jewel(x: Float, y: Float): Hue {
        val distance = kotlin.math.abs(x - 50f) + kotlin.math.abs(y - 50f) * .9f
        val offset = if (x + y > 100 && distance < 45) 2 else 0
        return palette[(distance.toInt() / 11 + offset) % palette.size]
    }

    private fun sail(x: Float, y: Float): Hue = when {
        y > 78f + sin(x * .18f) * 4f -> palette[0]
        y > 66f && y < 75f + sin(x * .05f) * 4f && x in 22f..82f -> palette[1]
        y in 16f..64f && kotlin.math.abs(x - 52) < (y - 16) * .65f -> palette[2]
        ellipse(x, y, 83f, 18f, 9f, 11f) -> palette.last()
        else -> palette[3 % palette.size]
    }

    private fun ellipse(x: Float, y: Float, cx: Float, cy: Float, rx: Float, ry: Float): Boolean {
        val a = (x - cx) / rx
        val b = (y - cy) / ry
        return a * a + b * b < 1f
    }

    companion object {
        fun stripes(palette: List<Hue>) = SandPile(List(SandPile.WIDTH) { column ->
            SandPile.grain(palette[column * palette.size / SandPile.WIDTH]).toString().repeat(SandPile.HEIGHT)
        })
    }
}
