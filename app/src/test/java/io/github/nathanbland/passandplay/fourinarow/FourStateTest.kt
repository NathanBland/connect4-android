package io.github.nathanbland.passandplay.fourinarow

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Player.ONE as RED
import io.github.nathanbland.passandplay.Player.TWO as YELLOW
import io.github.nathanbland.passandplay.isOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FourStateTest {
    private fun play(vararg columns: Int, first: Player = RED): FourState =
        columns.fold(FourState(first)) { game, column ->
            assertFalse("game ended early at ${game.moves}", game.isOver)
            requireNotNull(game.play(column)) { "illegal move $column after ${game.moves}" }
        }

    private fun FourState.win() = outcome as Outcome.Win

    /** Independent brute-force list of every winning line: 24 + 21 + 12 + 12 = 69. */
    private val allLines: List<List<Cell>> = buildList {
        for (c in 0 until COLUMNS) for (r in 0 until ROWS) {
            for ((dc, dr) in listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)) {
                val line = List(4) { Cell(c + it * dc, r + it * dr) }
                if (line.all { it.column in 0 until COLUMNS && it.row in 0 until ROWS }) add(line)
            }
        }
    }

    @Test fun `new game is empty and red starts`() {
        val game = FourState(RED)
        assertEquals(RED, game.turn)
        assertEquals(Outcome.InProgress, game.outcome)
        for (c in 0 until COLUMNS) assertTrue(game.column(c).isEmpty())
    }

    @Test fun `players alternate and discs stack from the bottom`() {
        val game = play(3, 3, 3)
        assertEquals(listOf(RED, YELLOW, RED), game.column(3))
        assertEquals(listOf(Cell(3, 0), Cell(3, 1), Cell(3, 2)), game.discs.map { it.cell })
        assertEquals(YELLOW, game.turn)
    }

    @Test fun `yellow can start`() {
        assertEquals(YELLOW, play(0, first = YELLOW)[Cell(0, 0)])
    }

    @Test fun `full column is rejected and keeps the turn`() {
        val game = play(0, 0, 0, 0, 0, 0)
        assertNull(game.play(0))
        assertEquals(RED, game.turn)
        assertEquals(6, game.moves.size)
        assertNotNull(game.play(1))
    }

    @Test fun `column out of range is rejected`() {
        for (column in listOf(-1, COLUMNS, Int.MIN_VALUE, Int.MAX_VALUE)) assertNull(FourState(RED).play(column))
    }

    @Test fun `no move is accepted after a win`() {
        val game = play(0, 1, 0, 1, 0, 1, 0)
        assertEquals(RED, game.win().player)
        for (c in 0 until COLUMNS) assertNull(game.play(c))
    }

    @Test fun `second player can win`() {
        assertEquals(YELLOW, play(0, 1, 0, 1, 0, 1, 6, 1).win().player)
    }

    @Test fun `three in a row is not a win`() {
        assertEquals(Outcome.InProgress, play(0, 0, 1, 1, 2, 2).outcome)
    }

    @Test fun `line completed from the middle counts`() {
        assertEquals(listOf((0..3).map { Cell(it, 0) }), play(0, 0, 1, 1, 3, 3, 2).winningLines)
    }

    @Test fun `seven in a row is one line of seven`() {
        val game = play(0, 0, 1, 1, 2, 2, 4, 4, 5, 5, 6, 6, 3)
        assertEquals(listOf((0..6).map { Cell(it, 0) }), game.winningLines)
    }

    @Test fun `there are 69 winning lines`() = assertEquals(69, allLines.size)

    /**
     * Plays random legal games and checks every position against the brute-force list. Also proves
     * the sample reached every case: all 69 lines for both players, double lines, more than four in
     * a row, draws, and wins with the very last disc.
     */
    @Test fun `random games agree with brute force`() {
        val random = Random(4)
        val linesSeen = Player.entries.associateWith { mutableSetOf<List<Cell>>() }
        var draws = 0
        var doubles = 0
        var longLines = 0
        var lastDiscWins = 0
        repeat(20_000) {
            var game = FourState(if (it % 2 == 0) RED else YELLOW)
            while (!game.isOver) {
                val legal = (0 until COLUMNS).filter(game::canDrop)
                // Mostly avoid ending the game, so that long games are sampled too.
                val quiet = legal.filterNot { c -> game.play(c)!!.outcome is Outcome.Win }
                val pick = if (quiet.isNotEmpty() && random.nextInt(20) != 0) quiet else legal
                val mover = game.turn
                game = game.play(pick.random(random))!!

                val complete = allLines.filter { line -> line.all { c -> game[c] == mover } }
                when (val outcome = game.outcome) {
                    is Outcome.Win -> {
                        assertEquals(mover, outcome.player)
                        assertEquals(complete.flatten().toSet(), game.winningLines.flatten().toSet())
                        linesSeen.getValue(mover) += complete
                        if (game.winningLines.size > 1) doubles++
                        if (game.winningLines.any { line -> line.size > 4 }) longLines++
                        if (game.moves.size == 42) lastDiscWins++
                    }
                    Outcome.Draw -> {
                        assertTrue(complete.isEmpty())
                        assertEquals(42, game.moves.size)
                        draws++
                    }
                    Outcome.InProgress -> assertTrue(complete.isEmpty() && game.moves.size < 42)
                }
            }
            assertTrue((0 until COLUMNS).none(game::canDrop))
        }
        for (player in Player.entries) assertEquals(69, linesSeen.getValue(player).size)
        assertTrue("draws $draws", draws > 0)
        assertTrue("doubles $doubles", doubles > 0)
        assertTrue("long lines $longLines", longLines > 0)
        assertTrue("last-disc wins $lastDiscWins", lastDiscWins > 0)
        println("draws=$draws doubles=$doubles long=$longLines lastDiscWins=$lastDiscWins")
    }
}
