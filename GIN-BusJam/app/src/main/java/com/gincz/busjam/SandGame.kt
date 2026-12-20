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

data class Cargo(val car: Car, val sand: Int = 0, val phase: Int = -1, val wait: Int = 6, val lastTake: Int = 0)
data class Tunnel(val position: Cell, val car: Car, val afterCar: Int, val readyAt: Int? = null)

data class Round(
    val field: Map<Int, Car>,
    val conveyor: List<Cargo> = emptyList(),
    val pile: SandPile = SandPile.EMPTY,
    val slots: Int = 5,
    val moves: Int = 0,
    val tunnel: Tunnel? = null,
    val clock: Int = 0,
    val idleTicks: Int = 0,
    val delivered: Int = 0,
)

data class Level(
    val number: Int,
    val columns: Int,
    val rows: Int,
    val walls: Set<Cell>,
    val initial: Round,
    val solution: List<Int>,
    val warpedArt: Boolean = false,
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

    fun won(round: Round) = round.pile.empty && round.field.isEmpty() && round.conveyor.isEmpty() && round.tunnel == null

    fun stalled(round: Round) = !won(round) && !SandRoad.canAdvance(round) &&
        (round.conveyor.size >= round.slots || round.field.keys.none { available(round, it).isNotEmpty() })

    fun act(round: Round, action: Action): Round? {
        if (won(round)) return null
        return when (action.kind) {
            ActionKind.TAP -> tap(round, action.index)
            ActionKind.SLOT -> round.takeIf { it.slots < 7 }?.copy(slots = round.slots + 1)
            ActionKind.SHUFFLE -> shuffle(round, action.index)
            ActionKind.VIP -> {
                val exposed = round.pile.columns.mapNotNull { it.firstOrNull() }.toSet()
                val car = round.field.values.firstOrNull { SandPile.grain(it.hue) in exposed }
                    ?: round.field.values.firstOrNull() ?: return null
                launch(round, car)
            }
            ActionKind.TICK -> {
                if (action.index !in 1..MAX_TICK_ACTION) return null
                var next = round
                repeat(action.index) {
                    if (!SandRoad.canAdvance(next)) return null
                    next = SandRoad.step(next)
                }
                next
            }
        }
    }

    private fun tap(round: Round, id: Int): Round? {
        val car = round.field[id] ?: return null
        if (available(round, id).isEmpty()) return null
        return launch(round, car)
    }

    private fun launch(round: Round, car: Car): Round? {
        if (round.conveyor.size >= round.slots) return null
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
        return round.copy(field = revealed, conveyor = round.conveyor + Cargo(car), moves = moves,
            tunnel = tunnel, idleTicks = 0)
    }

    private fun shuffle(round: Round, seed: Int): Round? {
        val cars = round.field.values.toList()
        val exposed = round.pile.columns.mapNotNull { it.firstOrNull() }.toSet()
        val random = Random(seed)
        val pair = cars.filter { SandPile.grain(it.hue) !in exposed && available(round, it.id).isNotEmpty() }
            .shuffled(random).firstNotNullOfOrNull { open ->
                cars.firstOrNull { it.length == open.length && SandPile.grain(it.hue) in exposed }?.let { open to it }
        } ?: cars.shuffled(random).firstNotNullOfOrNull { first ->
            cars.firstOrNull { it.hue != first.hue && it.length == first.length }?.let { first to it }
        } ?: return null
        val (first, second) = pair
        // Move each car together with its load limit, retaining the orientation of its parking spot.
        return round.copy(field = round.field + mapOf(
            first.id to first.copy(hue = second.hue, capacity = second.capacity),
            second.id to second.copy(hue = first.hue, capacity = first.capacity),
        ))
    }

    fun prove(): Round? {
        var round = initial
        for (id in solution) {
            var waiting = 0
            while (round.conveyor.size >= round.slots && SandRoad.canAdvance(round) && waiting++ < SandRoad.PERIOD * 10) {
                round = SandRoad.step(round)
            }
            round = tap(round, id) ?: return null
            repeat(8) { if (SandRoad.canAdvance(round)) round = SandRoad.step(round) }
        }
        repeat(SandRoad.PERIOD * 14) {
            if (won(round)) return round
            if (!SandRoad.canAdvance(round)) return null
            round = SandRoad.step(round)
        }
        return null
    }
}

@Serializable
enum class ActionKind { TAP, SLOT, SHUFFLE, VIP, TICK }

const val MAX_TICK_ACTION = 1024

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
        if (number == 1) return firstLevel()
        val random = Random(197309 + number * 137 + 100_000)
        val columns = (5 + (number - 1) / 7).coerceAtMost(9)
        val rows = (6 + (number - 1) / 6).coerceAtMost(10)
        val circular = number >= 9 && number % 4 in setOf(0, 1)
        val candidates = buildList {
            for (y in 0 until rows) for (x in 0 until columns) {
                val ellipse = (x - (columns - 1) / 2f) / (columns / 2f)
                val vertical = (y - (rows - 1) / 2f) / (rows / 2f)
                val keep = if (circular) ellipse * ellipse + vertical * vertical in .07f..1.02f
                    else !(x == 0 && y == rows - 1)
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
        val geometry = Level(number, columns, rows, walls, empty, emptyList())
        val remaining = footprints.mapIndexed { id, footprint ->
            id to footprint.car(id, footprint.directions.first(), Hue.BLUE, 4)
        }.toMap().toMutableMap()
        val order = mutableListOf<Car>()
        val palette = when (number) {
            2 -> listOf(Hue.BLUE, Hue.CREAM, Hue.YELLOW, Hue.ORANGE, Hue.TEAL, Hue.RED)
            3 -> listOf(Hue.CREAM, Hue.ORANGE, Hue.RED, Hue.GREEN, Hue.YELLOW, Hue.BLUE)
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
        return balance(geometry.copy(initial = Round(visible, tunnel = tunnel), solution = order.map { it.id }), palette)
    }

    private fun firstLevel(): Level {
        val cars = buildList {
            fun addAt(x: Int, y: Int, hue: Hue, heading: Direction, length: Int = 1) {
                add(Car(id = this@buildList.size, front = Cell(x, y), direction = heading, length = length,
                    hue = hue, capacity = if (length == 2) 6 else 4))
            }
            addAt(5, 5, Hue.ORANGE, Direction.RIGHT)
            addAt(0, 0, Hue.ORANGE, Direction.LEFT, 2)
            addAt(2, 0, Hue.CREAM, Direction.UP, 2)
            addAt(3, 0, Hue.TEAL, Direction.UP, 2)
            addAt(5, 0, Hue.BLUE, Direction.RIGHT, 2)
            addAt(0, 1, Hue.ORANGE, Direction.LEFT, 2)
            addAt(5, 1, Hue.ORANGE, Direction.RIGHT, 2)
            addAt(0, 2, Hue.CREAM, Direction.DOWN)
            addAt(2, 2, Hue.RED, Direction.UP)
            addAt(3, 2, Hue.BLUE, Direction.UP)
            addAt(5, 2, Hue.TEAL, Direction.DOWN)
            addAt(0, 3, Hue.TEAL, Direction.DOWN)
            addAt(2, 4, Hue.YELLOW, Direction.DOWN, 2)
            addAt(3, 4, Hue.ORANGE, Direction.DOWN, 2)
            addAt(5, 3, Hue.CREAM, Direction.DOWN)
            addAt(0, 4, Hue.YELLOW, Direction.LEFT)
            addAt(5, 4, Hue.RED, Direction.RIGHT)
            addAt(0, 5, Hue.BLUE, Direction.LEFT)
            addAt(2, 5, Hue.RED, Direction.DOWN)
            addAt(3, 5, Hue.YELLOW, Direction.DOWN)
        }
        val field = cars.associateBy(Car::id)
        val template = Level(1, 6, 6, emptySet(), Round(field), emptyList(), warpedArt = true)
        val remaining = field.toMutableMap()
        val order = buildList {
            while (remaining.isNotEmpty()) {
                val car = remaining.values.first { template.exitPath(remaining, it).isNotEmpty() }
                add(car.id)
                remaining.remove(car.id)
            }
        }
        return balance(template.copy(solution = order), cars.map { it.hue }.distinct())
    }

    private fun balance(template: Level, palette: List<Hue>): Level {
        val field = template.initial.field
        val tunnel = template.initial.tunnel
        val fleet = (field.values + listOfNotNull(tunnel?.car)).groupBy(Car::hue)
        fun withPile(pile: SandPile): Level? {
            val grains = pile.counts()
            val capacities = HashMap<Int, Int>()
            for ((hue, cars) in fleet) {
                val count = grains[hue] ?: return null
                if (count < cars.size * 3) return null
                var budget = count - cars.size
                var weight = cars.sumOf(Car::capacity)
                for (car in cars) {
                    val share = budget * car.capacity / weight
                    capacities[car.id] = 1 + share
                    budget -= share
                    weight -= car.capacity
                }
            }
            return template.copy(initial = template.initial.copy(pile = pile,
                field = field.mapValues { (id, car) -> car.copy(capacity = capacities.getValue(id)) },
                tunnel = tunnel?.copy(car = tunnel.car.copy(capacity = capacities.getValue(tunnel.car.id)))))
        }
        val activePalette = palette.filter { it in fleet }
        val art = SandPattern(template.number, activePalette).create()
        val level = withPile(art)
        if (level != null && level.prove() != null) return level
        val fallback = requireNotNull(withPile(SandPattern.stripes(activePalette)))
        check(fallback.prove() != null) { "Level ${template.number}: sand is not reachable" }
        return fallback
    }
}
