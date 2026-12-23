package io.github.nathanbland.passandplay.ultimate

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

class UltimateStateTest {
    private fun move(board: Int, cell: Int) = board * 9 + cell

    private fun play(vararg moves: Int) = moves.fold(UltimateState(ONE)) { state, move ->
        requireNotNull(state.play(move)) { "illegal move $move" }
    }

    /** O wins board 0 with its middle row. */
    private val oTakesBoardZero =
        intArrayOf(move(0, 0), move(0, 4), move(4, 0), move(0, 8), move(8, 0), move(0, 3), move(3, 0), move(0, 5))

    @Test fun `the first move can go anywhere`() {
        val state = UltimateState(TWO)
        assertEquals(TWO, state.turn)
        assertNull(state.target)
        assertTrue((0 until 81).all(state::canPlay))
    }

    @Test fun `the cell played picks the next board`() {
        val state = play(move(0, 5))
        assertEquals(5, state.target)
        assertEquals(TWO, state.turn)
        for (move in 0 until 81) assertEquals("$move", move / 9 == 5, state.canPlay(move))
    }

    @Test fun `occupied and out of range moves are illegal`() {
        val state = play(move(4, 4))
        for (move in listOf(move(4, 4), -1, -9, 81, 90, Int.MIN_VALUE, Int.MAX_VALUE)) {
            assertNull("$move", state.play(move))
        }
    }

    @Test fun `a won board takes no more moves and sends the player anywhere`() {
        val state = play(*oTakesBoardZero)
        assertEquals(TWO, state.winner(0))
        assertTrue(state.isClosed(0))
        assertTrue((0 until 9).none { state.canPlay(move(0, it)) })
        // Move 8 pointed at board 5.
        assertEquals(5, state.target)
        val sent = state.play(move(5, 0))!!
        assertNull(sent.target)
        assertFalse(sent.canPlay(move(0, 1)))
        assertTrue(sent.canPlay(move(2, 2)))
        assertNull(sent.play(move(0, 1)))
    }

    @Test fun `the move that wins a board can also send the opponent back to it`() {
        // X completes a line in board 4 by playing its cell 4, which points at board 4 itself.
        val state = play(
            move(4, 0), move(0, 4), move(4, 8), move(8, 4), move(4, 4),
        )
        assertEquals(ONE, state.winner(4))
        assertNull(state.target)
        assertFalse(state.isPlayable(4))
        assertTrue(state.isPlayable(0))
    }

    @Test fun `marks in a board that was not sent to stay illegal`() {
        val state = play(move(0, 0), move(0, 4), move(4, 0))
        assertEquals(0, state.target)
        assertNull(state.play(move(1, 1)))
    }

    /** Seeded search for a finished game with the property wanted. */
    private fun findGame(wanted: (UltimateState) -> Boolean): Pair<UltimateState, List<Int>> {
        val random = Random(3)
        repeat(20_000) {
            var state = UltimateState(ONE)
            val moves = mutableListOf<Int>()
            while (!state.isOver) {
                moves += (0 until 81).filter(state::canPlay).random(random)
                state = state.play(moves.last())!!
            }
            if (wanted(state)) return state to moves
        }
        error("no such game")
    }

    @Test fun `no line when every board is finished is a draw, however many each won`() {
        val (state, _) = findGame { game ->
            game.outcome == Outcome.Draw &&
                (0 until 9).count { game.winner(it) == ONE } != (0 until 9).count { game.winner(it) == TWO }
        }
        assertTrue((0 until 9).all(state::isClosed))
        assertTrue(state.winningLines.isEmpty())
    }

    @Test fun `nothing is legal after the game ends`() {
        val (state, _) = findGame { game -> game.outcome is Outcome.Win && (0 until 9).any { !game.isClosed(it) } }
        for (move in -1..81) assertNull(state.play(move))
        assertTrue((0 until 9).none(state::isPlayable))
    }

    /** Works out the whole position from the list of moves alone, using a 9 by 9 grid. */
    private class Referee {
        private val grid = Array(9) { arrayOfNulls<Player>(9) }
        val owners = arrayOfNulls<Player>(9)

        private fun square(move: Int): Pair<Int, Int> {
            val board = move / 9
            val cell = move % 9
            return board / 3 * 3 + cell / 3 to board % 3 * 3 + cell % 3
        }

        private fun threeInARow(at: (row: Int, column: Int) -> Player?, player: Player): Boolean =
            (0..2).any { i -> (0..2).all { at(i, it) == player } || (0..2).all { at(it, i) == player } } ||
                (0..2).all { at(it, it) == player } || (0..2).all { at(it, 2 - it) == player }

        fun filled(move: Int): Player? = square(move).let { (r, c) -> grid[r][c] }

        fun full(board: Int) = (0 until 9).all { filled(board * 9 + it) != null }

        fun done(board: Int) = owners[board] != null || full(board)

        fun mark(move: Int, player: Player) {
            val (r, c) = square(move)
            grid[r][c] = player
            val top = r / 3 * 3
            val left = c / 3 * 3
            if (threeInARow({ row, column -> grid[top + row][left + column] }, player)) owners[move / 9] = player
        }

        fun wins(player: Player) = threeInARow({ r, c -> owners[r * 3 + c] }, player)
    }

    @Test fun `random games agree with an independent referee`() {
        val random = Random(5)
        var freeChoices = 0
        var selfSends = 0
        var fullBoards = 0
        var wonOnLastSquare = 0
        var draws = 0
        var doubles = 0
        val wins = IntArray(2)
        repeat(3_000) { game ->
            val first = Player.entries[game % 2]
            var state = UltimateState(first)
            val referee = Referee()
            var previous: Int? = null
            var mover = first
            while (!state.isOver) {
                val sent = previous?.let { it % 9 }?.takeUnless(referee::done)
                if (previous != null && sent == null) freeChoices++
                val legal = (0 until 81).filter {
                    referee.filled(it) == null && !referee.done(it / 9) && (sent == null || sent == it / 9)
                }
                assertEquals(sent, state.target)
                assertEquals(mover, state.turn)
                for (move in -1..81) assertEquals(move in legal, state.canPlay(move))
                val illegal = (0 until 81).firstOrNull { it !in legal }
                if (illegal != null) assertNull(state.play(illegal))

                val move = legal.random(random)
                state = state.play(move)!!
                referee.mark(move, mover)

                val board = move / 9
                if (referee.done(board) && move % 9 == board) selfSends++
                if (referee.full(board)) if (referee.owners[board] != null) wonOnLastSquare++ else fullBoards++
                for (i in 0 until 9) {
                    assertEquals(referee.owners[i], state.winner(i))
                    assertEquals(referee.done(i), state.isClosed(i))
                }
                val expected = when {
                    referee.wins(mover) -> Outcome.Win(mover)
                    (0 until 9).all(referee::done) -> Outcome.Draw
                    else -> Outcome.InProgress
                }
                assertEquals(expected, state.outcome)
                assertEquals(expected is Outcome.Win, state.winningLines.isNotEmpty())
                assertTrue(state.winningLines.all { line -> line.all { referee.owners[it] == mover } })
                previous = move
                mover = mover.other
            }
            val winner = (state.outcome as? Outcome.Win)?.player
            if (winner == null) draws++ else wins[winner.ordinal]++
            if (state.winningLines.size > 1) doubles++
        }
        val reached = listOf(freeChoices, selfSends, fullBoards, wonOnLastSquare, draws, doubles, wins[0], wins[1])
        assertTrue("$reached", reached.all { it > 0 })
    }
}
