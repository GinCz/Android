package com.gincz.busjam

import org.junit.Assert.*
import org.junit.Test

class SandGameTest {
    @Test fun allLevelsHaveAWinningRouteAndExactSandVolumes() {
        val capacities = mutableSetOf<Int>()
        val colors = mutableSetOf<Hue>()
        for (number in 1..Levels.LAST) {
            val level = Levels.generate(number)
            assertEquals(level, Levels.generate(number))
            val cars = level.initial.field.values + listOfNotNull(level.initial.tunnel?.car)
            assertEquals(
                level.sand.groupingBy { it.hue }.fold(0) { total, band -> total + band.volume },
                cars.groupingBy { it.hue }.fold(0) { total, car -> total + car.capacity },
            )
            val end = level.solution.fold(level.initial) { state, id ->
                assertFalse("Level $number stalled", level.stalled(state))
                requireNotNull(level.act(state, tap(id)))
            }
            assertTrue(level.won(end))
            assertNull(end.tunnel)
            capacities += cars.map { it.capacity }
            colors += cars.map { it.hue }
        }
        assertEquals(setOf(4, 6, 8), capacities)
        assertEquals(Hue.entries.toSet(), colors)
    }

    @Test(timeout = 2_000) fun arrowsRespectBlockersTailsAndDiagonalCorners() {
        val red = car(0, Cell(1, 1), Hue.RED, Direction.RIGHT, length = 2)
        val blue = car(1, Cell(2, 1), Hue.BLUE, Direction.UP)
        val level = arena(red, blue)
        assertTrue(level.available(level.initial, red.id).isEmpty())
        val after = requireNotNull(level.act(level.initial, tap(blue.id)))
        assertEquals(listOf(Cell(1, 1), Cell(2, 1), Cell(3, 1), Cell(4, 1), Cell(5, 1)),
            level.available(after, red.id))
        val diagonal = red.copy(direction = Direction.NE, length = 1)
        assertTrue(level.exitPath(mapOf(red.id to diagonal, blue.id to blue), diagonal).isEmpty())
        assertTrue(level.copy(walls = setOf(Cell(3, 1))).available(after, red.id).isEmpty())
    }

    @Test fun queuedCargoCollectsWhenExposedAndFullRoadRejectsWrongColor() {
        val red = car(0, Cell(0, 0), Hue.RED)
        val blue = car(1, Cell(1, 0), Hue.BLUE)
        val green = car(2, Cell(2, 0), Hue.GREEN)
        val level = arena(red, blue, green)
        val waiting = requireNotNull(level.act(level.initial, tap(blue.id)))
        assertEquals(listOf(Cargo(blue)), waiting.conveyor)
        assertEquals(0, waiting.sandIndex)
        val filled = requireNotNull(level.act(waiting, tap(red.id)))
        assertEquals(2, filled.sandIndex)
        assertTrue(filled.conveyor.isEmpty())
        val full = waiting.copy(conveyor = List(5) { Cargo(blue) })
        assertNull(level.act(full, tap(green.id)))
        assertNotNull(level.act(full, tap(red.id)))
        val expanded = requireNotNull(level.act(full, Action(ActionKind.SLOT)))
        assertNotNull(level.act(expanded, tap(green.id)))
    }

    @Test fun sandCanPartiallyFillVehiclesAcrossMultipleBands() {
        val red = car(0, Cell(0, 0), Hue.RED).copy(capacity = 6)
        val blue = car(1, Cell(1, 0), Hue.BLUE)
        val level = arena(red, blue).copy(sand = listOf(SandBand(Hue.RED, 4), SandBand(Hue.BLUE, 4), SandBand(Hue.RED, 2)))
        val first = requireNotNull(level.act(level.initial, tap(red.id)))
        assertEquals(listOf(Cargo(red, 4)), first.conveyor)
        assertEquals(1, first.sandIndex)
        assertTrue(level.won(requireNotNull(level.act(first, tap(blue.id)))))
    }

    @Test fun tunnelReleasesAfterTwoMovesAndFrozenVehiclesWait() {
        val level = Levels.generate(30)
        val tunnel = requireNotNull(level.initial.tunnel)
        val first = requireNotNull(level.act(level.initial, tap(level.solution[0])))
        assertFalse(tunnel.car.id in first.field)
        val second = requireNotNull(level.act(first, tap(level.solution[1])))
        assertFalse(tunnel.car.id in second.field)
        val third = requireNotNull(level.act(second, tap(level.solution[2])))
        assertEquals(tunnel.car, third.field[tunnel.car.id])
        assertNull(third.tunnel)
        val ice = car(0, Cell(0, 0), Hue.RED).copy(thawAt = 1)
        val helper = car(1, Cell(1, 0), Hue.BLUE)
        val small = arena(ice, helper)
        assertNull(small.act(small.initial, tap(ice.id)))
        assertTrue(small.available(requireNotNull(small.act(small.initial, tap(helper.id))), ice.id).isNotEmpty())
    }

    @Test fun boostersUndoAndSaveRestoreTheSameRound() {
        val start = Session.restore(Save())
        val moved = requireNotNull(start.apply(tap(start.level.solution.first())))
        val expanded = requireNotNull(moved.apply(Action(ActionKind.SLOT), 700))
        val undone = requireNotNull(expanded.undo(150))
        assertEquals(start.round.copy(slots = 6), undone.round)
        assertEquals(69_150L, undone.save.gold)
        val shuffled = requireNotNull(start.apply(Action(ActionKind.SHUFFLE, 13), 350))
        assertNotEquals(start.round.field, shuffled.round.field)
        assertEquals(volume(start), volume(shuffled))
        val vip = requireNotNull(start.apply(Action(ActionKind.VIP), 500))
        assertEquals(1, vip.round.sandIndex)
        assertEquals(69_500L, vip.save.gold)
        assertEquals(vip, SaveFormat.decode(SaveFormat.encode(vip.save)))
    }

    @Test fun rewardAppliesOnceAndInvalidActionsDoNotImport() {
        val start = Session.restore(Save())
        val won = start.level.solution.fold(start) { session, id -> requireNotNull(session.apply(tap(id))) }
        assertTrue(won.won)
        assertEquals(70_100L, won.save.gold)
        assertEquals(2, won.save.unlocked)
        assertEquals(won, SaveFormat.decode(SaveFormat.encode(won.save)))
        assertNull(won.apply(tap(0)))
        assertThrows(IllegalArgumentException::class.java) {
            SaveFormat.decode(SaveFormat.encode(start.save.copy(actions = listOf(tap(Int.MAX_VALUE)))))
        }
        val migrated = SaveFormat.decode(SaveFormat.encode(Save(schema = 1, gold = 8432, actions = listOf(tap(0)))))
        assertEquals(8432L, migrated.save.gold)
        assertEquals(2, migrated.save.schema)
        assertTrue(migrated.save.actions.isEmpty())
    }

    private fun volume(session: Session) = session.round.field.values.groupingBy { it.hue }
        .fold(0) { total, car -> total + car.capacity }

    private fun tap(id: Int) = Action(ActionKind.TAP, id)

    private fun car(id: Int, cell: Cell, hue: Hue, direction: Direction = Direction.UP, length: Int = 1) =
        Car(id, cell, direction, length, hue, 4)

    private fun arena(vararg cars: Car) = Level(1, 4, 4, emptySet(), cars.map { SandBand(it.hue, it.capacity) },
        Round(cars.associateBy { it.id }), emptyList())
}
