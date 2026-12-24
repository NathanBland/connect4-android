package io.github.nathanbland.passandplay.alike

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player.ONE
import io.github.nathanbland.passandplay.Player.TWO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AlikeStateTest {
    private val start = AlikeState(ONE)

    private fun AlikeState.after(vararg moves: Int) = moves.fold(this) { state, move ->
        requireNotNull(state.play(move)) { "illegal move $move" }
    }

    /** Gives each piece in turn and puts it on its cell. */
    private fun played(vararg pieceAndCell: Pair<Int, Int>) =
        pieceAndCell.fold(start) { state, (piece, cell) -> state.after(give(piece), place(cell)) }

    @Test fun `a turn is placing the piece given, then choosing one back`() {
        assertEquals(ONE, start.turn)
        assertNull(start.hand)
        assertNull("nothing to place yet", start.play(place(0)))
        val given = start.after(give(5))
        assertEquals(TWO, given.turn)
        assertEquals(5, given.hand)
        assertNull("must place before choosing", given.play(give(6)))
        val placed = given.after(place(3))
        assertEquals(TWO, placed.turn)
        assertEquals(5, placed.board[3])
        assertNull(placed.hand)
        assertNull("piece already used", placed.play(give(5)))
        assertNull("cell taken", placed.after(give(6)).play(place(3)))
        assertEquals(ONE, placed.after(give(6)).turn)
    }

    @Test fun `moves out of range are illegal`() {
        for (move in listOf(-1, 32, 100, Int.MIN_VALUE, Int.MAX_VALUE)) {
            assertNull(start.play(move))
            assertNull(start.after(give(0)).play(move))
        }
    }

    @Test fun `every kind of every trait wins`() {
        for (trait in Trait.entries) for (set in listOf(false, true)) {
            // Four pieces alike in only this way: the other three traits each take both kinds.
            val others = listOf(0b000, 0b011, 0b101, 0b110)
            val rest = Trait.entries - trait
            val pieces = others.map { bits ->
                var piece = if (set) 1 shl trait.ordinal else 0
                rest.forEachIndexed { i, other -> if (bits and (1 shl i) != 0) piece = piece or (1 shl other.ordinal) }
                piece
            }
            assertEquals(listOf(Quality(trait, set)), shared(pieces))
            val state = played(*pieces.mapIndexed { i, piece -> piece to i }.toTypedArray())
            assertTrue("$trait $set", state.outcome is Outcome.Win)
            assertEquals(listOf(listOf(0, 1, 2, 3)), state.winningLines)
        }
    }

    @Test fun `every row, column and diagonal wins for whoever places the fourth`() {
        assertEquals(10, LINES.size)
        for (line in LINES) {
            val three = played(0 to line[0], 1 to line[1], 2 to line[2])
            assertEquals(Outcome.InProgress, three.outcome)
            val given = three.after(give(3))
            val won = given.after(place(line[3]))
            assertEquals(Outcome.Win(given.turn), won.outcome)
            assertEquals(listOf(line), won.winningLines)
            for (move in 0 until 32) assertNull(won.play(move))
        }
    }

    @Test fun `four with nothing in common do not win`() {
        val state = played(0b0000 to 0, 0b1111 to 1, 0b0001 to 2, 0b1110 to 3)
        assertEquals(Outcome.InProgress, state.outcome)
    }

    @Test fun `one piece can complete two lines`() {
        val state = played(0 to 1, 1 to 2, 2 to 3, 4 to 4, 8 to 8, 6 to 12, 10 to 0)
        assertEquals(2, state.winningLines.size)
    }

    /** A full board with no winner, found by trying pieces cell by cell. */
    private fun drawn(state: AlikeState, cell: Int): AlikeState? {
        if (cell == CELLS) return state
        for (piece in 0 until PIECES) {
            val next = state.play(give(piece))?.play(place(cell)) ?: continue
            if (next.outcome is Outcome.Win) continue
            return drawn(next, cell + 1) ?: continue
        }
        return null
    }

    @Test fun `a full board with no line is a draw`() {
        val state = drawn(start, 0)
        assertNotNull(state)
        assertEquals(Outcome.Draw, state!!.outcome)
        assertTrue(state.winningLines.isEmpty())
        for (move in 0 until 32) assertNull(state.play(move))
    }

    @Test fun `random games agree with a separate check of the rules`() {
        var draws = 0
        val wins = intArrayOf(0, 0)
        repeat(20_000) { seed ->
            val random = Random(seed)
            var state = AlikeState(if (seed % 2 == 0) ONE else TWO)
            val grid = Array(SIZE) { arrayOfNulls<Int>(SIZE) }
            var hand: Int? = null
            var turn = state.first
            val left = (0 until PIECES).toMutableList()
            while (state.outcome == Outcome.InProgress) {
                val empty = (0 until CELLS).filter { grid[it / SIZE][it % SIZE] == null }
                val legal = if (hand == null) left.map(::give) else empty.map(::place)
                assertEquals(legal, (0 until 32).filter { state.play(it) != null })
                assertEquals(turn, state.turn)
                assertEquals(hand, state.hand)
                val move = legal.random(random)
                state = state.play(move)!!
                if (hand == null) {
                    hand = move
                    left.remove(move)
                    turn = turn.other
                } else {
                    val cell = move - PIECES
                    grid[cell / SIZE][cell % SIZE] = hand
                    hand = null
                    val expected = when {
                        anyLine(grid) -> Outcome.Win(turn)
                        empty.size == 1 -> Outcome.Draw
                        else -> Outcome.InProgress
                    }
                    assertEquals("seed $seed", expected, state.outcome)
                }
            }
            when (val outcome = state.outcome) {
                is Outcome.Win -> wins[outcome.player.ordinal]++
                else -> draws++
            }
        }
        assertTrue("$draws ${wins.toList()}", draws > 0 && wins.all { it > 0 })
    }

    private fun anyLine(grid: Array<Array<Int?>>): Boolean {
        val lines = mutableListOf<List<Int?>>()
        for (i in 0 until SIZE) {
            lines += grid[i].toList()
            lines += grid.map { it[i] }
        }
        lines += List(SIZE) { grid[it][it] }
        lines += List(SIZE) { grid[it][SIZE - 1 - it] }
        return lines.any { line ->
            if (line.any { it == null }) return@any false
            (0..3).any { bit -> line.map { it!! shr bit and 1 }.toSet().size == 1 }
        }
    }
}
