package io.github.nathanbland.passandplay.fourinarow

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

class PopOutStateTest {
    private fun pop(column: Int) = COLUMNS + column

    private fun play(vararg moves: Int) = moves.fold(PopOutState(ONE)) { state, move ->
        requireNotNull(state.play(move)) { "illegal move $move" }
    }

    @Test fun `only your own bottom disc can be popped`() {
        val state = play(0, 1)
        assertTrue(state.canPop(0))
        assertNull(state.play(pop(1)))
        assertNull(state.play(pop(2)))
        assertNull(state.play(14))
        assertNull(state.play(-1))
    }

    @Test fun `a pop lowers the column and passes the turn`() {
        val state = play(0, 0, 0, 1, pop(0))
        assertEquals(listOf(TWO, ONE), state.column(0))
        assertEquals(TWO, state.turn)
        assertEquals(0, state.popped?.disc?.id)
        // The remaining discs keep their identity, so the board can animate them.
        assertEquals(listOf(1, 2), state.discs.filter { it.cell.column == 0 }.map { it.disc.id })
        assertNull(state.play(2)!!.popped)
    }

    @Test fun `popping makes room in a full column`() {
        val full = play(0, 0, 0, 0, 0, 0)
        assertNull(full.play(0))
        assertEquals(5, full.play(pop(0))!!.column(0).size)
    }

    @Test fun `dropping four in a row wins`() {
        assertEquals(Outcome.Win(ONE), play(0, 1, 0, 1, 0, 1, 0).outcome)
    }

    @Test fun `random games follow the rules`() {
        val random = Random(7)
        var popWins = 0
        var gifts = 0
        var both = 0
        var draws = 0
        repeat(6_000) {
            var state = PopOutState(ONE)
            var plies = 0
            while (!state.isOver && plies++ < 400) {
                val mover = state.turn
                val legal = (0 until 2 * COLUMNS).filter { move ->
                    if (move < COLUMNS) state.column(move).size < ROWS
                    else state.column(move - COLUMNS).firstOrNull() == mover
                }
                for (move in -1..14) assertEquals(move in legal, state.play(move) != null)
                val pops = legal.filter { it >= COLUMNS }
                val move = (if (pops.isNotEmpty() && random.nextInt(3) == 0) pops else legal).random(random)
                state = state.play(move)!!

                val winners = Player.entries.filter { hasFour(state, it) }
                val expected = if (mover in winners) mover else winners.firstOrNull()
                if (expected != null) {
                    assertEquals(Outcome.Win(expected), state.outcome)
                    assertTrue(state.winningLines.flatten().all { state.column(it.column)[it.row] == expected })
                    if (move >= COLUMNS) if (winners.size == 2) both++ else if (expected == mover) popWins++ else gifts++
                } else {
                    assertFalse(state.outcome is Outcome.Win)
                    if (state.outcome == Outcome.Draw) draws++
                }
            }
        }
        assertTrue("$popWins $gifts $both", popWins > 0 && gifts > 0 && both > 0)
        println("popWins=$popWins gifts=$gifts both=$both draws=$draws")
    }

    private fun hasFour(state: PopOutState, player: Player): Boolean =
        (0 until COLUMNS).any { c ->
            (0 until ROWS).any { r ->
                listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1).any { (dc, dr) ->
                    (0..3).all { at(state, c + it * dc, r + it * dr) == player }
                }
            }
        }

    private fun at(state: PopOutState, c: Int, r: Int) =
        if (c in 0 until COLUMNS) state.column(c).getOrNull(r) else null

    @Test fun `third repetition is a draw`() {
        // Each player drops and pops the same disc, returning to the empty board.
        val cycle = intArrayOf(0, 1, pop(0), pop(1))
        assertEquals(Outcome.InProgress, play(*cycle).outcome)
        assertEquals(Outcome.Draw, play(*cycle, *cycle).outcome)
    }
}
