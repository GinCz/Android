package com.gincz.busjam

import kotlinx.serialization.Serializable
import kotlinx.serialization.Required
import kotlinx.serialization.json.Json

@Serializable
data class Save(
    @Required val schema: Int = 3,
    val gold: Long = 70_000,
    val level: Int = 1,
    val unlocked: Int = 1,
    val freeBoosters: Boolean = false,
    val selectAnyLevel: Boolean = false,
    val sound: Boolean = true,
    val vibration: Boolean = true,
    val actions: List<Action> = emptyList(),
)

data class Session(val save: Save, val level: Level, val round: Round) {
    val won get() = level.won(round)

    fun apply(action: Action, cost: Long = 0): Session? {
        val price = if (save.freeBoosters) 0 else cost
        if (save.gold < price || save.actions.size >= SaveFormat.MAX_ACTIONS) return null
        val next = level.act(round, action) ?: return null
        val won = level.won(next)
        val last = save.actions.lastOrNull()
        val actions = if (action.kind == ActionKind.TICK && last?.kind == ActionKind.TICK &&
            last.index + action.index <= MAX_TICK_ACTION
        ) save.actions.dropLast(1) + last.copy(index = last.index + action.index) else save.actions + action
        return copy(
            save = save.copy(
                gold = (save.gold - price + if (won) level.reward else 0).coerceAtMost(SaveFormat.MAX_GOLD),
                unlocked = if (won) maxOf(save.unlocked, (level.number + 1).coerceAtMost(Levels.LAST))
                else save.unlocked,
                actions = actions,
            ),
            round = next,
        )
    }

    private val lastMove get() = save.actions.indexOfLast { it.kind != ActionKind.SLOT && it.kind != ActionKind.TICK }
    val canUndo get() = !won && save.actions.getOrNull(lastMove)?.kind == ActionKind.TAP

    fun undo(cost: Long): Session? {
        val price = if (save.freeBoosters) 0 else cost
        if (!canUndo || save.gold < price) return null
        val actions = save.actions.take(lastMove) + save.actions.drop(lastMove + 1).filter { it.kind == ActionKind.SLOT }
        return restore(save.copy(gold = save.gold - price, actions = actions), level)
    }

    fun open(number: Int): Session = restore(save.copy(level = number, actions = emptyList()))

    companion object {
        fun restore(save: Save, level: Level = Levels.generate(save.level)): Session {
            val round = save.actions.fold(level.initial) { state, action ->
                requireNotNull(level.act(state, action)) { "Illegal move in save" }
            }
            return Session(save, level, round)
        }
    }
}

object SaveFormat {
    const val MAX_BYTES = 1_000_000
    const val MAX_ACTIONS = 8192
    const val MAX_GOLD = 999_999_999_999L
    private val json = Json { encodeDefaults = true }

    fun encode(save: Save): String = json.encodeToString(Save.serializer(), save)

    fun decode(text: String): Session {
        require(text.length <= MAX_BYTES)
        val decoded = json.decodeFromString(Save.serializer(), text)
        require(decoded.schema in 1..3)
        val save = if (decoded.schema < 3) decoded.copy(schema = 3, actions = emptyList()) else decoded
        require(save.gold in 0..MAX_GOLD)
        require(save.level in 1..Levels.LAST && save.unlocked in 1..Levels.LAST)
        require(save.actions.size <= MAX_ACTIONS)
        val ticks = save.actions.filter { it.kind == ActionKind.TICK }
        require(ticks.all { it.index in 1..MAX_TICK_ACTION } && ticks.sumOf(Action::index) <= 30_000)
        val session = Session.restore(save)
        if (session.won) require(save.unlocked >= minOf(save.level + 1, Levels.LAST))
        return session
    }
}
