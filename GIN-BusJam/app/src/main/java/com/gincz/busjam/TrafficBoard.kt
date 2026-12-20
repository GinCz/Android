package com.gincz.busjam

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class Journey(val before: Round, val path: List<Cell>, val car: Car)
internal data class BoardMotion(val journey: Journey? = null, val progress: Float = 0f, val blocked: Int = -1)

private val asphalt = Color(0xFF687287)
private val dark = Color(0xFF263B59)
private val light = Color(0xFFF5FAFE)
private val steel = Color(0xFF8DA8BC)
private val frame = Color(0xFFC9DCE9)

private class Track(val width: Float, height: Float, level: Level) {
    val unit = min(width, height * .8f)
    val artworkBottom = height * .405f
    val frameInset = unit * .019f
    val roadHeight = unit * .095f
    val roadTop = artworkBottom + unit * .013f
    val roadY = roadTop + roadHeight * .52f
    val parkingY = roadTop + roadHeight + unit * .054f
    private val gridTop = parkingY + unit * .058f
    val tile = min((width - unit * .052f) / level.columns, (height - gridTop - unit * .017f) / level.rows)
        .coerceAtLeast(1f)
    private val left = (width - tile * level.columns) / 2f
    private val top = gridTop + (height - gridTop - tile * level.rows).coerceAtLeast(0f) * .34f
    fun position(cell: Cell) = Offset(left + tile * (cell.x + .5f), top + tile * (cell.y + .5f))
    fun center(car: Car): Offset = if (car.length == 1) position(car.front)
            else (position(car.front) + position(car.front - car.direction.step)) / 2f
    fun road(index: Int, slots: Int): Offset =
        Offset(width * (.12f + (index + .5f) * .76f / slots), roadY)
}

@Composable
internal fun TrafficBoard(
    level: Level, round: Round, journey: Journey?, motion: () -> BoardMotion, busy: Boolean,
    tap: (Int) -> Unit, extraSlot: () -> Unit, modifier: Modifier = Modifier,
) {
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.BOLD)
        }
    }
    val picture = remember(level) { SandPicture(level) }
    val previous = journey?.before
    val beforeArt = remember(picture, previous?.sandIndex, previous?.sandUsed) {
        previous?.let { picture.bitmap(it).asImageBitmap() }
    }
    val currentArt = remember(picture, round.sandIndex, round.sandUsed) { picture.bitmap(round).asImageBitmap() }
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val road = remember(constraints.maxWidth, constraints.maxHeight, level) {
            Track(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), level)
        }
        Canvas(Modifier.fillMaxSize()) {
            val anim = motion()
            val flight = anim.journey
            val progress = anim.progress
            val shown = if (flight != null && progress < .63f) flight.before else round
            val image = if (flight != null && progress < .73f) beforeArt ?: currentArt else currentArt
            drawArtwork(road, image)
            drawRoad(road, shown, paint)
            for (wall in level.walls) {
                val origin = road.position(wall) - Offset(road.tile * .32f, road.tile * .25f)
                drawRoundRect(steel, origin, Size(road.tile * .64f, road.tile * .5f), CornerRadius(road.tile * .12f))
                repeat(3) { stripe ->
                    val x = origin.x + road.tile * (.08f + stripe * .19f)
                    drawLine(Gold, Offset(x, origin.y + road.tile * .4f),
                        Offset(x + road.tile * .10f, origin.y + road.tile * .1f), road.tile * .045f)
                }
            }
            shown.tunnel?.let {
                drawCircle(dark.copy(alpha = .8f), road.tile * .41f, road.position(it.position))
                drawCircle(frame, road.tile * .33f, road.position(it.position), style = Stroke(road.tile * .055f))
            }
            for (car in shown.field.values) {
                if (car.id == flight?.car?.id) continue
                val shake = if (car.id == anim.blocked) {
                    sin(progress * PI * 6).toFloat() * road.tile * .11f * (1f - progress)
                } else 0f
                drawCar(road.center(car) + Offset(shake, 0f), road.tile, car, paint, moving = false)
                val frost = car.thawAt - shown.moves
                if (frost > 0) caption("❄$frost", road.center(car), road.tile * .27f, Color.White, paint)
            }
            if (flight != null) animateCar(road, flight, round, progress, paint)
        }
        for (car in round.field.values) {
            val center = road.center(car)
            val horizontal = car.length == 2 && car.direction.step.x != 0
            val vertical = car.length == 2 && car.direction.step.y != 0
            val width = road.tile * if (horizontal) 1.94f else .93f
            val height = road.tile * if (vertical) 1.94f else .93f
            val widthDp = with(density) { width.toDp() }
            val heightDp = with(density) { height.toDp() }
            val direction = when (car.direction) {
                Direction.UP -> "вверх"; Direction.RIGHT -> "вправо"; Direction.DOWN -> "вниз"; Direction.LEFT -> "влево"
                Direction.NE -> "вверх и вправо"; Direction.SE -> "вниз и вправо"
                Direction.SW -> "вниз и влево"; Direction.NW -> "вверх и влево"
            }
            Box(
                Modifier.offset { IntOffset((center.x - width / 2).roundToInt(), (center.y - height / 2).roundToInt()) }
                    .size(widthDp, heightDp)
                    .semantics {
                        val color = if (car.hidden) "Скрытый" else car.hue.label
                        contentDescription = "$color автобус, $direction, объём ${car.capacity}"
                    }
                    .clickable(remember(car.id) { MutableInteractionSource() }, null, enabled = !busy, role = Role.Button) {
                        tap(car.id)
                    },
            )
        }
        val plusWidth = road.unit * .124f
        val plusHeight = road.unit * .106f
        Box(
            Modifier.offset { IntOffset((road.width / 2 + plusWidth * .1f).roundToInt(), (road.parkingY - plusHeight / 2).roundToInt()) }
                .size(with(density) { plusWidth.toDp() }, with(density) { plusHeight.toDp() })
                .semantics { contentDescription = "Добавить место на дороге: ${round.conveyor.size} из ${round.slots}" }
                .clickable(remember { MutableInteractionSource() }, null, enabled = !busy && round.slots < 7, role = Role.Button) {
                    extraSlot()
                },
        )
    }
}

private fun DrawScope.drawArtwork(t: Track, image: ImageBitmap) {
    val inset = t.frameInset
    val radius = CornerRadius(t.unit * .064f)
    val bounds = Size(t.width, t.artworkBottom)
    drawRoundRect(steel, size = bounds, cornerRadius = radius)
    drawRoundRect(frame, Offset(inset * .35f, inset * .35f),
        Size(bounds.width - inset * .7f, bounds.height - inset * .85f), radius)
    drawRoundRect(Color(0xFF9CB5C9), Offset(inset, inset),
        Size(bounds.width - inset * 2, bounds.height - inset * 2), CornerRadius(radius.x * .75f))
    val inside = Offset(inset * 1.69f, inset * 1.69f)
    val w = (bounds.width - inside.x * 2).roundToInt()
    val h = (bounds.height - inside.y * 2).roundToInt()
    if (w > 0 && h > 0) {
        val mask = Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(
                left = inside.x, top = inside.y, right = inside.x + w, bottom = inside.y + h,
                cornerRadius = CornerRadius(radius.x * .57f),
            ))
        }
        clipPath(mask) {
            drawImage(image, dstOffset = IntOffset(inside.x.roundToInt(), inside.y.roundToInt()),
                dstSize = IntSize(w, h), filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
        }
    }
}

private fun DrawScope.drawRoad(t: Track, round: Round, paint: Paint) {
    drawRect(asphalt, Offset(0f, t.roadTop), Size(t.width, t.roadHeight))
    for (edge in listOf(t.roadTop, t.roadTop + t.roadHeight)) {
        drawLine(light, Offset(0f, edge), Offset(t.width, edge), t.unit * .004f)
    }
    repeat(18) { i ->
        val x = i * t.width / 18
        drawLine(light.copy(alpha = .9f), Offset(x, t.roadY), Offset(x + t.width * .022f, t.roadY), t.unit * .003f)
    }
    for ((index, cargo) in round.conveyor.withIndex()) {
        val center = t.road(index, round.slots)
        drawCar(center, t.unit * .086f, cargo.car.copy(direction = Direction.RIGHT), paint, moving = true)
        caption("${cargo.sand * 100 / cargo.car.capacity}%", center + Offset(0f, t.roadHeight * .36f),
            t.unit * .027f, Gold, paint)
    }
    val width = t.unit * .147f
    val height = t.unit * .074f
    val pos = Offset((t.width - width) / 2, t.parkingY - height / 2)
    drawRoundRect(dark.copy(alpha = .4f), pos + Offset(0f, height * .22f), Size(width, height), CornerRadius(height * .24f))
    drawRoundRect(Color(0xFF507CE1), pos, Size(width, height), CornerRadius(height * .24f))
    drawRoundRect(light, pos + Offset(width * .066f, height * .09f),
        Size(width * .868f, height * .76f), CornerRadius(height * .14f))
    drawRoundRect(dark, pos + Offset(width * .105f, height * .145f),
        Size(width * .79f, height * .65f), CornerRadius(height * .10f))
    caption("${round.conveyor.size}/${round.slots}", pos + Offset(width * .415f, height * .49f),
        height * .58f, Gold, paint)
    if (round.slots < 7) {
        val plus = pos + Offset(width * .68f, height * .49f)
        drawRoundRect(Color(0xFF82D43B), plus - Offset(height * .19f, height * .22f),
            Size(height * .45f, height * .46f), CornerRadius(height * .075f))
        caption("+", plus + Offset(height * .03f, 0f), height * .56f, light, paint)
    }
}

private fun DrawScope.animateCar(t: Track, move: Journey, round: Round, progress: Float, paint: Paint) {
    if (progress < .66f) {
        val points = move.path.map(t::position)
        val origin = t.center(move.car)
        val offset = origin - t.position(move.car.front)
        val exit = points.last() + offset
        val destination = t.road(move.before.conveyor.size.coerceAtMost(move.before.slots - 1), move.before.slots)
        val margin = if (exit.x < t.width / 2) t.unit * .022f else t.width - t.unit * .022f
        val route = points.map { it + offset } + Offset(margin, exit.y) + Offset(margin, t.roadY) + destination
        val (point, angle) = onRoute(route, (progress / .66f).coerceIn(0f, 1f))
        val size = t.tile * (1f - (progress / .66f) * .25f)
        drawCar(point, size, move.car, paint, moving = true, angle = angle)
    } else if (round.sandIndex != move.before.sandIndex || round.sandUsed != move.before.sandUsed) {
        val streamX = t.width * .57f
        val duration = (progress - .66f) / .34f
        val tint = move.before.conveyor.firstOrNull { it.car.hue == move.car.hue }?.car?.hue ?: move.car.hue
        val surfaceY = t.artworkBottom - t.frameInset * .8f
        repeat(30) { grain ->
            val phase = (duration * 1.7f + grain * .091f) % 1f
            val x = streamX + sin(grain * 2f + phase * 7f) * t.unit * (.019f * phase + .004f)
            val y = surfaceY + (t.roadY - surfaceY) * phase
            val dot = t.unit * (.0040f + (grain % 3) * .0008f)
            drawRect(tint.paint.copy(alpha = 1f - phase * .28f), Offset(x, y), Size(dot, dot))
        }
        drawCar(Offset(streamX, t.roadY), t.unit * .093f, move.car.copy(direction = Direction.RIGHT), paint, moving = true)
        caption("${(duration * 100).roundToInt()}%", Offset(streamX, t.roadY + t.roadHeight * .36f),
            t.unit * .027f, Gold, paint)
    }
}

private fun onRoute(route: List<Offset>, fraction: Float): Pair<Offset, Float> {
    val segments = route.zipWithNext { start, end -> (end - start).getDistance() }
    var distance = segments.sum() * fraction
    for (index in segments.indices) {
        val segment = segments[index]
        if (segment > 0 && distance <= segment) {
            val vector = route[index + 1] - route[index]
            return (route[index] + vector * (distance / segment)) to (atan2(vector.y, vector.x) * 180f / PI.toFloat())
        }
        distance -= segment
    }
    return route.last() to 0f
}

private fun DrawScope.drawCar(
    center: Offset, scale: Float, car: Car, paint: Paint, moving: Boolean,
    angle: Float = atan2(car.direction.step.y.toFloat(), car.direction.step.x.toFloat()) * 180f / PI.toFloat(),
) {
    val length = scale * if (car.length == 2 && !moving) 1.83f else if (car.length == 2) 1.42f else .9f
    val width = scale * .58f
    val color = if (car.hidden) Color(0xFFC6BBAB) else car.hue.paint
    val shadow = mix(color, dark, .51f)
    val highlight = mix(color, Color.White, .42f)
    val left = center.x - length / 2
    val top = center.y - width / 2
    rotate(angle, center) {
        drawRoundRect(dark.copy(alpha = .24f), Offset(left - scale * .02f, top + scale * .13f),
            Size(length * 1.035f, width * 1.04f), CornerRadius(width * .28f))
        for (x in listOf(left + length * .19f, left + length * .81f)) {
            for (y in listOf(top + width * .07f, top + width * .94f)) {
                drawRoundRect(Color(0xFF252A38), Offset(x - scale * .076f, y - scale * .045f),
                    Size(scale * .152f, scale * .09f), CornerRadius(scale * .03f))
            }
        }
        drawRoundRect(shadow, Offset(left, top + width * .06f), Size(length, width), CornerRadius(width * .24f))
        drawRoundRect(Brush.verticalGradient(listOf(highlight, color, shadow), top, top + width * .99f),
            Offset(left, top), Size(length, width * .96f), CornerRadius(width * .24f))
        drawRoundRect(Color(0xFF223D54), Offset(left + length * .72f, top + width * .18f),
            Size(length * .155f, width * .60f), CornerRadius(width * .10f))
        drawRoundRect(Color(0xFF93C7DF), Offset(left + length * .75f, top + width * .26f),
            Size(length * .043f, width * .28f), CornerRadius(width * .035f))
        drawRoundRect(Color(0xFF2D475F), Offset(left + length * .075f, top + width * .25f),
            Size(length * .075f, width * .46f), CornerRadius(width * .075f))
        drawLine(highlight, Offset(left + length * .26f, top + width * .13f),
            Offset(left + length * .62f, top + width * .13f), scale * .025f)
        for (y in listOf(top + width * .26f, top + width * .69f)) {
            drawCircle(Color(0xFFFFF3BA), scale * .039f, Offset(left + length * .945f, y))
        }
        if (!moving) {
            if (car.hidden) caption("?", center - Offset(length * .04f, 0f), scale * .32f, light, paint)
            else {
                val start = left + length * .26f
                val x = left + length * .67f
                val y = center.y - width * .015f
                val arrow = Path().apply {
                    moveTo(start, y - width * .087f)
                    lineTo(x - length * .12f, y - width * .087f)
                    lineTo(x - length * .12f, y - width * .235f)
                    lineTo(x, y)
                    lineTo(x - length * .12f, y + width * .235f)
                    lineTo(x - length * .12f, y + width * .087f)
                    lineTo(start, y + width * .087f)
                    close()
                }
                drawPath(arrow, dark, style = Stroke(scale * .045f))
                drawPath(arrow, light)
            }
        }
    }
}

private fun mix(a: Color, b: Color, fraction: Float) = Color(
    a.red + (b.red - a.red) * fraction,
    a.green + (b.green - a.green) * fraction,
    a.blue + (b.blue - a.blue) * fraction,
)

private fun DrawScope.caption(value: String, center: Offset, fontSize: Float, color: Color, paint: Paint) {
    paint.textSize = fontSize
    paint.color = color.toArgb()
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawText(value, center.x, center.y - (paint.ascent() + paint.descent()) / 2, paint)
    }
}
