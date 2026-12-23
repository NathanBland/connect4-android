package io.github.nathanbland.passandplay.gomoku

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

class GomokuStateTest {
    private fun at(row: Int, column: Int) = row * 15 + column

    private fun play(moves: List<Int>, first: Player = ONE) = moves.fold(GomokuState(first)) { state, move ->
        requireNotNull(state.play(move)) { "illegal move $move" }
    }

    /** Interleaves two sets of points into a game, the first mover's stones first. */
    private fun interleave(first: List<Int>, second: List<Int>): List<Int> =
        first.indices.flatMap { listOfNotNull(first[it], second.getOrNull(it)) }

    /** Plays [mine] with harmless replies far away along the bottom rows. */
    private fun solo(vararg mine: Int) =
        play(interleave(mine.toList(), List(mine.size - 1) { at(14 - it / 7 * 2, it % 7 * 2) }))

    @Test fun `turns alternate from whoever starts`() {
        val state = GomokuState(TWO)
        assertEquals(TWO, state.turn)
        val next = state.play(0)!!
        assertEquals(ONE, next.turn)
        assertEquals(TWO, next[0])
        assertEquals(0, next.lastMove)
        assertNull(next[1])
    }

    @Test fun `occupied and out of range points are illegal`() {
        val state = play(listOf(at(7, 7)))
        for (move in listOf(at(7, 7), -1, -15, 225, 1000, Int.MIN_VALUE, Int.MAX_VALUE)) {
            assertNull("$move", state.play(move))
        }
    }

    @Test fun `five wins in each direction`() {
        val lines = listOf(
            (0..4).map { at(0, it) },
            (10..14).map { at(it, 14) },
            (0..4).map { at(it, it) },
            (0..4).map { at(it, 14 - it) },
        )
        for (line in lines) {
            val state = solo(*line.toIntArray())
            assertEquals(Outcome.Win(ONE), state.outcome)
            assertEquals(listOf(line), state.winningLines)
        }
    }

    @Test fun `four is not enough`() {
        assertEquals(Outcome.InProgress, solo(0, 1, 2, 3).outcome)
    }

    @Test fun `lines do not wrap around the edge`() {
        assertEquals(Outcome.InProgress, solo(at(0, 12), at(0, 13), at(0, 14), at(1, 0), at(1, 1)).outcome)
    }

    @Test fun `an overline wins and is swept whole`() {
        val state = solo(0, 1, 2, 4, 5, 3)
        assertEquals(Outcome.Win(ONE), state.outcome)
        assertEquals(listOf(listOf(0, 1, 2, 3, 4, 5)), state.winningLines)
    }

    @Test fun `one stone can finish two lines`() {
        val across = (0..3).map { at(0, it) }
        val down = (1..4).map { at(it, 4) }
        val state = solo(*(across + down + at(0, 4)).toIntArray())
        assertEquals(2, state.winningLines.size)
    }

    @Test fun `the second player can win`() {
        val state = play(interleave(listOf(100, 102, 104, 106, 108), (0..4).toList()), ONE)
        assertEquals(Outcome.Win(TWO), state.outcome)
    }

    @Test fun `nothing is legal after a win`() {
        val state = solo(0, 1, 2, 3, 4)
        for (move in -1..225) assertNull(state.play(move))
    }

    /** Colors in pairs across and alternating down, so no run exceeds two: 113 black, 112 white. */
    private fun isBlack(point: Int) = (point % 15 / 2 + point / 15) % 2 == 0

    @Test fun `a full board with no five is a draw`() {
        val (black, white) = (0 until 225).partition(::isBlack)
        val moves = interleave(black, white)
        assertEquals(Outcome.InProgress, play(moves.dropLast(1)).outcome)
        val state = play(moves)
        assertEquals(Outcome.Draw, state.outcome)
        assertTrue(state.winningLines.isEmpty())
        assertNull(state.play(0))
    }

    @Test fun `a five on the very last point is a win, not a draw`() {
        var (black, white) = (0 until 225).partition(::isBlack)
        val gained = listOf(at(0, 2), at(0, 3))
        val given = listOf(at(7, 2), at(11, 2))
        black = black - given.toSet() + gained
        white = white - gained.toSet() + given
        val last = at(0, 2)
        val state = play(interleave(black - last + last, white))
        assertEquals(225, state.moveCount)
        assertEquals(Outcome.Win(ONE), state.outcome)
    }

    /** Every window of five points on the board that fits in a straight line. */
    private val windows: List<List<Int>> = buildList {
        for (start in 0 until 225) {
            for (step in listOf(1, 15, 16, 14)) {
                val points = (0..4).map { start + it * step }
                val straight = points.all { it < 225 } &&
                    points.zipWithNext().all { (a, b) -> kotlin.math.abs(a % 15 - b % 15) <= 1 }
                if (straight) add(points)
            }
        }
    }

    @Test fun `random games agree with a whole board scan`() {
        assertEquals(2 * 15 * 11 + 2 * 11 * 11, windows.size)
        val random = Random(11)
        var overlines = 0
        var doubles = 0
        var secondPlayerWins = 0
        val directions = mutableSetOf<Int>()
        repeat(1_500) { game ->
            val first = Player.entries[game % 2]
            var state = GomokuState(first)
            val board = arrayOfNulls<Player>(225)
            // A small corner patch in some games makes long and crossing lines likely.
            val side = if (game % 3 == 0) 15 else 7
            while (!state.isOver) {
                val mover = state.turn
                val open = (0 until 225).filter { board[it] == null }
                val near = open.filter { it % 15 < side && it / 15 < side }
                val move = near.ifEmpty { open }.random(random)
                val illegal = (0 until 225).firstOrNull { board[it] != null }
                if (illegal != null) assertNull(state.play(illegal))
                state = state.play(move)!!
                board[move] = mover

                val won = windows.filter { window -> window.all { board[it] == mover } }
                val expected = when {
                    won.isNotEmpty() -> Outcome.Win(mover)
                    board.none { it == null } -> Outcome.Draw
                    else -> Outcome.InProgress
                }
                assertEquals(expected, state.outcome)
                assertEquals(won.flatten().toSet(), state.winningLines.flatten().toSet())
                for (point in -1..225) assertEquals(!state.isOver && point in 0..224 && board[point] == null, state.canPlay(point))
            }
            for (line in state.winningLines) {
                directions += line[1] - line[0]
                if (line.size > 5) overlines++
            }
            if (state.winningLines.size > 1) doubles++
            if (state.outcome == Outcome.Win(first.other)) secondPlayerWins++
        }
        assertEquals(setOf(1, 14, 15, 16), directions)
        assertTrue("$overlines $doubles $secondPlayerWins", overlines > 0 && doubles > 0 && secondPlayerWins > 0)
    }
}
