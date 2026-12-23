package io.github.nathanbland.passandplay.reversi

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Player.ONE
import io.github.nathanbland.passandplay.Player.TWO
import io.github.nathanbland.passandplay.isOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ReversiStateTest {
    private fun play(vararg moves: Int, first: Player = ONE) = moves.fold(ReversiState(first)) { state, move ->
        requireNotNull(state.play(move)) { "illegal move $move" }
    }

    private fun ReversiState.legalSquares() = (0 until SQUARES).filter(::isLegal)

    private fun ReversiState.flippedSquares() = (0 until SQUARES).filter(::wasFlipped)

    // Short games, from the standard start, that reach each way of ending or skipping.
    private val blackWipesOut = intArrayOf(19, 18, 37, 29, 21, 11, 3, 20, 17)
    private val whiteWipesOut = intArrayOf(19, 18, 26, 20, 11, 2, 10, 34, 43, 51)
    private val firstPass = intArrayOf(19, 18, 44, 11, 3, 4, 9, 2)
    private val earlyEnd = intArrayOf(26, 34, 43, 18, 25, 42, 41, 29, 17, 50, 33, 32, 49, 16, 59, 57)
    private val draw = intArrayOf(
        19, 34, 45, 20, 21, 54, 42, 13, 44, 18, 33, 37, 38, 46, 30, 22, 12, 29, 17, 16, 15, 23, 63, 52, 43, 5, 9,
        49, 51, 59, 25, 7, 4, 2, 10, 32, 0, 1, 24, 11, 39, 41, 53, 47, 55, 3, 8, 62, 61, 60, 48, 26, 58, 40, 50,
        56, 31, 57, 6, 14,
    )

    @Test fun `standard start with the first player on black`() {
        for (first in Player.entries) {
            val state = ReversiState(first)
            assertEquals(first, state.turn)
            assertEquals(first, state[28]) // e4
            assertEquals(first, state[35]) // d5
            assertEquals(first.other, state[27]) // d4
            assertEquals(first.other, state[36]) // e5
            assertEquals(60, (0 until SQUARES).count { state[it] == null })
            assertEquals(listOf(19, 26, 37, 44), state.legalSquares())
            assertNull(state.last)
            assertEquals(Outcome.InProgress, state.outcome)
        }
    }

    @Test fun `illegal moves are rejected`() {
        val state = ReversiState(ONE)
        for (move in listOf(-65, -64, -1, 0, 27, 28, 18, 64, 83, 1000, Int.MIN_VALUE, Int.MAX_VALUE)) {
            assertNull("$move", state.play(move))
        }
    }

    @Test fun `a move places a disc, flips the trapped one and passes the turn`() {
        val state = play(19)
        assertEquals(ONE, state[19])
        assertEquals(ONE, state[27])
        assertEquals(listOf(27), state.flippedSquares())
        assertEquals(19, state.last)
        assertEquals(TWO, state.turn)
        assertFalse(state.passed)
        assertEquals(4, state.count(ONE))
        assertEquals(1, state.count(TWO))
    }

    @Test fun `a player with no move is skipped`() {
        val state = play(*firstPass)
        assertTrue(state.passed)
        assertEquals(TWO, state.turn)
        assertEquals(TWO, state[firstPass.last()])
        assertEquals(Outcome.InProgress, state.outcome)
        val next = state.play(state.legalSquares().first())!!
        assertFalse(next.passed)
    }

    @Test fun `wiping out a color ends the game at once`() {
        val black = play(*blackWipesOut)
        assertEquals(Outcome.Win(ONE), black.outcome)
        assertEquals(13, black.count(ONE))
        assertEquals(0, black.count(TWO))
        val white = play(*whiteWipesOut, first = TWO)
        assertEquals(Outcome.Win(ONE), white.outcome)
        assertEquals(14, white.count(ONE))
        assertEquals(0, white.count(TWO))
    }

    @Test fun `the game ends before the board is full when neither can move`() {
        val state = play(*earlyEnd)
        assertEquals(Outcome.Win(TWO), state.outcome)
        assertEquals(1, state.count(ONE))
        assertEquals(19, state.count(TWO))
        assertFalse(state.passed)
    }

    @Test fun `equal discs are a draw`() {
        val state = play(*draw)
        assertEquals(Outcome.Draw, state.outcome)
        assertEquals(32, state.count(ONE))
        assertEquals(32, state.count(TWO))
    }

    @Test fun `nothing can be played after the game`() {
        for (game in listOf(blackWipesOut, earlyEnd, draw)) {
            val state = play(*game)
            assertTrue(state.isOver)
            for (move in -1..SQUARES) assertNull(state.play(move))
        }
    }

    @Test fun `play does not change the position it was called on`() {
        val state = play(19)
        state.play(18)
        assertEquals(TWO, state.turn)
        assertNull(state[18])
        assertEquals(ONE, state[27])
    }

    @Test fun `move sequence counts match the published perft values`() {
        fun perft(state: ReversiState, depth: Int): Int =
            if (depth == 0) 1 else (0 until SQUARES).sumOf { move -> state.play(move)?.let { perft(it, depth - 1) } ?: 0 }
        val counts = (1..8).map { perft(ReversiState(ONE), it) }
        assertEquals(listOf(4, 12, 56, 244, 1396, 8200, 55092, 390216), counts)
    }

    @Test fun `random games agree with a square by square implementation`() {
        val random = Random(11)
        val reached = mutableMapOf<String, Int>()
        fun count(case: String) = reached.merge(case, 1, Int::plus)
        repeat(1_500) { game ->
            val first = Player.entries[game % 2]
            var state = ReversiState(first)
            val reference = Reference()
            while (!state.isOver) {
                val legal = reference.legal()
                assertEquals(legal, state.legalSquares())
                val move = legal.random(random)
                val mover = reference.toMove
                val flipped = reference.play(move)
                state = state.play(move)!!

                assertEquals(flipped.sorted(), state.flippedSquares())
                for (square in 0 until SQUARES) {
                    val owner = reference.board[square]?.let { if (it == 'b') first else first.other }
                    assertEquals(owner, state[square])
                }
                val over = reference.legal().isEmpty()
                assertEquals(over, state.isOver)
                if (!over) {
                    assertEquals(if (reference.toMove == 'b') first else first.other, state.turn)
                    assertEquals(reference.toMove == mover, state.passed)
                    if (state.passed) count(if (mover == 'b') "white passes" else "black passes")
                }
            }
            val black = reference.board.count { it == 'b' }
            val white = reference.board.count { it == 'w' }
            val expected = when {
                black > white -> Outcome.Win(first)
                white > black -> Outcome.Win(first.other)
                else -> Outcome.Draw
            }
            assertEquals(expected, state.outcome)
            if (black == white) count("draw")
            if (black == 0 || white == 0) count("wipeout")
            if (black + white == SQUARES) count("full") else count("early end")
        }
        assertEquals(setOf("white passes", "black passes", "draw", "wipeout", "full", "early end"), reached.keys)
    }

    /** A deliberately plain version of the rules: a list of squares, walked one at a time. */
    private class Reference {
        val board = MutableList<Char?>(SQUARES) { null }.also {
            it[27] = 'w'
            it[36] = 'w'
            it[28] = 'b'
            it[35] = 'b'
        }
        var toMove = 'b'

        private fun trapped(square: Int, color: Char): List<Int> {
            if (board[square] != null) return emptyList()
            val result = mutableListOf<Int>()
            for (down in -1..1) for (across in -1..1) {
                if (down == 0 && across == 0) continue
                val line = generateSequence(1) { it + 1 }
                    .map { square / SIZE + it * down to square % SIZE + it * across }
                    .takeWhile { (row, column) -> row in 0..7 && column in 0..7 }
                    .map { (row, column) -> row * SIZE + column }
                    .toList()
                val others = line.takeWhile { board[it] != null && board[it] != color }
                if (others.size < line.size && board[line[others.size]] == color) result += others
            }
            return result
        }

        /** Empty once the game is over, since a player with no move never gets the turn. */
        fun legal(): List<Int> = (0 until SQUARES).filter { trapped(it, toMove).isNotEmpty() }

        fun play(square: Int): List<Int> {
            val flipped = trapped(square, toMove)
            for (s in flipped + square) board[s] = toMove
            val other = if (toMove == 'b') 'w' else 'b'
            if ((0 until SQUARES).any { trapped(it, other).isNotEmpty() }) toMove = other
            return flipped
        }

    }
}
