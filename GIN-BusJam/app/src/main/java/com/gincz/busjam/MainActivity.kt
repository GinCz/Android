package com.gincz.busjam

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("busjam", MODE_PRIVATE)
        val stored = preferences.getString("progress", null)
        val restored = stored?.let { runCatching { SaveFormat.decode(it) }.getOrNull() }
        val initial = restored ?: Session.restore(Save())
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = Color(0xFF124B84),
                onPrimary = Color.White,
                surface = Color(0xFFF6FCFF),
                onSurface = Ink,
                secondaryContainer = Color(0xFFD8F2FE),
            )) {
                BusJam(initial, stored != null && restored == null) { save ->
                    preferences.edit().putString("progress", SaveFormat.encode(save)).apply()
                }
            }
        }
    }
}

private enum class Booster(val title: String, val icon: String, val cost: Long) {
    UNDO("Отмена", "↶", 150),
    SHUFFLE("Микс", "⇄", 350),
    VIP("Магнит", "✦", 500),
    SLOT("+ Слот", "⊞", 700),
}

@Composable
private fun BusJam(initial: Session, badSave: Boolean, persist: (Save) -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf(initial) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var restart by rememberSaveable { mutableStateOf(false) }
    var transferring by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf(if (badSave) "Локальное сохранение повреждено. Можно импортировать копию." else "") }
    var journey by remember { mutableStateOf<Journey?>(null) }
    var blocked by remember { mutableIntStateOf(-1) }
    val animation = remember { Animatable(0f) }
    val starFlight = remember { Animatable(0f) }
    val busy = journey != null || blocked >= 0
    var tone by remember { mutableStateOf<ToneGenerator?>(null) }
    val sandAudio = remember { SandAudio() }
    DisposableEffect(Unit) {
        onDispose {
            tone?.release()
            sandAudio.release()
        }
    }

    fun update(next: Session, write: Boolean = true) {
        if (write) persist(next.save)
        session = next
    }

    fun feedback(success: Boolean, win: Boolean = false) {
        if (session.save.vibration) view.performHapticFeedback(
            if (success) HapticFeedbackConstants.CLOCK_TICK else HapticFeedbackConstants.LONG_PRESS
        )
        if (session.save.sound) {
            runCatching {
                val player = tone ?: ToneGenerator(AudioManager.STREAM_MUSIC, 35).also { tone = it }
                val note = if (win) ToneGenerator.TONE_PROP_ACK else if (success) ToneGenerator.TONE_PROP_BEEP
                else ToneGenerator.TONE_PROP_NACK
                player.startTone(note, if (win) 180 else 70)
            }
        }
    }

    fun tap(tile: Int) {
        if (journey != null || blocked >= 0 || session.won) return
        val before = session
        val path = before.level.available(before.round, tile)
        val next = if (path.isEmpty()) null else before.apply(Action(ActionKind.TAP, tile))
        if (next == null) {
            message = if (path.isEmpty()) "Выезд по стрелке закрыт." else "На дороге нет свободного места."
            blocked = tile
            feedback(success = false)
            scope.launch {
                animation.snapTo(0f)
                try { animation.animateTo(1f, tween(275, easing = LinearEasing)) }
                finally { blocked = -1 }
            }
            return
        }
        val car = before.round.field[tile] ?: return
        message = ""
        journey = Journey(path, car)
        update(next)
        feedback(success = true, win = next.won)
        scope.launch {
            animation.snapTo(0f)
            try { animation.animateTo(1f, tween(335, easing = LinearEasing)) }
            finally { journey = null }
        }
    }

    fun use(booster: Booster) {
        if (journey != null || blocked >= 0) return
        val current = session
        if (!current.save.freeBoosters && current.save.gold < booster.cost) {
            message = "Не хватает золота."
            return
        }
        val next = when (booster) {
            Booster.UNDO -> current.undo(booster.cost)
            Booster.SHUFFLE -> current.apply(Action(ActionKind.SHUFFLE, Random.nextInt()), booster.cost)
            Booster.VIP -> current.apply(Action(ActionKind.VIP), booster.cost)
            Booster.SLOT -> current.apply(Action(ActionKind.SLOT), booster.cost)
        }
        if (next == null) {
            message = "Этот бустер сейчас недоступен."
        } else {
            update(next)
            message = ""
            feedback(success = true, win = next.won)
        }
    }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val snapshot = session.save
            transferring = true
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
                            it.write(SaveFormat.encode(snapshot).toByteArray(Charsets.UTF_8))
                        }
                    }.isSuccess
                }
                message = if (saved) "Сохранение экспортировано." else "Не удалось записать файл."
                transferring = false
            }
        }
    }
    val import = rememberLauncherForActivityResult(remember {
        object : ActivityResultContracts.OpenDocument() {
            override fun createIntent(context: Context, input: Array<String>): Intent =
                Intent.createChooser(super.createIntent(context, input), "Импорт сохранения")
        }
    }) { uri ->
        if (uri != null) {
            transferring = true
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    runCatching { SaveFormat.decode(readSave(context.contentResolver, uri)) }.getOrNull()
                }
                if (imported == null) message = "Файл не является корректным сохранением GIN-BusJam."
                else {
                    update(imported)
                    message = "Сохранение импортировано."
                }
                transferring = false
            }
        }
    }

    val ticking = SandRoad.canAdvance(session.round) && !settings && !restart && !transferring
    val fastForward = session.round.field.isEmpty() && session.round.tunnel == null
    var roadFraction by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(ticking, session.level.number, fastForward) {
        if (!ticking) {
            roadFraction = 0f
            return@LaunchedEffect
        }
        val stepNanos = (if (fastForward) SandRoad.STEP_MS / 2L else SandRoad.STEP_MS) * 1_000_000L
        var previous = withFrameNanos { it }
        var accumulated = 0L
        while (true) {
            val now = withFrameNanos { it }
            accumulated += (now - previous).coerceIn(0L, stepNanos * 3)
            previous = now
            while (accumulated >= stepNanos) {
                val beforeDelivered = session.round.delivered
                val next = session.apply(Action(ActionKind.TICK, 1)) ?: return@LaunchedEffect
                update(next, write = next.won || !SandRoad.canAdvance(next.round) || next.round.clock % 12 == 0)
                if (next.save.sound && next.round.clock % 2 == 0 && next.round.conveyor.any { it.lastTake > 0 }) {
                    sandAudio.play()
                }
                if (next.round.delivered > beforeDelivered) {
                    scope.launch {
                        starFlight.snapTo(0.01f)
                        try { starFlight.animateTo(1f, tween(480)) } finally { starFlight.snapTo(0f) }
                    }
                }
                if (next.won) feedback(success = true, win = true)
                accumulated -= stepNanos
            }
            roadFraction = accumulated.toFloat() / stepNanos
        }
    }

    val level = session.level
    val round = session.round
    val stalled = remember(level, round) { !session.won && level.stalled(round) }
    val guide = when {
        message.isNotBlank() -> message
        stalled && round.conveyor.size >= round.slots -> "Дорога занята. Добавьте место или используйте бустер."
        stalled -> "Выезды перекрыты. Используйте бустер или начните заново."
        session.won -> "Песок собран."
        round.moves == 0 && level.number == 1 -> "Нажмите на машину — она поедет по стрелке."
        round.conveyor.size == round.slots -> "Дорога заполнена. Машины продолжают собирать песок."
        else -> "Машины забирают песок своего цвета."
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFC3D2F0), Color(0xFFB7C4E5)))),
        contentAlignment = Alignment.TopCenter,
    ) {
        val compact = maxHeight < 440.dp
        Column(
            Modifier.widthIn(max = 590.dp).fillMaxWidth()
                .then(if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier.fillMaxHeight())
                .padding(bottom = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().then(if (compact) Modifier.height(420.dp) else Modifier.weight(1f))) {
                TrafficBoard(level, round, { BoardMotion(journey, animation.value, blocked, roadFraction, starFlight.value) },
                    busy || transferring, ::tap, { use(Booster.SLOT) }, Modifier.fillMaxSize())
                TopBar(session.save.gold, level.number, round.delivered,
                    Modifier.align(Alignment.TopCenter).padding(start = 16.dp, end = 16.dp, top = 12.dp))
            }
            if (message.isNotBlank() || stalled) {
                Text(guide, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
                    textAlign = TextAlign.Center, color = Ink.copy(alpha = .85f),
                    style = MaterialTheme.typography.labelSmall)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(Booster.VIP, Booster.UNDO, Booster.SHUFFLE).forEach { booster ->
                    val enabled = !busy && !session.won && !transferring && when (booster) {
                        Booster.UNDO -> session.canUndo
                        Booster.SLOT -> round.slots < 7
                        else -> true
                    }
                    BoosterButton(booster, session.save.freeBoosters, enabled, Modifier.weight(1f)) { use(booster) }
                }
                PauseButton(enabled = !busy && !transferring) { message = ""; settings = true }
            }
        }
    }

    if (settings) SettingsDialog(
        save = session.save,
        message = message,
        transferring = transferring,
        change = { update(session.copy(save = it)) },
        open = {
            update(session.open(it))
            settings = false
            message = ""
        },
        export = { export.launch("GIN-BusJam-save.json") },
        import = { import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
        restart = { settings = false; restart = true },
        canRestart = !session.won,
        close = { if (!transferring) { settings = false; message = "" } },
    )
    if (restart) {
        AlertDialog(
            onDismissRequest = { restart = false },
            title = { Text("Начать уровень заново?") },
            text = { Text("Золото и настройки сохранятся. Машины и песочная картина вернутся к началу уровня.") },
            confirmButton = { Button(onClick = {
                update(session.open(level.number))
                message = ""
                restart = false
            }) { Text("Начать заново") } },
            dismissButton = { TextButton(onClick = { restart = false }) { Text("Отмена") } },
        )
    }
    if (session.won && !busy && !settings) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(if (level.number == Levels.LAST) "Все уровни пройдены!" else "Маршрут завершён!") },
            text = { Text("+${goldText(level.reward.toLong())} золота. Весь песок собран.") },
            confirmButton = { Button(onClick = {
                update(session.open(if (level.number < Levels.LAST) level.number + 1 else 1))
                message = ""
            }) { Text(if (level.number < Levels.LAST) "Следующий уровень" else "К первому уровню") } },
            dismissButton = { TextButton(onClick = { settings = true }) { Text("Настройки") } },
        )
    }
}

@Composable
private fun TopBar(gold: Long, level: Int, delivered: Int, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        HudPill(Color(0xA6232D3F), Modifier.weight(1f)) {
            CoinIcon(Modifier.size(21.dp))
            Spacer(Modifier.width(5.dp))
            Text(goldText(gold), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black,
                maxLines = 1, modifier = Modifier.semantics { contentDescription = "Золото: ${goldText(gold)}" })
        }
        HudPill(Color(0xB87E5F34), Modifier.weight(1.05f)) {
            Text("Уровень $level", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black,
                maxLines = 1, modifier = Modifier.semantics { contentDescription = "Уровень $level" })
        }
        HudPill(Color(0xA6232D3F), Modifier.weight(.72f)) {
            StarIcon(Modifier.size(21.dp))
            Spacer(Modifier.width(5.dp))
            Text("$delivered", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black,
                maxLines = 1, modifier = Modifier.semantics { contentDescription = "Машин заполнено: $delivered" })
        }
    }
}

@Composable
private fun HudPill(color: Color, modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.height(31.dp).background(color, RoundedCornerShape(50)).padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, content = content)
}

@Composable
private fun CoinIcon(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(Color(0xFFB97210), r, c)
        drawCircle(Color(0xFFFFC12B), r * .88f, c)
        drawCircle(Color(0xFFFFD95B), r * .66f, c)
        val star = starPath(c, r * .50f, r * .22f)
        drawPath(star, Color(0xFFFFF4BE))
        drawPath(star, Color(0xFFB46C0C), style = Stroke(r * .075f, join = StrokeJoin.Round))
        drawCircle(Color.White.copy(alpha = .35f), r * .16f, Offset(c.x - r * .38f, c.y - r * .42f))
    }
}

@Composable
private fun StarIcon(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawPath(starPath(c, r * .94f, r * .46f), Color(0xFF9C6510),
            style = Stroke(r * .15f, join = StrokeJoin.Round))
        drawPath(starPath(c, r * .86f, r * .40f), Color(0xFFF2B32A))
        drawPath(starPath(c, r * .58f, r * .26f), Color(0xFFFFE070))
    }
}

private fun starPath(center: Offset, outer: Float, inner: Float, points: Int = 5): Path = Path().apply {
    for (index in 0 until points * 2) {
        val radius = if (index % 2 == 0) outer else inner
        val angle = -PI.toFloat() / 2f + index * PI.toFloat() / points
        val x = center.x + cos(angle) * radius
        val y = center.y + sin(angle) * radius
        if (index == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

@Composable
private fun BoosterButton(booster: Booster, free: Boolean, enabled: Boolean, modifier: Modifier, use: () -> Unit) {
    val alpha = if (enabled) 1f else .55f
    Box(
        modifier.height(82.dp)
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled, role = Role.Button, onClick = use)
            .semantics {
                contentDescription = "${booster.title}: ${if (free) "бесплатно" else "${booster.cost} золота"}"
            },
    ) {
        Box(Modifier.fillMaxSize().padding(top = 6.dp, end = 4.dp).clip(RoundedCornerShape(18.dp))) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val corner = CornerRadius(18.dp.toPx())
                drawRoundRect(Color(0x361A2D52), Offset(0f, h * .06f), Size(w, h * .94f), corner)
                drawRoundRect(
                    Brush.verticalGradient(listOf(
                        Color(0xFFF9FCFF).copy(alpha = alpha),
                        Color(0xFFDCE9F8).copy(alpha = alpha),
                        Color(0xFFB5CBE8).copy(alpha = alpha),
                    ), 0f, h), Offset.Zero, Size(w, h), corner)
                drawRoundRect(Color.White.copy(alpha = .90f * alpha), Offset(w * .025f, h * .025f),
                    Size(w * .95f, h * .95f), CornerRadius(17.dp.toPx()), style = Stroke(2.dp.toPx()))
                drawRoundRect(Color(0xFF88A4CB).copy(alpha = .45f * alpha), Offset(w * .10f, h * .88f),
                    Size(w * .80f, h * .055f), CornerRadius(h * .028f))
            }
            Column(
                Modifier.fillMaxSize().padding(top = 6.dp, bottom = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween,
            ) {
                BoosterGlyph(booster, alpha, Modifier.size(34.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(booster.title, color = Color(0xFF1C3963).copy(alpha = alpha), fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold, maxLines = 1, lineHeight = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        CoinIcon(Modifier.size(11.dp))
                        Text(if (free) "∞" else booster.cost.toString(), color = Color(0xFF1C3963).copy(alpha = .85f * alpha),
                            fontSize = 10.sp, fontWeight = FontWeight.Bold, lineHeight = 11.sp)
                    }
                }
            }
        }
        // Top-right green '+' badge matching original Sandfall booster cards
        Canvas(Modifier.align(Alignment.TopEnd).size(22.dp)) {
            val r = size.minDimension / 2f
            val c = Offset(r, r)
            drawCircle(Color(0xFF286919).copy(alpha = alpha), r, Offset(c.x, c.y + r * .08f))
            drawCircle(Brush.verticalGradient(listOf(Color(0xFFBDF25F), Color(0xFF53B822)), 0f, r * 2f),
                r * .92f, c)
            drawCircle(Color.White.copy(alpha = .75f * alpha), r * .88f, c, style = Stroke(r * .12f))
            drawLine(Color.White.copy(alpha = alpha), Offset(c.x - r * .42f, c.y), Offset(c.x + r * .42f, c.y),
                r * .22f, StrokeCap.Round)
            drawLine(Color.White.copy(alpha = alpha), Offset(c.x, c.y - r * .42f), Offset(c.x, c.y + r * .42f),
                r * .22f, StrokeCap.Round)
        }
    }
}

@Composable
private fun BoosterGlyph(booster: Booster, alpha: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        val blue = Color(0xFF2F63C4).copy(alpha = alpha)
        val stroke = Stroke(width = r * .17f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (booster) {
            Booster.UNDO -> {
                val radius = r * .58f
                drawArc(blue, startAngle = 25f, sweepAngle = 285f, useCenter = false,
                    topLeft = Offset(c.x - radius, c.y - radius), size = Size(radius * 2f, radius * 2f), style = stroke)
                val a = Math.toRadians(25.0).toFloat()
                val p = Offset(c.x + cos(a) * radius, c.y + sin(a) * radius)
                val tx = sin(a)
                val ty = -cos(a)
                val arrow = Path().apply {
                    moveTo(p.x + tx * r * .34f, p.y + ty * r * .34f)
                    lineTo(p.x - ty * r * .30f - tx * r * .10f, p.y + tx * r * .30f - ty * r * .10f)
                    lineTo(p.x + ty * r * .30f - tx * r * .10f, p.y - tx * r * .30f - ty * r * .10f)
                    close()
                }
                drawPath(arrow, blue)
            }
            Booster.SHUFFLE -> {
                val dx = r * .78f
                val dy = r * .52f
                fun lane(from: Offset, to: Offset) {
                    drawLine(blue, from, to, r * .17f, StrokeCap.Round)
                    val vx = to.x - from.x
                    val vy = to.y - from.y
                    val len = kotlin.math.sqrt(vx * vx + vy * vy)
                    val ux = vx / len
                    val uy = vy / len
                    val arrow = Path().apply {
                        moveTo(to.x + ux * r * .26f, to.y + uy * r * .26f)
                        lineTo(to.x - uy * r * .30f, to.y + ux * r * .30f)
                        lineTo(to.x + uy * r * .30f, to.y - ux * r * .30f)
                        close()
                    }
                    drawPath(arrow, blue)
                }
                lane(Offset(c.x - dx, c.y - dy), Offset(c.x + dx * .92f, c.y + dy * .92f))
                lane(Offset(c.x - dx, c.y + dy), Offset(c.x + dx * .92f, c.y - dy * .92f))
            }
            Booster.VIP -> {
                val red = Color(0xFFE24A3E).copy(alpha = alpha)
                val radius = r * .48f
                val arm = r * .44f
                val thickness = r * .30f
                drawArc(red, startAngle = 0f, sweepAngle = 180f, useCenter = false,
                    topLeft = Offset(c.x - radius, c.y - radius + arm * .25f), size = Size(radius * 2f, radius * 2f),
                    style = Stroke(thickness, cap = StrokeCap.Butt))
                drawLine(red, Offset(c.x - radius, c.y + arm * .25f), Offset(c.x - radius, c.y - arm * .45f),
                    thickness, StrokeCap.Butt)
                drawLine(red, Offset(c.x + radius, c.y + arm * .25f), Offset(c.x + radius, c.y - arm * .45f),
                    thickness, StrokeCap.Butt)
                val tipW = thickness
                val tipH = r * .26f
                val silver = Color(0xFFC9D5E4).copy(alpha = alpha)
                for (side in floatArrayOf(-1f, 1f)) {
                    val x = c.x + side * radius - tipW / 2f
                    drawRoundRect(silver, Offset(x, c.y - arm * .45f - tipH), Size(tipW, tipH), CornerRadius(r * .04f))
                }
            }
            Booster.SLOT -> {
                val square = r * 1.12f
                drawRoundRect(blue, Offset(c.x - square / 2f, c.y - square / 2f), Size(square, square), CornerRadius(r * .26f))
                drawLine(Color.White.copy(alpha = alpha), Offset(c.x - r * .34f, c.y), Offset(c.x + r * .34f, c.y),
                    r * .16f, StrokeCap.Round)
                drawLine(Color.White.copy(alpha = alpha), Offset(c.x, c.y - r * .34f), Offset(c.x, c.y + r * .34f),
                    r * .16f, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun PauseButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp)
            .semantics { contentDescription = "Пауза и настройки" }
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(Color(0x33101F3C), r * .92f, Offset(c.x, c.y + r * .08f))
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFF86B6FF), Color(0xFF3F71DD), Color(0xFF2347AE)),
                    center = Offset(c.x - r * .28f, c.y - r * .32f), radius = r * 1.5f),
                r * .90f, c)
            drawCircle(Color.White.copy(alpha = .80f), r * .84f, c, style = Stroke(r * .07f))
            val barW = r * .20f
            val barH = r * .62f
            val gap = r * .15f
            drawRoundRect(Color.White, Offset(c.x - gap / 2f - barW, c.y - barH / 2f), Size(barW, barH), CornerRadius(barW * .4f))
            drawRoundRect(Color.White, Offset(c.x + gap / 2f, c.y - barH / 2f), Size(barW, barH), CornerRadius(barW * .4f))
        }
    }
}

@Composable
private fun SettingsDialog(
    save: Save, message: String, transferring: Boolean, change: (Save) -> Unit, open: (Int) -> Unit,
    export: () -> Unit, import: () -> Unit, restart: () -> Unit, canRestart: Boolean, close: () -> Unit,
) {
    var owner by rememberSaveable { mutableStateOf(false) }
    var amount by rememberSaveable { mutableStateOf("") }
    var number by rememberSaveable(save.level) { mutableStateOf(save.level.toString()) }
    val amountValue = amount.toLongOrNull() ?: 0L
    val requestedLevel = number.toIntOrNull() ?: 0
    val availableLevel = if (save.selectAnyLevel) Levels.LAST else save.unlocked
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Настройки") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                SettingSwitch("Звук", save.sound, !transferring) { change(save.copy(sound = it)) }
                SettingSwitch("Вибрация", save.vibration, !transferring) { change(save.copy(vibration = it)) }
                OutlinedButton(onClick = restart, enabled = canRestart && !transferring,
                    modifier = Modifier.fillMaxWidth()) { Text("Начать уровень заново") }
                HorizontalDivider()
                Text("Сохранение", fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = export, enabled = !transferring, modifier = Modifier.fillMaxWidth()) {
                    Text("Экспорт сохранения (JSON)")
                }
                OutlinedButton(onClick = import, enabled = !transferring, modifier = Modifier.fillMaxWidth()) {
                    Text("Импорт сохранения (JSON)")
                }
                if (message.isNotBlank()) Text(message)
                HorizontalDivider()
                SettingSwitch("Настройки владельца", owner, !transferring) { owner = it }
                if (owner) {
                    Button(onClick = { change(save.copy(gold = (save.gold + 70_000).coerceAtMost(SaveFormat.MAX_GOLD))) },
                        enabled = !transferring, modifier = Modifier.fillMaxWidth()) { Text("+70 000 золота") }
                    NumberField(amount, { amount = it }, "Добавить золото", 12, !transferring)
                    OutlinedButton(onClick = {
                        change(save.copy(gold = (save.gold + amountValue).coerceAtMost(SaveFormat.MAX_GOLD)))
                        amount = ""
                    }, enabled = amountValue > 0 && !transferring, modifier = Modifier.fillMaxWidth()) { Text("Начислить") }
                    SettingSwitch("Бесконечные бустеры", save.freeBoosters, !transferring) {
                        change(save.copy(freeBoosters = it))
                    }
                    SettingSwitch("Выбор любого уровня", save.selectAnyLevel, !transferring) {
                        change(save.copy(selectAnyLevel = it))
                    }
                }
                if (availableLevel > 1) {
                    NumberField(number, { number = it }, "Уровень: 1–$availableLevel", 3, !transferring)
                    OutlinedButton(onClick = { open(requestedLevel) },
                        enabled = requestedLevel in 1..availableLevel && requestedLevel != save.level && !transferring,
                        modifier = Modifier.fillMaxWidth()) { Text("Перейти") }
                }
                Text("GIN-BusJam · v006", style = MaterialTheme.typography.labelSmall)
            }
        },
        confirmButton = { TextButton(onClick = close, enabled = !transferring) { Text("Готово") } },
    )
}

@Composable
private fun NumberField(value: String, change: (String) -> Unit, label: String, digits: Int, enabled: Boolean) {
    OutlinedTextField(
        value, { change(it.filter { char -> char in '0'..'9' }.take(digits)) },
        enabled = enabled, singleLine = true, label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = change, enabled = enabled,
            modifier = Modifier.semantics { contentDescription = label })
    }
}

private class SandAudio {
    private val sampleRate = 22050
    private val sampleCount = sampleRate / 10 // 100 ms soft granular sand rustle
    private val track: AudioTrack? = runCatching {
        val pcm = ShortArray(sampleCount)
        val rng = Random(42)
        var prev = 0f
        for (i in pcm.indices) {
            val env = sin(PI * i / sampleCount).toFloat()
            val white = rng.nextFloat() * 2f - 1f
            // High-pass / crisp grain texture
            val grain = (white - prev * 0.65f) * 0.45f
            prev = white
            val click = if (rng.nextInt(18) == 0) (rng.nextFloat() * 2f - 1f) * 0.35f else 0f
            pcm[i] = ((grain + click) * env * 4200f).toInt().coerceIn(-32767, 32767).toShort()
        }
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
            .apply { write(pcm, 0, pcm.size) }
    }.getOrNull()

    fun play() {
        runCatching {
            val t = track ?: return
            if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop()
            t.reloadStaticData()
            t.play()
        }
    }

    fun release() {
        runCatching { track?.release() }
    }
}

private fun goldText(value: Long) = value.toString().reversed().chunked(3).joinToString(" ").reversed()

private fun readSave(resolver: android.content.ContentResolver, uri: Uri): String {
    return requireNotNull(resolver.openInputStream(uri)).use { source ->
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = source.read(buffer)
            if (count < 0) break
            require(bytes.size() + count <= SaveFormat.MAX_BYTES)
            bytes.write(buffer, 0, count)
        }
        bytes.toString("UTF-8")
    }
}
