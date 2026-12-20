package com.gincz.busjam

import kotlinx.serialization.Serializable
import kotlin.random.Random

enum class Hue { RED, BLUE, GREEN, YELLOW, VIOLET, ORANGE, TEAL, CREAM, PINK }

data class Cell(val x: Int, val y: Int) {
    operator fun plus(other: Cell) = Cell(x + other.x, y + other.y)
    operator fun minus(other: Cell) = Cell(x - other.x, y - other.y)
}

enum class Direction(val step: Cell) {
    UP(Cell(0, -1)), RIGHT(Cell(1, 0)), DOWN(Cell(0, 1)), LEFT(Cell(-1, 0)),
    NE(Cell(1, -1)), SE(Cell(1, 1)), SW(Cell(-1, 1)), NW(Cell(-1, -1)),
}

data class Car(
    val id: Int,
    val front: Cell,
    val direction: Direction,
    val length: Int,
    val hue: Hue,
    val capacity: Int,
    val hidden: Boolean = false,
    val thawAt: Int = 0,
) {
    val cells get() = if (length == 1) listOf(front) else listOf(front, front - direction.step)
}

data class Cargo(val car: Car, val sand: Int = 0)
data class SandBand(val hue: Hue, val volume: Int)
data class Tunnel(val position: Cell, val car: Car, val afterCar: Int, val readyAt: Int? = null)

data class Round(
    val field: Map<Int, Car>,
    val conveyor: List<Cargo> = emptyList(),
    val sandIndex: Int = 0,
    val sandUsed: Int = 0,
    val slots: Int = 5,
    val moves: Int = 0,
    val tunnel: Tunnel? = null,
)

data class Level(
    val number: Int,
    val columns: Int,
    val rows: Int,
    val walls: Set<Cell>,
    val sand: List<SandBand>,
    val initial: Round,
    val solution: List<Int>,
) {
    val reward get() = 100 + (number - 1).coerceAtMost(30) * 5

    private fun isOnBoard(cell: Cell) = cell.x in 0 until columns && cell.y in 0 until rows

    /** A vehicle can move in only the direction marked on its roof. */
    fun exitPath(field: Map<Int, Car>, car: Car): List<Cell> {
        val occupied = field.values.flatMapTo(HashSet()) { it.cells }
        return route(car, occupied)
    }

    internal fun route(car: Car, occupied: Set<Cell>): List<Cell> {
        val footprint = car.cells
        fun blocked(cell: Cell) = cell in walls || (cell in occupied && cell !in footprint)
        val step = car.direction.step
        return buildList {
            var front = car.front
            add(front)
            repeat(maxOf(columns, rows) + car.length) {
                if (step.x != 0 && step.y != 0 &&
                    (blocked(Cell(front.x + step.x, front.y)) || blocked(Cell(front.x, front.y + step.y)))
                ) return emptyList()
                front += step
                if (blocked(front)) return emptyList()
                add(front)
                if (!isOnBoard(front) && (car.length == 1 || !isOnBoard(front - step))) return@buildList
            }
            return emptyList()
        }
    }

    fun available(round: Round, id: Int): List<Cell> {
        val car = round.field[id] ?: return emptyList()
        return if (!car.hidden && car.thawAt <= round.moves) exitPath(round.field, car) else emptyList()
    }

    fun won(round: Round) = round.sandIndex == sand.size && round.field.isEmpty() && round.conveyor.isEmpty()

    fun stalled(round: Round) = !won(round) && round.field.keys.none { tap(round, it) != null }

    fun act(round: Round, action: Action): Round? {
        if (won(round)) return null
        return when (action.kind) {
            ActionKind.TAP -> tap(round, action.index)
            ActionKind.SLOT -> round.takeIf { it.slots < 7 }?.copy(slots = round.slots + 1)
            ActionKind.SHUFFLE -> shuffle(round, action.index)
            ActionKind.VIP -> {
                val target = sand.getOrNull(round.sandIndex)?.hue ?: return null
                val car = round.field.values.firstOrNull { it.hue == target }
                    ?: round.tunnel?.car?.takeIf { it.hue == target }
                    ?: return null
                launch(round, car)
            }
        }
    }

    private fun tap(round: Round, id: Int): Round? {
        val car = round.field[id] ?: return null
        if (available(round, id).isEmpty()) return null
        return launch(round, car)
    }

    private fun launch(round: Round, car: Car): Round? {
        val field = (round.field - car.id).toMutableMap()
        val moves = round.moves + 1
        var tunnel = round.tunnel
        when (car.id) {
            tunnel?.car?.id -> tunnel = null
            tunnel?.afterCar -> tunnel = tunnel?.copy(readyAt = moves + 2)
        }
        val readyAt = tunnel?.readyAt
        if (tunnel != null && readyAt != null && moves >= readyAt) {
            field[tunnel.car.id] = tunnel.car
            tunnel = null
        }
        val revealed = field.mapValues { (_, next) ->
            if (next.hidden && exitPath(field, next).isNotEmpty()) next.copy(hidden = false) else next
        }
        val queued = (round.conveyor + Cargo(car)).toMutableList()
        var bandIndex = round.sandIndex
        var used = round.sandUsed
        while (bandIndex < sand.size) {
            val band = sand[bandIndex]
            val index = queued.indexOfFirst { it.car.hue == band.hue }
            if (index < 0) break
            val cargo = queued[index]
            val loaded = minOf(band.volume - used, cargo.car.capacity - cargo.sand)
            used += loaded
            if (cargo.sand + loaded == cargo.car.capacity) queued.removeAt(index)
            else queued[index] = cargo.copy(sand = cargo.sand + loaded)
            if (used == band.volume) {
                used = 0
                bandIndex++
            }
        }
        if (queued.size > round.slots) return null
        return Round(revealed, queued, bandIndex, used, round.slots, moves, tunnel)
    }

    private fun shuffle(round: Round, seed: Int): Round? {
        // Exchange only vehicles with equal capacity so a color never gains or loses space.
        val target = sand.getOrNull(round.sandIndex)?.hue ?: return null
        val cars = round.field.values.toList()
        val candidates = cars.filter { it.hue != target && available(round, it.id).isNotEmpty() }
        val random = Random(seed)
        val pair = candidates.shuffled(random).firstNotNullOfOrNull { open ->
            cars.firstOrNull { it.hue == target && it.capacity == open.capacity }?.let { open to it }
        } ?: cars.shuffled(random).firstNotNullOfOrNull { first ->
            cars.firstOrNull { it.hue != first.hue && it.capacity == first.capacity }?.let { first to it }
        } ?: return null
        val (first, second) = pair
        return round.copy(field = round.field + mapOf(
            first.id to first.copy(hue = second.hue), second.id to second.copy(hue = first.hue),
        ))
    }
}

@Serializable
enum class ActionKind { TAP, SLOT, SHUFFLE, VIP }

@Serializable
data class Action(val kind: ActionKind, val index: Int = 0)

object Levels {
    const val LAST = 150

    private data class Footprint(val at: Cell, val end: Cell? = null) {
        val directions: List<Direction> get() = when {
            end == null -> Direction.entries
            end.x != at.x -> listOf(Direction.LEFT, Direction.RIGHT)
            else -> listOf(Direction.UP, Direction.DOWN)
        }

        fun car(id: Int, direction: Direction, hue: Hue, capacity: Int): Car {
            val front = if (end != null && end - at == direction.step) end else at
            return Car(id, front, direction, if (end == null) 1 else 2, hue, capacity)
        }
    }

    fun generate(number: Int): Level {
        require(number in 1..LAST)
        val random = Random(197309 + number * 137 + 100_000)
        val columns = (5 + (number - 1) / 7).coerceAtMost(9)
        val rows = (6 + (number - 1) / 6).coerceAtMost(10)
        val circular = number >= 9 && number % 4 in setOf(0, 1)
        val candidates = buildList {
            for (y in 0 until rows) for (x in 0 until columns) {
                val ellipse = (x - (columns - 1) / 2f) / (columns / 2f)
                val vertical = (y - (rows - 1) / 2f) / (rows / 2f)
                val keep = when {
                    number == 1 -> y in 1..4 && (y == 1 || x in 1..3)
                    circular -> ellipse * ellipse + vertical * vertical in .07f..1.02f
                    else -> !(x == 0 && y == rows - 1)
                }
                if (keep) add(Cell(x, y))
            }
        }
        val walls = if (number >= 8 && !circular) setOf(Cell(0, rows - 1)) else emptySet()
        val pool = candidates.toMutableSet()
        val footprints = buildList {
            for (at in candidates) {
                if (!pool.remove(at)) continue
                if (number > 1 && random.nextInt(9) == 0) continue
                val end = if (random.nextInt(4) == 0) {
                    listOf(at + Direction.RIGHT.step, at + Direction.DOWN.step).filter { it in pool }.randomOrNull(random)
                } else null
                if (end != null) pool.remove(end)
                add(Footprint(at, end))
            }
        }
        val empty = Round(emptyMap())
        val geometry = Level(number, columns, rows, walls, emptyList(), empty, emptyList())
        val remaining = footprints.mapIndexed { id, footprint ->
            id to footprint.car(id, footprint.directions.first(), Hue.BLUE, 4)
        }.toMap().toMutableMap()
        val order = mutableListOf<Car>()
        val palette = when (number) {
            1 -> listOf(Hue.ORANGE, Hue.CREAM, Hue.BLUE, Hue.TEAL, Hue.YELLOW, Hue.RED)
            2 -> listOf(Hue.BLUE, Hue.CREAM, Hue.YELLOW, Hue.ORANGE, Hue.TEAL, Hue.RED)
            10 -> listOf(Hue.RED, Hue.BLUE, Hue.PINK, Hue.YELLOW, Hue.VIOLET, Hue.CREAM, Hue.ORANGE)
            12 -> listOf(Hue.RED, Hue.BLUE, Hue.CREAM, Hue.PINK, Hue.GREEN)
            24 -> listOf(Hue.YELLOW, Hue.VIOLET, Hue.BLUE, Hue.ORANGE, Hue.PINK, Hue.GREEN)
            else -> Hue.entries.shuffled(random).take(if (number < 20) 5 else 7)
        }
        while (remaining.isNotEmpty()) {
            val occupied = remaining.values.flatMapTo(HashSet()) { it.cells }
            val chosen = remaining.keys.shuffled(random).firstNotNullOfOrNull { id ->
                val footprint = footprints[id]
                val dirs = if (circular) footprint.directions else footprint.directions.filter { it.ordinal < 4 }
                dirs.shuffled(random).firstNotNullOfOrNull { direction ->
                    footprint.car(id, direction, Hue.BLUE, 4).takeIf { geometry.route(it, occupied).isNotEmpty() }
                }
            }
            checkNotNull(chosen) { "No vehicle has an exit in level $number" }
            val move = order.size
            val hue = if (move < palette.size) palette[move] else palette.random(random)
            val capacity = if (chosen.length == 1) 4 else if (number < 8) 6 else listOf(6, 8).random(random)
            order += chosen.copy(hue = hue, capacity = capacity,
                hidden = number >= 14 && move > 4 && random.nextInt(9) == 0,
                thawAt = if (number >= 25 && move >= 4 && random.nextInt(8) == 0) minOf(move, 6) else 0)
            remaining.remove(chosen.id)
        }
        val field = order.associateBy { it.id }.toMutableMap()
        val tunnel = if (number >= 18) {
            val source = order.first()
            val replacement = order[3]
            field.remove(replacement.id)
            Tunnel(source.front, source.copy(id = replacement.id, hue = replacement.hue,
                capacity = replacement.capacity, hidden = false, thawAt = 0), source.id)
        } else null
        val visible = field.mapValues { (_, car) ->
            if (car.hidden && geometry.exitPath(field, car).isNotEmpty()) car.copy(hidden = false) else car
        }
        val bands = order.fold(mutableListOf<SandBand>()) { bands, car ->
            val last = bands.lastOrNull()
            if (last?.hue == car.hue) bands[bands.lastIndex] = last.copy(volume = last.volume + car.capacity)
            else bands.add(SandBand(car.hue, car.capacity))
            bands
        }
        val level = geometry.copy(sand = bands, initial = Round(visible, tunnel = tunnel), solution = order.map { it.id })
        val finish = level.solution.fold(level.initial) { state, id ->
            checkNotNull(level.act(state, Action(ActionKind.TAP, id))) { "Level $number: certified car $id blocked" }
        }
        check(level.won(finish)) { "Level $number: certificate did not win" }
        return level
    }
}
