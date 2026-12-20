package com.gincz.busjam

/** Columns are packed from the outlet upward. A grain's color travels with it when it slides. */
data class SandPile(val columns: List<String>) {
    val empty get() = columns.all(String::isEmpty)

    fun counts(): Map<Hue, Int> =
        columns.asSequence().flatMap { it.asSequence() }.groupingBy { Hue.entries[it - 'A'] }.eachCount()

    companion object {
        const val WIDTH = 48
        const val HEIGHT = 38
        val EMPTY = SandPile(List(WIDTH) { "" })
        fun grain(hue: Hue) = 'A' + hue.ordinal
    }
}

object SandRoad {
    const val STEP_MS = 150L
    const val EDGE = 5
    const val PERIOD = SandPile.WIDTH + EDGE * 2
    const val IDLE_LIMIT = PERIOD * 3
    private const val GAP = 9

    /** One scoop every 20 capacity points keeps every truck on the road for about two passes. */
    private const val CAPACITY_PER_SCOOP = 20

    fun canAdvance(round: Round) = round.conveyor.isNotEmpty() && round.idleTicks < IDLE_LIMIT

    fun step(round: Round): Round {
        val stacks = round.pile.columns.map(::StringBuilder)
        var delivered = round.delivered
        var changed = false
        val road = round.conveyor.mapNotNull { cargo ->
            if (cargo.phase < 0) return@mapNotNull cargo.copy(wait = (cargo.wait - 1).coerceAtLeast(0))
            val nextPhase = cargo.phase + 1
            if (nextPhase == PERIOD && cargo.sand == cargo.car.capacity) {
                delivered++
                changed = true
                return@mapNotNull null
            }
            val phase = nextPhase % PERIOD
            val outlet = phase - EDGE
            var scooped = 0
            if (outlet in stacks.indices) {
                val color = SandPile.grain(cargo.car.hue)
                val limit = maxOf(1, cargo.car.capacity / CAPACITY_PER_SCOOP)
                // The intake travels under the pile and can reach the neighboring outlets.
                for (column in intArrayOf(outlet, outlet - 1, outlet + 1)) {
                    if (column !in stacks.indices) continue
                    val stack = stacks[column]
                    while (scooped < limit && cargo.sand + scooped < cargo.car.capacity &&
                        stack.isNotEmpty() && stack[0] == color
                    ) {
                        stack.deleteCharAt(0)
                        scooped++
                    }
                }
            }
            if (scooped > 0) changed = true
            cargo.copy(sand = cargo.sand + scooped, phase = phase, lastTake = scooped)
        }.toMutableList()

        val entering = road.indexOfFirst { it.phase < 0 }
        if (entering >= 0 && road[entering].wait == 0 &&
            road.none { it.phase in 0 until GAP || it.phase > PERIOD - GAP }
        ) road[entering] = road[entering].copy(phase = 0)

        // A steep face slumps up to two grains per tick; the alternating sweep avoids a directional bias.
        // Keeping solid-color lanes from burying each other makes simpler layouts recoverable.
        repeat(2) { pass ->
            val sweep = if ((round.clock + pass) % 2 == 0) stacks.indices else stacks.indices.reversed()
            for (index in sweep) {
                val source = stacks[index]
                if (source.length < 2) continue
                val left = (index - 1).coerceAtLeast(0)
                val right = (index + 1).coerceAtMost(stacks.lastIndex)
                val to = if (stacks[left].length <= stacks[right].length) left else right
                val target = stacks[to]
                if (source.length - target.length >= 2 &&
                    (target.isEmpty() || target[0] == source.last())
                ) {
                    target.append(source.last())
                    source.deleteCharAt(source.lastIndex)
                    changed = true
                }
            }
        }
        return round.copy(
            conveyor = road,
            pile = if (changed) SandPile(stacks.map(StringBuilder::toString)) else round.pile,
            clock = round.clock + 1,
            idleTicks = if (changed) 0 else round.idleTicks + 1,
            delivered = delivered,
        )
    }
}
