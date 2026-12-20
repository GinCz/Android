package com.gincz.busjam

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.sin
import kotlin.random.Random

internal val Ink = Color(0xFF214367)
internal val Gold = Color(0xFFFFCF51)

internal val Hue.paint get() = when (this) {
    Hue.RED -> Color(0xFFE83735)
    Hue.BLUE -> Color(0xFF1574C7)
    Hue.GREEN -> Color(0xFF62C342)
    Hue.YELLOW -> Color(0xFFFFDC26)
    Hue.VIOLET -> Color(0xFF8C36CE)
    Hue.ORANGE -> Color(0xFFFF952A)
    Hue.TEAL -> Color(0xFF11D5D5)
    Hue.CREAM -> Color(0xFFF9E8BF)
    Hue.PINK -> Color(0xFFEB5AA5)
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

internal class SandPicture(private val level: Level) {
    val width = 112
    val height = 76
    private val random = Random(level.number * 199)
    private val palette = level.sand.map { it.hue }.distinct()
    private val pixels = Array(width * height) { index ->
        pigment((index % width + .5f) * 100f / width, (index / width + .5f) * 100f / height)
    }
    private val tint = IntArray(pixels.size) { jitter(pixels[it].paint.toArgb(), random.nextInt(-17, 18)) }
    private val remainingOrder = pixels.indices.sortedWith(
        compareByDescending<Int> { (it / width) / 2 }.thenBy { randomRanks[it % randomRanks.size] },
    ).groupBy { pixels[it] }
    private val totals = level.sand.groupingBy { it.hue }.fold(0) { total, band -> total + band.volume }

    fun bitmap(round: Round): Bitmap {
        val drained = HashMap<Hue, Int>()
        repeat(round.sandIndex) {
            val band = level.sand[it]
            drained[band.hue] = drained.getOrDefault(band.hue, 0) + band.volume
        }
        level.sand.getOrNull(round.sandIndex)?.let { band ->
            drained[band.hue] = drained.getOrDefault(band.hue, 0) + round.sandUsed
        }
        val painted = tint.copyOf()
        for ((hue, positions) in remainingOrder) {
            val total = totals[hue] ?: continue
            val erase = positions.size * drained.getOrDefault(hue, 0) / total
            for (index in 0 until erase) painted[positions[index]] = cleared
        }
        return Bitmap.createBitmap(painted, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun pigment(x: Float, y: Float): Hue = when (level.number) {
        1 -> bands(x, y)
        2 -> toucan(x, y)
        10 -> temple(x, y)
        12 -> cherries(x, y)
        24 -> chick(x, y)
        else -> when (level.number % 5) {
            0 -> jewel(x, y)
            1 -> bands(x, y)
            2 -> sail(x, y)
            3 -> jewel(x, y)
            else -> sail(x, y)
        }
    }

    private fun bands(x: Float, y: Float): Hue {
        val stripes = if (level.number == 1) {
            listOf(Hue.BLUE, Hue.TEAL, Hue.CREAM, Hue.YELLOW, Hue.ORANGE, Hue.RED)
        } else palette
        val wave = x + sin(y * .075f) * 7f + sin(y * .17f) * 2.2f
        return stripes[(wave / 100f * stripes.size).toInt().coerceIn(stripes.indices)]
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

    private fun jitter(color: Int, shift: Int): Int {
        val red = (((color shr 16) and 255) + shift).coerceIn(0, 255)
        val green = (((color shr 8) and 255) + shift).coerceIn(0, 255)
        val blue = ((color and 255) + shift).coerceIn(0, 255)
        return (255 shl 24) or (red shl 16) or (green shl 8) or blue
    }

    private companion object {
        val randomRanks = Random(501).let { r -> IntArray(379) { r.nextInt() } }
        val cleared = Color(0xFFF3ECE0).toArgb()
    }
}
