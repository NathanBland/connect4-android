package io.github.nathanbland.passandplay.walls

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Player.ONE
import io.github.nathanbland.passandplay.Player.TWO
import io.github.nathanbland.passandplay.isOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WallsStateTest {
    private fun at(row: Int, column: Int) = row * 9 + column
    private fun h(row: Int, column: Int) = Wall(true, row, column).move
    private fun v(row: Int, column: Int) = Wall(false, row, column).move

    private fun WallsState.then(vararg moves: Int) = moves.fold(this) { state, move ->
        requireNotNull(state.play(move)) { "illegal move $move" }
    }

    private fun play(vararg moves: Int) = WallsState(ONE).then(*moves)

    /** Both pawns walk up column 4 until they are neighbors at rows 4 and 3, player two to move. */
    private fun faceToFace() = play(at(7, 4), at(1, 4), at(6, 4), at(2, 4), at(5, 4), at(3, 4), at(4, 4))

    @Test fun `a new game has each pawn in the middle of its own side and ten walls each`() {
        val state = WallsState(TWO)
        assertEquals(TWO, state.turn)
        assertEquals(at(8, 4), state.pawn(ONE))
        assertEquals(at(0, 4), state.pawn(TWO))
        assertEquals(10, state.wallsLeft(ONE))
        assertEquals(10, state.wallsLeft(TWO))
        assertEquals(setOf(at(1, 4), at(0, 3), at(0, 5)), state.steps)
        assertEquals(Outcome.InProgress, state.outcome)
        assertNull(state.last)
    }

    @Test fun `move numbers round trip and out of range ones are illegal`() {
        for (move in 81 until MOVES) assertEquals(move, Wall.of(move).move)
        val state = WallsState(ONE)
        for (move in listOf(-1, MOVES, Int.MAX_VALUE, Int.MIN_VALUE, at(8, 4), at(6, 4), at(7, 3))) {
            assertNull(state.play(move))
        }
    }

    @Test fun `a wall costs one of the mover's walls and blocks a step`() {
        // Under (7, 3) and (7, 4), so player one can't go up from the start.
        val state = WallsState(TWO).then(h(7, 3))
        assertEquals(9, state.wallsLeft(TWO))
        assertEquals(10, state.wallsLeft(ONE))
        assertEquals(setOf(at(8, 3), at(8, 5)), state.steps)
    }

    @Test fun `walls can't overlap or cross but can meet end to end`() {
        val state = play(h(3, 3))
        assertEquals(WallProblem.Overlaps, state.problem(Wall(true, 3, 3)))
        assertEquals(WallProblem.Overlaps, state.problem(Wall(true, 3, 2)))
        assertEquals(WallProblem.Overlaps, state.problem(Wall(true, 3, 4)))
        assertEquals(WallProblem.Crosses, state.problem(Wall(false, 3, 3)))
        assertNull(state.problem(Wall(true, 3, 1)))
        assertNull(state.problem(Wall(true, 3, 5)))
        assertNull(state.problem(Wall(false, 3, 2)))
        assertNull(state.problem(Wall(false, 2, 3)))
        assertNull(state.play(v(3, 3)))
    }

    @Test fun `a wall may not take away a player's last path`() {
        // Walls under columns 0 to 7 leave only the last column open between rows 3 and 4.
        var state = play(h(3, 0), h(3, 2), h(3, 4), h(3, 6))
        assertNull(state.problem(Wall(true, 5, 0)))
        // A wall beside column 7 then a lid on the gap's approach seals it.
        state = state.then(v(3, 7))
        val sealing = (0 until 8).flatMap { r -> (0 until 8).flatMap { c -> listOf(Wall(true, r, c), Wall(false, r, c)) } }
            .filter { state.problem(it) is WallProblem.CutsOff }
        assertTrue(Wall(true, 4, 7) in sealing)
        for (wall in sealing) assertNull(state.play(wall.move))
    }

    @Test fun `no more walls after the tenth`() {
        var state = WallsState(ONE)
        val walls = listOf(1, 3, 5).flatMap { r -> listOf(0, 2, 4, 6).map { c -> h(r, c) } }
        var i = 0
        while (state.wallsLeft(ONE) > 0) {
            // Player two just paces the top row.
            state = state.then(walls[i++], if (i % 2 == 1) at(0, 3) else at(0, 4))
        }
        assertEquals(WallProblem.NoneLeft, state.problem(Wall(false, 7, 7)))
        assertNull(state.play(v(7, 7)))
    }

    @Test fun `facing pawns jump straight over`() {
        val state = faceToFace()
        assertEquals(TWO, state.turn)
        assertEquals(setOf(at(2, 4), at(5, 4), at(3, 3), at(3, 5)), state.steps)
    }

    @Test fun `a wall behind the other pawn turns the jump into a step to either side`() {
        // Player two puts a wall behind their own pawn, above row 3.
        val state = faceToFace().then(h(2, 4))
        assertEquals(setOf(at(5, 4), at(4, 3), at(4, 5), at(3, 3), at(3, 5)), state.steps)
        // A wall beside the two pawns takes away that side.
        val walled = faceToFace().then(h(2, 4), h(7, 0), v(3, 4))
        assertEquals(setOf(at(5, 4), at(4, 3), at(3, 3)), walled.steps)
    }

    @Test fun `a wall between the pawns stops any jump`() {
        val state = faceToFace().then(h(3, 4))
        assertEquals(setOf(at(5, 4), at(4, 3), at(4, 5)), state.steps)
    }

    @Test fun `the edge behind the other pawn allows a side step, which can win`() {
        // Player two waits at the top while player one walks up to them.
        val state = play(
            at(7, 4), at(0, 3), at(6, 4), at(0, 2), at(5, 4), at(0, 3), at(4, 4), at(0, 2),
            at(3, 4), at(0, 3), at(2, 4), at(0, 4), at(1, 4), h(6, 0),
        )
        assertEquals(ONE, state.turn)
        assertTrue(at(0, 3) in state.steps && at(0, 5) in state.steps)
        assertEquals(Outcome.Win(ONE), state.then(at(0, 5)).outcome)
    }

    @Test fun `reaching the far side wins and ends the game`() {
        var state = play(at(7, 4), at(0, 3), at(6, 4), at(0, 2), at(5, 4), at(0, 3), at(4, 4), at(0, 2))
        state = state.then(at(3, 4), at(0, 3), at(2, 4), at(0, 2), at(1, 4), at(0, 3), at(0, 4))
        assertEquals(Outcome.Win(ONE), state.outcome)
        assertTrue(state.steps.isEmpty())
        for (move in 0 until MOVES) assertNull(state.play(move))
    }

    @Test fun `the third time round is a draw, and a wall starts the count again`() {
        val round = intArrayOf(at(8, 3), at(0, 3), at(8, 4), at(0, 4))
        val twice = play(*round)
        assertEquals(2, twice.repeats)
        assertEquals(Outcome.InProgress, twice.outcome)
        assertEquals(Outcome.Draw, twice.then(*round).outcome)
        assertEquals(1, twice.then(h(3, 3)).repeats)
    }

    /**
     * Plays random games beside a second reading of the rules: walls are the pairs of neighboring
     * squares they separate, and every legal move is worked out from scratch.
     */
    @Test fun `random games match a model made of blocked edges`() {
        data class Spot(val row: Int, val column: Int)
        fun inside(s: Spot) = s.row in 0..8 && s.column in 0..8
        fun edges(move: Int): List<Set<Spot>> {
            val wall = Wall.of(move)
            return (0..1).map { i ->
                if (wall.horizontal) {
                    setOf(Spot(wall.row, wall.column + i), Spot(wall.row + 1, wall.column + i))
                } else {
                    setOf(Spot(wall.row + i, wall.column), Spot(wall.row + i, wall.column + 1))
                }
            }
        }
        val ways = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
        fun open(cut: Set<Set<Spot>>, a: Spot, b: Spot) = inside(b) && setOf(a, b) !in cut
        fun path(cut: Set<Set<Spot>>, from: Spot, row: Int): Boolean {
            var area = setOf(from)
            while (true) {
                val wider = area + area.flatMap { a ->
                    ways.map { Spot(a.row + it.first, a.column + it.second) }.filter { open(cut, a, it) }
                }
                if (wider.any { it.row == row }) return true
                if (wider.size == area.size) return false
                area = wider
            }
        }

        val random = Random(5)
        val outcomes = mutableMapOf<Outcome, Int>()
        var jumps = 0
        var diagonals = 0
        var trapped = 0
        var spent = 0
        repeat(400) { game ->
            val first = Player.entries[game % 2]
            var state = WallsState(first)
            var mover = first
            val pawns = mutableMapOf(ONE to Spot(8, 4), TWO to Spot(0, 4))
            val walls = mutableListOf<Int>()
            val left = mutableMapOf(ONE to 10, TWO to 10)
            val cut = mutableSetOf<Set<Spot>>()
            val times = mutableMapOf<Any, Int>(Pair(pawns.toMap(), mover) to 1)
            var expected: Outcome = Outcome.InProgress
            // Some games are mostly walls, others mostly shuffling.
            val wallChance = listOf(0.05, 0.3, 0.7)[game % 3]
            val eager = game % 4 != 0
            while (expected == Outcome.InProgress) {
                val from = pawns.getValue(mover)
                val other = pawns.getValue(mover.other)
                val steps = buildSet {
                    for ((r, c) in ways) {
                        val to = Spot(from.row + r, from.column + c)
                        if (!open(cut, from, to)) continue
                        if (to != other) {
                            add(to)
                            continue
                        }
                        val behind = Spot(other.row + r, other.column + c)
                        if (open(cut, other, behind)) {
                            add(behind)
                        } else {
                            ways.filter { it.first * r + it.second * c == 0 }
                                .map { Spot(other.row + it.first, other.column + it.second) }
                                .filter { open(cut, other, it) }.forEach { add(it) }
                        }
                    }
                }
                assertTrue("a pawn always has a step", steps.isNotEmpty())
                assertEquals(steps.map { it.row * 9 + it.column }.toSet(), state.steps)

                // Checking every wall is slow, so only now and then.
                val sample = if (random.nextInt(10) == 0) (81 until MOVES).toList() else List(6) { random.nextInt(81, MOVES) }
                val fitting = sample.filter { move ->
                    val wall = Wall.of(move)
                    val clash = walls.map(Wall::of).any {
                        (it.row == wall.row && it.column == wall.column) ||
                            edges(it.move).any { e -> e in edges(move) }
                    }
                    val legal = left.getValue(mover) > 0 && !clash && Player.entries.all {
                        path(cut + edges(move), pawns.getValue(it), if (it == ONE) 0 else 8)
                    }
                    assertEquals("wall $wall after $walls", legal, state.play(move) != null)
                    if (!clash && !legal && left.getValue(mover) > 0) trapped++
                    legal
                }

                val move = if (fitting.isNotEmpty() && random.nextDouble() < wallChance) {
                    fitting.random(random)
                } else {
                    val goal = if (mover == ONE) 0 else 8
                    val spot = if (eager && random.nextBoolean()) {
                        steps.minBy { kotlin.math.abs(it.row - goal) }
                    } else {
                        steps.random(random)
                    }
                    if (kotlin.math.abs(spot.row - from.row) + kotlin.math.abs(spot.column - from.column) > 1) {
                        if (spot.row != from.row && spot.column != from.column) diagonals++ else jumps++
                    }
                    spot.row * 9 + spot.column
                }
                state = requireNotNull(state.play(move))
                if (move < 81) {
                    pawns[mover] = Spot(move / 9, move % 9)
                } else {
                    walls += move
                    cut += edges(move)
                    left[mover] = left.getValue(mover) - 1
                    if (left.getValue(mover) == 0) spent++
                    times.clear()
                }
                val winner = Player.entries.firstOrNull { pawns.getValue(it).row == if (it == ONE) 0 else 8 }
                mover = mover.other
                val key = Pair(pawns.toMap(), mover)
                times[key] = (times[key] ?: 0) + 1
                expected = when {
                    winner != null -> Outcome.Win(winner)
                    times.getValue(key) == 3 -> Outcome.Draw
                    else -> Outcome.InProgress
                }
                assertEquals(expected, state.outcome)
                assertEquals(left.getValue(ONE), state.wallsLeft(ONE))
                assertEquals(left.getValue(TWO), state.wallsLeft(TWO))
                if (!state.isOver) assertEquals(mover, state.turn)
            }
            outcomes.merge(expected, 1, Int::plus)
        }
        assertEquals("$outcomes", 3, outcomes.size)
        assertTrue("$jumps $diagonals $trapped $spent", jumps > 0 && diagonals > 0 && trapped > 0 && spent > 0)
    }

    @Test fun `a finger snaps to the nearest corner between squares`() {
        assertEquals(0 to 0, nearestSpot(0f, 0f))
        assertEquals(7 to 7, nearestSpot(9f, 9f))
        assertEquals(2 to 4, nearestSpot(5.4f, 2.6f))
    }
}
