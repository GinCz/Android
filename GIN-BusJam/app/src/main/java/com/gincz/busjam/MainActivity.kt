package com.gincz.busjam

import android.media.AudioManager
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
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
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
    val busy = journey != null || blocked >= 0
    var tone by remember { mutableStateOf<ToneGenerator?>(null) }
    DisposableEffect(Unit) { onDispose { tone?.release() } }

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
    var roadFraction by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(ticking, session.level.number) {
        if (!ticking) {
            roadFraction = 0f
            return@LaunchedEffect
        }
        val stepNanos = SandRoad.STEP_MS * 1_000_000L
        var previous = withFrameNanos { it }
        var accumulated = 0L
        while (true) {
            val now = withFrameNanos { it }
            accumulated += (now - previous).coerceIn(0L, stepNanos * 3)
            previous = now
            while (accumulated >= stepNanos) {
                val next = session.apply(Action(ActionKind.TICK, 1)) ?: return@LaunchedEffect
                update(next, write = next.won || !SandRoad.canAdvance(next.round) || next.round.clock % 12 == 0)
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
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFC9DFEA), Color(0xFFA8B4D2)))),
        contentAlignment = Alignment.TopCenter,
    ) {
        val compact = maxHeight < 440.dp
        Column(
            Modifier.widthIn(max = 590.dp).fillMaxWidth()
                .then(if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier.fillMaxHeight())
                .padding(bottom = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().then(if (compact) Modifier.height(420.dp) else Modifier.weight(1f))) {
                TrafficBoard(level, round, { BoardMotion(journey, animation.value, blocked, roadFraction) },
                    busy || transferring, ::tap, { use(Booster.SLOT) }, Modifier.fillMaxSize())
                TopBar(session.save.gold, level.number, round.delivered,
                    Modifier.align(Alignment.TopCenter).padding(start = 16.dp, end = 16.dp, top = 14.dp))
            }
            Text(guide, Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 2.dp),
                textAlign = TextAlign.Center, color = Ink, style = MaterialTheme.typography.labelSmall)
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(Booster.VIP, Booster.UNDO, Booster.SHUFFLE).forEach { booster ->
                    val enabled = !busy && !session.won && !transferring && when (booster) {
                        Booster.UNDO -> session.canUndo
                        Booster.SLOT -> round.slots < 7
                        else -> true
                    }
                    BoosterButton(booster, session.save.freeBoosters, enabled, Modifier.weight(1f)) { use(booster) }
                }
                IconButton(enabled = !busy && !transferring, onClick = { message = ""; settings = true },
                    modifier = Modifier.semantics { contentDescription = "Пауза и настройки" }) {
                    Surface(shape = RoundedCornerShape(50), color = Color(0xFF356198), contentColor = Color.White) {
                        Text("Ⅱ", Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            fontSize = 19.sp, fontWeight = FontWeight.Black)
                    }
                }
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
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Stat("◉ ", goldText(gold), "Золото: ${goldText(gold)}")
        Stat("", "УРОВЕНЬ $level", "Уровень $level")
        Stat("★ ", "$delivered", "Машин заполнено: $delivered")
    }
}

@Composable
private fun Stat(symbol: String, value: String, hint: String) {
    Surface(color = Color(0xBA284668), contentColor = Color.White, shape = RoundedCornerShape(50)) {
        Row(Modifier.semantics { contentDescription = hint }.padding(horizontal = 9.dp, vertical = 3.dp)) {
            if (symbol.isNotEmpty()) Text(symbol, fontSize = 13.sp, fontWeight = FontWeight.Black, color = Gold)
            Text(value, fontSize = 13.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun BoosterButton(booster: Booster, free: Boolean, enabled: Boolean, modifier: Modifier, use: () -> Unit) {
    Surface(
        onClick = use,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape(11.dp),
        color = if (enabled) Color(0xFFDAE7F0) else Color(0xFFC4D1E4),
        shadowElevation = if (enabled) 2.dp else 0.dp,
    ) {
        Column(Modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(booster.icon, color = if (enabled) Color(0xFF7351C5) else Color(0xFF657D92), fontSize = 24.sp,
                lineHeight = 24.sp, fontWeight = FontWeight.Black)
            Text("${booster.title} · ${if (free) "∞" else booster.cost}", color = Ink, fontSize = 10.sp,
                fontWeight = FontWeight.Bold, maxLines = 1)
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
                Text("GIN-BusJam · v002", style = MaterialTheme.typography.labelSmall)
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
