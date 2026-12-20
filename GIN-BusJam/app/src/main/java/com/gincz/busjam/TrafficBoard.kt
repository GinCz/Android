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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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

internal data class Journey(val path: List<Cell>, val car: Car)
internal data class BoardMotion(
    val journey: Journey?, val progress: Float, val blocked: Int, val roadFraction: Float, val starProgress: Float = 0f,
)

private val dark = Color(0xFF263B59)

private class Track(val width: Float, height: Float, level: Level) {
    val unit = min(width, height * .8f)
    val artworkBottom = height * .390f
    val frameInset = unit * .017f
    val roadHeight = unit * .122f
    val roadTop = artworkBottom + unit * .014f
    val roadY = roadTop + roadHeight * .50f
    val parkingY = roadTop + roadHeight + unit * .064f
    private val gridTop = parkingY + unit * .086f
    private val gridWidth = if (level.number == 1) width * .64f else width - unit * .06f
    val tile = min(gridWidth / level.columns, (height - gridTop - unit * .02f) / level.rows)
        .coerceAtLeast(1f)
    private val left = (width - tile * level.columns) / 2f
    private val top = gridTop + (height - gridTop - tile * level.rows).coerceAtLeast(0f) * .30f
    val roadCarScale = unit * .168f
    val badgeWidth = unit * .190f
    val badgeHeight = unit * .088f
    fun position(cell: Cell) = Offset(left + tile * (cell.x + .5f), top + tile * (cell.y + .5f))
    fun center(car: Car): Offset = if (car.length == 1) position(car.front)
            else (position(car.front) + position(car.front - car.direction.step)) / 2f
    fun road(phase: Float): Offset =
        Offset(width * (phase - SandRoad.EDGE + .5f) / SandPile.WIDTH, roadY)
}

@Composable
internal fun TrafficBoard(
    level: Level, round: Round, motion: () -> BoardMotion, busy: Boolean,
    tap: (Int) -> Unit, extraSlot: () -> Unit, modifier: Modifier = Modifier,
) {
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.BOLD)
        }
    }
    val picture = remember(level) { SandPicture(level) }
    val currentArt = remember(picture, round.pile) { picture.bitmap(round.pile).asImageBitmap() }
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val road = remember(constraints.maxWidth, constraints.maxHeight, level) {
            Track(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), level)
        }
        Canvas(Modifier.fillMaxSize()) {
            val anim = motion()
            val flight = anim.journey
            val progress = anim.progress
            drawArtwork(road, currentArt)
            drawRoad(road, round, anim.roadFraction, paint)
            for (wall in level.walls) {
                val origin = road.position(wall) - Offset(road.tile * .32f, road.tile * .25f)
                drawRoundRect(Color(0xFF9FB2C7), origin, Size(road.tile * .64f, road.tile * .50f), CornerRadius(road.tile * .14f))
                repeat(3) { stripe ->
                    val x = origin.x + road.tile * (.08f + stripe * .19f)
                    drawLine(Color(0xFFFFC83D), Offset(x, origin.y + road.tile * .40f),
                        Offset(x + road.tile * .10f, origin.y + road.tile * .10f), road.tile * .055f)
                }
            }
            round.tunnel?.let {
                drawCircle(dark.copy(alpha = .85f), road.tile * .41f, road.position(it.position))
                drawCircle(Color(0xFFD5DFEE), road.tile * .34f, road.position(it.position), style = Stroke(road.tile * .06f))
            }
            for (car in round.field.values) {
                val shake = if (car.id == anim.blocked) {
                    sin(progress * PI * 6).toFloat() * road.tile * .11f * (1f - progress)
                } else 0f
                drawCar(road.center(car) + Offset(shake, 0f), road.tile, car, paint, moving = false)
                val frost = car.thawAt - round.moves
                if (frost > 0) caption("❄$frost", road.center(car), road.tile * .27f, Color.White, paint, dark, road.tile * .04f)
            }
            if (flight != null) animateCar(road, flight, progress, paint)
            if (anim.starProgress > 0f && anim.starProgress < 1f) drawFlyingStar(road, anim.starProgress)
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
        Box(
            Modifier.offset {
                IntOffset((road.width / 2 - road.badgeWidth / 2).roundToInt(),
                    (road.parkingY - road.badgeHeight / 2).roundToInt())
            }
                .size(with(density) { road.badgeWidth.toDp() }, with(density) { road.badgeHeight.toDp() })
                .semantics { contentDescription = "Добавить место на дороге: ${round.conveyor.size} из ${round.slots}" }
                .clickable(remember { MutableInteractionSource() }, null, enabled = !busy && round.slots < 7, role = Role.Button) {
                    extraSlot()
                },
        )
    }
}

private fun DrawScope.drawArtwork(t: Track, image: ImageBitmap) {
    val inset = t.frameInset
    val radius = CornerRadius(t.unit * .058f)
    val bounds = Size(t.width, t.artworkBottom)
    drawRoundRect(Color(0x5522324F), Offset(0f, t.unit * .012f), bounds, radius)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFEAF1FC), Color(0xFFC5D2E8)), 0f, t.artworkBottom),
        size = bounds, cornerRadius = radius)
    drawRoundRect(Color(0xFF7B8EAE), size = bounds, cornerRadius = radius, style = Stroke(t.unit * .005f))
    drawRoundRect(Color(0xFFA2B2CE), Offset(inset * .85f, inset * 1.0f),
        Size(bounds.width - inset * 1.7f, bounds.height - inset * 1.95f), CornerRadius(radius.x * .78f))
    val inside = inset * 2.05f
    val w = (bounds.width - inside * 2).roundToInt()
    val h = (bounds.height - inside * 2).roundToInt()
    if (w > 0 && h > 0) {
        val mask = Path().apply {
            addRoundRect(RoundRect(
                left = inside, top = inside, right = inside + w, bottom = inside + h,
                cornerRadius = CornerRadius(radius.x * .54f),
            ))
        }
        clipPath(mask) {
            drawImage(image, dstOffset = IntOffset(inside.roundToInt(), inside.roundToInt()),
                dstSize = IntSize(w, h), filterQuality = FilterQuality.None)
            drawRect(Brush.verticalGradient(listOf(Color(0x44182230), Color(0x00182230)), inside, inside + t.unit * .026f),
                Offset(inside, inside), Size(w.toFloat(), t.unit * .026f))
        }
    }
}

private fun DrawScope.drawRoad(t: Track, round: Round, fraction: Float, paint: Paint) {
    val bottom = size.height
    val surface = t.roadTop + t.roadHeight
    drawRect(Brush.verticalGradient(listOf(Color(0xFFD0DAF4), Color(0xFFB9C6E6)), surface, bottom),
        Offset(0f, surface), Size(t.width, bottom - surface))
    drawRect(Color(0x281B2942), Offset(0f, surface), Size(t.width, t.unit * .014f))
    drawRect(Brush.verticalGradient(listOf(Color(0xFF56627A), Color(0xFF4B566C), Color(0xFF414B60)), t.roadTop, surface),
        Offset(0f, t.roadTop), Size(t.width, t.roadHeight))
    drawRect(Color(0xFFF2F5FA), Offset(0f, t.roadTop), Size(t.width, t.unit * .008f))
    drawRect(Color(0xFFE3E9F3), Offset(0f, surface - t.unit * .007f), Size(t.width, t.unit * .007f))
    repeat(11) { i ->
        val period = t.width / 11f
        val x = i * period + period * .14f
        drawRoundRect(Color(0xFFF4F7FC), Offset(x, t.roadY - t.unit * .0055f),
            Size(period * .48f, t.unit * .011f), CornerRadius(t.unit * .005f))
    }
    for (cargo in round.conveyor) {
        if (cargo.phase < 0) continue
        val center = t.road(cargo.phase + fraction)
        if (cargo.lastTake > 0) drawStream(t, center.x, cargo.car.hue, round.clock, fraction)
        val scale = t.roadCarScale
        val fill = cargo.sand.toFloat() / cargo.car.capacity
        drawCar(center, scale, cargo.car.copy(direction = Direction.RIGHT), paint, moving = true, fill = fill)
        val full = cargo.sand == cargo.car.capacity
        caption(
            if (full) "✓" else "${cargo.sand * 100 / cargo.car.capacity}%",
            Offset(center.x, center.y + scale * .60f), t.unit * .040f,
            if (full) Color(0xFF5EDB3E) else Color(0xFFFFD840), paint,
            outline = Color(0xFF3A2810), outlineWidth = t.unit * .010f,
        )
    }
    drawBadge(t, round, paint)
}

private fun DrawScope.drawBadge(t: Track, round: Round, paint: Paint) {
    val left = (t.width - t.badgeWidth) / 2f
    val w = t.badgeWidth
    val h = t.badgeHeight
    val top = t.parkingY - h / 2f
    val legW = w * .12f
    val legH = h * .32f
    for (fx in floatArrayOf(.17f, .71f)) {
        drawRoundRect(Color(0xFF28479C), Offset(left + w * fx, top + h * .84f), Size(legW, legH), CornerRadius(legW * .22f))
        drawRoundRect(Color(0xFF1D3476), Offset(left + w * fx, top + h * .84f + legH * .62f), Size(legW, legH * .38f), CornerRadius(legW * .18f))
    }
    drawRoundRect(Color(0x33233F7A), Offset(left, top + h * .10f), Size(w, h), CornerRadius(h * .28f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD5E0F2)), top, top + h),
        Offset(left, top), Size(w, h), CornerRadius(h * .28f))
    val inset = h * .105f
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF7094F4), Color(0xFF3F60D2), Color(0xFF2A44AE)), top + inset, top + h - inset),
        Offset(left + inset, top + inset), Size(w - inset * 2, h - inset * 2), CornerRadius(h * .21f))
    drawRoundRect(Color(0xFF1E3484), Offset(left + w * .065f, top + h * .20f),
        Size(w * .79f, h * .60f), CornerRadius(h * .15f))
    caption("${round.conveyor.size}/${round.slots}", Offset(left + w * .355f, top + h * .495f), h * .52f,
        Color.White, paint, outline = Color(0xFF13235E), outlineWidth = h * .075f)
    if (round.slots < 7) {
        val plus = h * .56f
        val px = left + w * .655f
        val py = top + h * .50f - plus / 2f
        drawRoundRect(Color(0xFF2C6E1D), Offset(px, py + plus * .10f), Size(plus, plus), CornerRadius(h * .14f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFBDF25F), Color(0xFF5FC22B)), py, py + plus),
            Offset(px, py), Size(plus, plus), CornerRadius(h * .14f))
        drawRoundRect(Color.White.copy(alpha = .50f), Offset(px + plus * .13f, py + plus * .11f),
            Size(plus * .74f, plus * .16f), CornerRadius(h * .06f))
        caption("+", Offset(px + plus * .50f, py + plus * .52f), h * .56f, Color.White, paint,
            outline = Color(0xFF2C7016), outlineWidth = h * .055f)
    }
}

private fun DrawScope.drawStream(t: Track, streamX: Float, hue: Hue, clock: Int, fraction: Float) {
    val top = t.artworkBottom - t.frameInset * 1.9f
    val bottom = t.roadY - t.roadCarScale * .16f
    val color = hue.sandPaint
    val highlight = mix(color, Color.White, .28f)
    val phaseBase = (clock % 10) / 10f + fraction / 10f
    val ribbon = Path().apply {
        val steps = 10
        for (i in 0..steps) {
            val f = i.toFloat() / steps
            val y = top + (bottom - top) * f
            val sway = sin(f * 5.2f + phaseBase * PI.toFloat() * 2f) * t.unit * .012f
            val halfW = t.unit * (.032f - .011f * f)
            if (i == 0) moveTo(streamX + sway - halfW, y) else lineTo(streamX + sway - halfW, y)
        }
        for (i in steps downTo 0) {
            val f = i.toFloat() / steps
            val y = top + (bottom - top) * f
            val sway = sin(f * 5.2f + phaseBase * PI.toFloat() * 2f) * t.unit * .012f
            val halfW = t.unit * (.032f - .011f * f)
            lineTo(streamX + sway + halfW, y)
        }
        close()
    }
    drawPath(ribbon, color.copy(alpha = .92f))
    val core = Path().apply {
        val steps = 10
        for (i in 0..steps) {
            val f = i.toFloat() / steps
            val y = top + (bottom - top) * f
            val sway = sin(f * 5.2f + phaseBase * PI.toFloat() * 2f) * t.unit * .012f
            val halfW = t.unit * (.014f - .005f * f)
            if (i == 0) moveTo(streamX + sway - halfW, y) else lineTo(streamX + sway - halfW, y)
        }
        for (i in steps downTo 0) {
            val f = i.toFloat() / steps
            val y = top + (bottom - top) * f
            val sway = sin(f * 5.2f + phaseBase * PI.toFloat() * 2f) * t.unit * .012f
            val halfW = t.unit * (.014f - .005f * f)
            lineTo(streamX + sway + halfW, y)
        }
        close()
    }
    drawPath(core, highlight.copy(alpha = .80f))
    repeat(14) { grain ->
        val phase = (phaseBase + grain * .071f) % 1f
        val spread = t.unit * (.016f + .024f * phase)
        val x = streamX + sin(grain * 2.7f + phase * 8f) * spread
        val y = top + (bottom - top) * phase
        val dot = t.unit * (.0045f + (grain % 3) * .0014f)
        drawRoundRect(color, Offset(x - dot / 2f, y - dot / 2f), Size(dot, dot * 1.3f), CornerRadius(dot * .35f))
    }
}

private fun DrawScope.animateCar(t: Track, move: Journey, progress: Float, paint: Paint) {
    val offset = t.center(move.car) - t.position(move.car.front)
    val points = move.path.map { t.position(it) + offset }
    val exit = points.last()
    val margin = if (exit.x < t.width / 2) -t.unit * .07f else t.width + t.unit * .07f
    val route = points + Offset(margin, exit.y) + Offset(margin, t.roadY)
    val (point, angle) = onRoute(route, progress)
    val size = t.tile + (t.roadCarScale - t.tile) * progress
    drawCar(point, size, move.car, paint, moving = true, angle = angle)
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
    fill: Float = 0f,
    angle: Float = atan2(car.direction.step.y.toFloat(), car.direction.step.x.toFloat()) * 180f / PI.toFloat(),
) {
    val length = scale * when {
        moving -> if (car.length == 2) 1.55f else .95f
        car.length == 2 -> 1.86f
        else -> .92f
    }
    val width = scale * .58f
    val body = if (car.hidden) Color(0xFFCFC3B2) else car.hue.paint
    val light = mix(body, Color.White, .45f)
    val shade = mix(body, Color(0xFF15243A), .45f)
    val left = center.x - length / 2f
    val top = center.y - width / 2f
    rotate(angle, center) {
        drawRoundRect(Color(0x2E1B2C4A), Offset(left + length * .01f, top + width * .10f),
            Size(length * 1.0f, width * .96f), CornerRadius(width * .30f))
        if (moving) drawTruck(left, top, length, width, car.hue, body, light, shade, fill)
        else drawVan(left, top, length, width, car.length == 2, body, light, shade)
        if (!moving) {
            if (car.hidden) {
                caption("?", center - Offset(0f, scale * .01f), scale * .34f, Color(0xFF44597A), paint)
            } else {
                drawArrow(left, center.y, length, width, scale)
            }
        }
    }
}

private fun DrawScope.drawVan(
    left: Float, top: Float, length: Float, width: Float, long: Boolean,
    body: Color, light: Color, shade: Color,
) {
    val darkTrim = mix(body, Color(0xFF101C2E), .48f)
    drawRoundRect(Brush.verticalGradient(listOf(light, body, shade), top + width * .04f, top + width * .96f),
        Offset(left + length * .015f, top + width * .04f), Size(length * .97f, width * .90f), CornerRadius(width * .26f))
    drawRoundRect(darkTrim.copy(alpha = .90f), Offset(left + length * .03f, top + width * .76f),
        Size(length * .94f, width * .16f), CornerRadius(width * .08f))
    // Roof panel with subtle 2.5D bevel
    drawRoundRect(mix(body, Color.White, .26f), Offset(left + length * .08f, top + width * .09f),
        Size(length * .82f, width * .46f), CornerRadius(width * .18f))
    // Side windows along the lower-side profile
    val panes = if (long) listOf(.12f to .28f, .31f to .47f, .50f to .66f) else listOf(.15f to .36f, .40f to .57f)
    for ((a, b) in panes) {
        drawRoundRect(Color(0xFF1D324B), Offset(left + length * a, top + width * .54f),
            Size(length * (b - a), width * .21f), CornerRadius(width * .055f))
        drawRoundRect(Color(0xFF8EC2E6).copy(alpha = .55f),
            Offset(left + length * (a + (b - a) * .12f), top + width * .565f),
            Size(length * (b - a) * .45f, width * .06f), CornerRadius(width * .03f))
    }
    // Front windshield
    val glass = if (long) .71f to .90f else .62f to .86f
    drawRoundRect(Color(0xFF1D324B), Offset(left + length * glass.first, top + width * .16f),
        Size(length * (glass.second - glass.first), width * .56f), CornerRadius(width * .10f))
    drawRoundRect(Color(0xFF8EC2E6).copy(alpha = .55f),
        Offset(left + length * (glass.first + (glass.second - glass.first) * .14f), top + width * .20f),
        Size(length * (glass.second - glass.first) * .40f, width * .14f), CornerRadius(width * .05f))
    // Rear window for 1-cell sedans
    if (!long) {
        drawRoundRect(Color(0xFF1D324B), Offset(left + length * .07f, top + width * .19f),
            Size(length * .10f, width * .48f), CornerRadius(width * .06f))
    }
    val wheels = if (long) floatArrayOf(.19f, .50f, .81f) else floatArrayOf(.23f, .77f)
    for (f in wheels) wheel(left + length * f, top + width * .90f, width * .16f)
    drawRoundRect(Color(0xFFFFEA9E), Offset(left + length * .935f, top + width * .54f),
        Size(length * .048f, width * .14f), CornerRadius(width * .05f))
    drawRoundRect(Color(0xFFF25252), Offset(left + length * .012f, top + width * .54f),
        Size(length * .036f, width * .13f), CornerRadius(width * .05f))
}

private fun DrawScope.drawTruck(
    left: Float, top: Float, length: Float, width: Float,
    hue: Hue, body: Color, light: Color, shade: Color, fill: Float,
) {
    drawRoundRect(Brush.verticalGradient(listOf(light, body, shade), top + width * .28f, top + width * .93f),
        Offset(left, top + width * .28f), Size(length, width * .62f), CornerRadius(width * .20f))
    val bedLeft = left + length * .03f
    val bedTop = top + width * .10f
    val bedW = length * .54f
    val bedH = width * .62f
    drawRoundRect(mix(body, Color(0xFF101C2E), .32f), Offset(bedLeft, bedTop), Size(bedW, bedH), CornerRadius(width * .16f))
    val innerLeft = bedLeft + bedW * .07f
    val innerTop = bedTop + bedH * .12f
    val innerW = bedW * .86f
    val innerH = bedH * .74f
    drawRoundRect(Color(0xFF283142), Offset(innerLeft, innerTop), Size(innerW, innerH), CornerRadius(width * .08f))
    val clampedFill = fill.coerceIn(0f, 1f)
    if (clampedFill > 0f) {
        val sand = hue.sandPaint
        val sandTopColor = mix(sand, Color.White, .24f)
        val sandH = innerH * clampedFill
        drawRoundRect(Brush.verticalGradient(listOf(sandTopColor, sand), innerTop + innerH - sandH, innerTop + innerH),
            Offset(innerLeft, innerTop + innerH - sandH), Size(innerW, sandH), CornerRadius(width * .07f))
        // Heaped sand mound rising above the bed rim as the truck fills
        if (clampedFill > .15f) {
            val moundH = width * .32f * ((clampedFill - .15f) / .85f)
            val mound = Path().apply {
                moveTo(innerLeft + innerW * .03f, bedTop + bedH * .18f)
                quadraticTo(innerLeft + innerW * .50f, bedTop - moundH, innerLeft + innerW * .97f, bedTop + bedH * .18f)
                close()
            }
            drawPath(mound, Brush.verticalGradient(listOf(sandTopColor, sand), bedTop - moundH, bedTop + bedH * .18f))
        }
    }
    drawRoundRect(Brush.verticalGradient(listOf(light, body, shade), top + width * .06f, top + width * .82f),
        Offset(left + length * .58f, top + width * .06f), Size(length * .39f, width * .78f), CornerRadius(width * .22f))
    drawRoundRect(Color(0xFF1D324B), Offset(left + length * .67f, top + width * .17f),
        Size(length * .22f, width * .30f), CornerRadius(width * .07f))
    drawRoundRect(Color(0xFF8EC2E6).copy(alpha = .55f), Offset(left + length * .69f, top + width * .20f),
        Size(length * .07f, width * .07f), CornerRadius(width * .03f))
    drawRoundRect(Color.White.copy(alpha = .28f), Offset(left + length * .62f, top + width * .10f),
        Size(length * .31f, width * .08f), CornerRadius(width * .04f))
    wheel(left + length * .20f, top + width * .88f, width * .175f)
    wheel(left + length * .79f, top + width * .88f, width * .175f)
    drawRoundRect(Color(0xFFFFEA9E), Offset(left + length * .945f, top + width * .58f),
        Size(length * .042f, width * .12f), CornerRadius(width * .04f))
    drawRoundRect(Color(0xFFF25252), Offset(left + length * .012f, top + width * .58f),
        Size(length * .032f, width * .10f), CornerRadius(width * .04f))
}

private fun DrawScope.wheel(cx: Float, cy: Float, radius: Float) {
    drawCircle(Color(0xFF1B2434), radius, Offset(cx, cy))
    drawCircle(Color(0xFFC9D4E2), radius * .48f, Offset(cx, cy))
    drawCircle(Color(0xFF5D6E86), radius * .18f, Offset(cx, cy))
}

private fun DrawScope.drawArrow(left: Float, cy: Float, length: Float, width: Float, scale: Float) {
    val start = left + length * .20f
    val tip = left + length * .83f
    val headBase = tip - length * .21f
    val halfStem = width * .11f
    val halfHead = width * .30f
    val y = cy - width * .01f
    val path = Path().apply {
        moveTo(start, y - halfStem)
        lineTo(headBase, y - halfStem)
        lineTo(headBase, y - halfHead)
        lineTo(tip, y)
        lineTo(headBase, y + halfHead)
        lineTo(headBase, y + halfStem)
        lineTo(start, y + halfStem)
        close()
    }
    drawPath(path, Color(0xFF17314D), style = Stroke(scale * .085f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, Color(0xFFFFFCF2))
}

private fun mix(a: Color, b: Color, fraction: Float) = Color(
    a.red + (b.red - a.red) * fraction,
    a.green + (b.green - a.green) * fraction,
    a.blue + (b.blue - a.blue) * fraction,
)

private fun DrawScope.drawFlyingStar(t: Track, progress: Float) {
    val start = Offset(t.width * .92f, t.roadY)
    val end = Offset(t.width * .78f, t.unit * .06f)
    val ease = 1f - (1f - progress) * (1f - progress)
    val pos = Offset(
        start.x + (end.x - start.x) * ease - sin(ease * PI.toFloat()) * t.unit * .08f,
        start.y + (end.y - start.y) * ease,
    )
    val r = t.unit * .042f * (1.15f - .35f * ease)
    val star = Path().apply {
        for (i in 0 until 10) {
            val rad = if (i % 2 == 0) r else r * .46f
            val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f + ease * .8f
            val x = pos.x + kotlin.math.cos(a) * rad
            val y = pos.y + kotlin.math.sin(a) * rad
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    drawCircle(Color(0x55FFD840), r * 1.45f, pos)
    drawPath(star, Color(0xFF9C6510), style = Stroke(r * .18f, join = StrokeJoin.Round))
    drawPath(star, Color(0xFFFFD840))
}

private fun DrawScope.caption(
    value: String, center: Offset, fontSize: Float, color: Color, paint: Paint,
    outline: Color? = null, outlineWidth: Float = 0f,
) {
    paint.textSize = fontSize
    drawIntoCanvas { canvas ->
        val baseline = center.y - (paint.ascent() + paint.descent()) / 2f
        if (outline != null && outlineWidth > 0f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = outlineWidth
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = outline.toArgb()
            canvas.nativeCanvas.drawText(value, center.x, baseline, paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = color.toArgb()
        canvas.nativeCanvas.drawText(value, center.x, baseline, paint)
    }
}
