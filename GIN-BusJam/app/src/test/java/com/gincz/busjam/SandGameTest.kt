package com.gincz.busjam

import org.junit.Assert.*
import org.junit.Test

class SandGameTest {
    @Test(timeout = 240_000) fun allLevelsConserveSandAndAllowFivePlaceSolutions() {
        for (number in 1..Levels.LAST) {
            val level = Levels.generate(number)
            val fleet = level.initial.field.values + listOfNotNull(level.initial.tunnel?.car)
            assertEquals(level.initial.pile.counts(), fleet.groupingBy(Car::hue).fold(0) { total, car ->
                total + car.capacity
            })
            assertNotNull("Level $number cannot finish", level.prove())
        }
        assertEquals(Levels.generate(1), Levels.generate(1))
    }

    @Test(timeout = 5_000) fun firstLevelPlaysFromTheIntroArrowWithSeveralMovingCars() {
        var session = Session.restore(Save())
        val first = session.round.field.getValue(0)
        assertEquals(Direction.RIGHT, first.direction)
        assertEquals(Hue.ORANGE, first.hue)
        assertEquals(Cell(5, 5), first.front)
        session = requireNotNull(session.apply(Action(ActionKind.TAP, first.id)))
        assertEquals(0, session.round.conveyor.single().sand)
        val blue = session.round.field.values.first { it.hue == Hue.BLUE &&
            session.level.available(session.round, it.id).isNotEmpty() }
        session = requireNotNull(session.apply(Action(ActionKind.TAP, blue.id)))
        assertEquals(2, session.round.conveyor.size)
        var runningTogether = false
        var partiallyFilled = false
        val initialGrains = session.round.pile.counts().values.sum()
        repeat(SandRoad.PERIOD) {
            if (SandRoad.canAdvance(session.round)) session = requireNotNull(session.apply(Action(ActionKind.TICK, 1)))
            runningTogether = runningTogether || session.round.conveyor.count { it.phase >= 0 } == 2
            partiallyFilled = partiallyFilled || session.round.conveyor.any { it.sand in 1 until it.car.capacity }
        }
        assertTrue(runningTogether)
        assertTrue(partiallyFilled)
        assertTrue(session.round.pile.counts().values.sum() < initialGrains)
        assertEquals(70_000L, session.save.gold)
        assertEquals(session, SaveFormat.decode(SaveFormat.encode(session.save)))
    }

    @Test(timeout = 2_000) fun arrowsRespectBlockersTailsAndDiagonalCorners() {
        val red = car(0, Cell(1, 1), Hue.RED, Direction.RIGHT, length = 2)
        val blue = car(1, Cell(2, 1), Hue.BLUE, Direction.UP)
        val level = arena(red, blue)
        assertTrue(level.available(level.initial, red.id).isEmpty())
        val after = requireNotNull(level.act(level.initial, Action(ActionKind.TAP, blue.id)))
        assertEquals(listOf(Cell(1, 1), Cell(2, 1), Cell(3, 1), Cell(4, 1), Cell(5, 1)),
            level.available(after, red.id))
        val diagonal = red.copy(direction = Direction.NE, length = 1)
        assertTrue(level.exitPath(mapOf(red.id to diagonal, blue.id to blue), diagonal).isEmpty())
        assertTrue(level.copy(walls = setOf(Cell(3, 1))).available(after, red.id).isEmpty())
    }

    @Test fun matchingGrainsFallIntoThePassingCarAndThePileSlumps() {
        val stack = List(SandPile.WIDTH) { "AAAA" }.toMutableList().apply { set(10, "AAAII") }
        val red = Cargo(car(0, Cell(0, 0), Hue.RED).copy(capacity = 8), phase = SandRoad.EDGE + 9)
        val blue = Cargo(car(1, Cell(1, 0), Hue.BLUE), phase = SandRoad.EDGE + 1)
        val start = Round(emptyMap(), listOf(red, blue), SandPile(stack))
        val after = SandRoad.step(start)
        assertEquals(1, after.conveyor.first().sand)
        assertEquals(0, after.conveyor.last().sand)
        assertEquals(2, after.pile.counts()[Hue.PINK])
        assertEquals(start.pile.counts().getValue(Hue.RED) - 1, after.pile.counts()[Hue.RED])
        val uneven = start.copy(conveyor = emptyList(),
            pile = SandPile(List(SandPile.WIDTH) { if (it == 4) "AAAAAA" else "" }))
        val levelled = SandRoad.step(uneven)
        assertTrue(levelled.pile.columns[4].length < 6)
        assertEquals(uneven.pile.counts(), levelled.pile.counts())
    }

    @Test fun aTruckLoopsUntilFullThenLeavesThroughTheRightEdge() {
        val red = car(0, Cell(0, 0), Hue.RED).copy(capacity = 30)
        val pile = SandPile(List(SandPile.WIDTH) { if (it in 5..24) "A".repeat(8) else "" })
        val initial = Round(emptyMap(), listOf(Cargo(red, phase = -1, wait = 0)), pile)
        val level = Level(1, 1, 1, emptySet(), initial, emptyList())
        var session = Session.restore(Save(), level)
        var loops = 0
        var loadedAfterLoop = false
        var delivered = 0
        var completed = false
        for (step in 0 until SandRoad.PERIOD * 10) {
            if (completed) break
            if (!SandRoad.canAdvance(session.round)) break
            val before = session.round.conveyor.firstOrNull()
            session = requireNotNull(session.apply(Action(ActionKind.TICK, 1)))
            val after = session.round.conveyor.firstOrNull()
            if (after == null) {
                delivered = session.round.delivered
                completed = true
                continue
            }
            if (before != null && after.phase < before.phase) loops++
            if (loops >= 1 && after.sand > 20) loadedAfterLoop = true
        }
        assertEquals(1, delivered)
        assertEquals(1, loops)
        assertTrue("Truck keeps collecting during the second pass", loadedAfterLoop)
        assertEquals(30, session.round.conveyor.size + session.round.delivered * 30)
        assertEquals(130, session.round.pile.counts().values.sum())
    }

    @Test fun fullRoadRejectsExtraCarsUntilTheyExitOrAPlaceIsBought() {
        val cars = (0..5).map { car(it, Cell(it, 0), Hue.RED) }
        val level = arena(*cars.toTypedArray()).copy(columns = 6)
        val busy = cars.take(5).fold(level.initial) { state, car ->
            requireNotNull(level.act(state, Action(ActionKind.TAP, car.id)))
        }
        assertNull(level.act(busy, Action(ActionKind.TAP, 5)))
        assertFalse(level.stalled(busy))
        val expanded = requireNotNull(level.act(busy, Action(ActionKind.SLOT)))
        assertNotNull(level.act(expanded, Action(ActionKind.TAP, 5)))
        val full = busy.copy(conveyor = listOf(Cargo(cars[0], sand = cars[0].capacity, phase = SandRoad.PERIOD - 1)))
        assertEquals(1, SandRoad.step(full).delivered)
        assertTrue(SandRoad.step(full).conveyor.isEmpty())
    }

    @Test fun undoRewindsRoadTicksAndPreservesPaidParkingUpgrade() {
        val start = Session.restore(Save())
        val tap = requireNotNull(start.apply(Action(ActionKind.TAP, start.level.solution.first())))
        val expanded = requireNotNull(tap.apply(Action(ActionKind.SLOT), 700))
        val driven = (1..25).fold(expanded) { session, _ ->
            requireNotNull(session.apply(Action(ActionKind.TICK, 1)))
        }
        assertEquals(Action(ActionKind.TICK, 25), driven.save.actions.last())
        val undone = requireNotNull(driven.undo(150))
        assertEquals(start.round.copy(slots = 6), undone.round)
        assertEquals(69_150L, undone.save.gold)
        assertEquals(undone, SaveFormat.decode(SaveFormat.encode(undone.save)))
    }

    @Test fun legacySavePreservesAccountAndRewardOnlyPaysOnce() {
        val migrated = SaveFormat.decode(SaveFormat.encode(Save(schema = 2, gold = 8432, actions = listOf(Action(ActionKind.TAP, 0)))))
        assertEquals(8432L, migrated.save.gold)
        assertEquals(3, migrated.save.schema)
        assertTrue(migrated.save.actions.isEmpty())
        val red = car(0, Cell(0, 0), Hue.RED).copy(capacity = 1)
        val initial = Round(mapOf(0 to red), pile = SandPile(List(SandPile.WIDTH) { if (it == 5) "A" else "" }))
        val level = Level(1, 1, 1, emptySet(), initial, listOf(0))
        val launched = requireNotNull(Session.restore(Save(), level).apply(Action(ActionKind.TAP, 0)))
        var session = launched
        repeat(SandRoad.PERIOD * 2) {
            if (!session.won) session = requireNotNull(session.apply(Action(ActionKind.TICK, 1)))
        }
        assertTrue(session.won)
        assertEquals(70_100L, session.save.gold)
        assertEquals(2, session.save.unlocked)
        assertNull(session.apply(Action(ActionKind.TICK, 1)))
    }

    private fun car(id: Int, cell: Cell, hue: Hue, direction: Direction = Direction.UP, length: Int = 1) =
        Car(id, cell, direction, length, hue, 4)

    private fun arena(vararg cars: Car) = Level(1, 4, 4, emptySet(),
        Round(cars.associateBy(Car::id), pile = SandPattern.stripes(cars.map(Car::hue).distinct())), emptyList())
}
