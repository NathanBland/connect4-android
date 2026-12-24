package io.github.nathanbland.passandplay.hex

import io.github.nathanbland.passandplay.MatchStore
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

class HexStateTest {
    private fun at(row: Int, column: Int) = row * 9 + column

    private fun play(moves: List<Int>, first: Player = ONE) = moves.fold(HexState(first)) { state, move ->
        requireNotNull(state.play(move)) { "illegal move $move" }
    }

    private fun interleave(red: List<Int>, blue: List<Int>): List<Int> =
        red.indices.flatMap { listOfNotNull(red[it], blue.getOrNull(it)) }

    private val column = List(9) { at(it, 4) }
    private val row = List(9) { at(4, it) }

    @Test fun `red starts and turns alternate from whoever starts`() {
        val state = HexState(TWO)
        assertEquals(TWO, state.turn)
        assertEquals(Stone.RED, state.colorOf(TWO))
        assertEquals(Stone.BLUE, state.colorOf(ONE))
        val next = state.play(0)!!
        assertEquals(ONE, next.turn)
        assertEquals(Stone.RED, next[0])
        assertEquals(0, next.lastMove)
    }

    @Test fun `occupied and out of range cells are illegal`() {
        val state = play(listOf(at(4, 4)))
        for (move in listOf(at(4, 4), -1, 82, 1000, Int.MIN_VALUE, Int.MAX_VALUE)) assertNull("$move", state.play(move))
    }

    @Test fun `neighbors are mutual, two at sharp corners and three at wide ones`() {
        for (cell in 0 until 81) {
            for (near in HexState.neighbors(cell)) assertTrue(cell in HexState.neighbors(near))
        }
        assertEquals(setOf(1, 9), HexState.neighbors(0).toSet())
        assertEquals(2, HexState.neighbors(80).size)
        assertEquals(3, HexState.neighbors(8).size)
        assertEquals(3, HexState.neighbors(72).size)
        assertEquals(6, HexState.neighbors(40).size)
    }

    @Test fun `only the second turn can swap`() {
        assertNull(HexState(ONE).play(SWAP))
        assertTrue(play(listOf(40)).canSwap)
        assertNull(play(listOf(40, 41)).play(SWAP))
        assertNull(play(listOf(40, SWAP)).play(SWAP))
    }

    @Test fun `swapping hands over the stone and color, and the opener moves next`() {
        for (first in Player.entries) {
            val state = play(listOf(40, SWAP), first)
            assertTrue(state.swapped)
            assertEquals(Stone.RED, state.colorOf(first.other))
            assertEquals(Stone.BLUE, state.colorOf(first))
            assertEquals(first, state.turn)
            assertEquals(Stone.RED, state[40])
            val next = state.play(41)!!
            assertEquals(Stone.BLUE, next[41])
            assertEquals(Stone.RED, next.play(42)!![42])
        }
    }

    @Test fun `the winner after a swap is the player now holding the color`() {
        // The swapper, as Red, finishes column 4; the opener's Blue stones are along the top.
        val state = play(listOf(40, SWAP) + interleave(listOf(0, 1, 2, 3, 5, 6, 7, 8), column.filter { it != 40 }))
        assertEquals(Outcome.Win(TWO), state.outcome)
        assertEquals(column, state.winningChain)
    }

    @Test fun `red wins top to bottom and blue side to side`() {
        val red = play(interleave(column, List(8) { at(it, 0) }))
        assertEquals(Outcome.Win(ONE), red.outcome)
        assertEquals(column, red.winningChain)
        val blue = play(interleave(List(9) { at(it / 5 * 2, it % 5 * 2) }, row))
        assertEquals(Outcome.Win(TWO), blue.outcome)
        assertEquals(row, blue.winningChain)
    }

    @Test fun `joining the other color's sides does not win`() {
        val state = play(interleave(row, List(8) { at(0, it) }))
        assertEquals(Outcome.InProgress, state.outcome)
    }

    @Test fun `the rising diagonal touches but the falling one does not`() {
        val joined = play(interleave(List(9) { at(it, 8 - it) }, List(8) { at(it, 0) }))
        assertEquals(Outcome.Win(ONE), joined.outcome)
        val apart = play(interleave(List(9) { at(it, it) }, List(8) { at(8, it) }))
        assertEquals(Outcome.InProgress, apart.outcome)
    }

    @Test fun `nothing is legal after a win`() {
        val state = play(interleave(column, List(8) { at(it, 0) }))
        for (move in -1..81) assertNull(state.play(move))
    }

    @Test fun `a swap can be undone and survives saving`() {
        var time = 0L
        val saved = mutableMapOf<String, String>()
        val store = object : MatchStore {
            override fun get(id: String) = saved[id]
            override fun set(id: String, value: String) { saved[id] = value }
        }
        val match = Hex.match(store) { time += 10_000; time }
        match.play(40)
        match.play(SWAP)
        assertEquals(ONE, match.state.turn)
        assertEquals(TWO, match.lastMover)
        assertTrue(Hex.match(store) { 0 }.state.swapped)
        match.undo()
        assertEquals(TWO, match.state.turn)
        assertEquals(Stone.RED, match.state.colorOf(ONE))
        match.play(SWAP)
        for (move in interleave(listOf(0, 1, 2, 3, 5, 6, 7, 8), column.filter { it != 40 })) match.play(move)
        assertEquals(1, match.wins(TWO))
        assertEquals(0, match.wins(ONE))
        match.newGame()
        assertEquals(TWO, match.state.turn)
        assertEquals(Stone.RED, match.state.colorOf(TWO))
    }

    /** Whether the color's two sides are joined, by growing from one side until nothing changes. */
    private fun joined(board: Array<Stone?>, color: Stone): Boolean {
        fun coordinates(cell: Int) = cell / 9 to cell % 9
        fun touching(a: Int, b: Int): Boolean {
            val (r, c) = coordinates(a)
            val (s, d) = coordinates(b)
            val dr = s - r
            val dc = d - c
            return (dr == 0 && kotlin.math.abs(dc) == 1) || (dc == 0 && kotlin.math.abs(dr) == 1) ||
                (dr * dc == -1)
        }
        val reached = (0 until 81).filter {
            board[it] == color && (if (color == Stone.RED) it / 9 else it % 9) == 0
        }.toMutableSet()
        do {
            val more = (0 until 81).filter { cell ->
                board[cell] == color && cell !in reached && reached.any { touching(it, cell) }
            }
            reached += more
        } while (more.isNotEmpty())
        return reached.any { (if (color == Stone.RED) it / 9 else it % 9) == 8 }
    }

    @Test fun `random games always end with exactly one winner`() {
        val random = Random(11)
        val winners = mutableSetOf<Pair<Stone, Boolean>>()
        repeat(2_000) { game ->
            val first = Player.entries[game % 2]
            var state = HexState(first)
            val board = arrayOfNulls<Stone>(81)
            var color = Stone.RED
            while (!state.isOver) {
                val mover = state.turn
                if (state.canSwap && random.nextBoolean()) {
                    state = state.play(SWAP)!!
                    assertEquals(Stone.RED, state.colorOf(mover))
                    color = Stone.BLUE
                    continue
                }
                val move = (0 until 81).filter { board[it] == null }.random(random)
                assertEquals(color, state.colorOf(mover))
                state = state.play(move)!!
                board[move] = color
                val won = joined(board, color)
                assertEquals(if (won) Outcome.Win(mover) else Outcome.InProgress, state.outcome)
                assertEquals(won, state.winningChain.isNotEmpty())
                if (won) {
                    assertTrue(move in state.winningChain)
                    assertTrue(state.winningChain.all { board[it] == color })
                    assertTrue(state.winningChain.zipWithNext().all { (a, b) -> b in HexState.neighbors(a) })
                    winners += color to state.swapped
                }
                color = if (color == Stone.RED) Stone.BLUE else Stone.RED
            }
            // Filling the rest of the board could never give the loser a chain too.
            val winner = state.winningChain.first().let { board[it]!! }
            val loser = Stone.entries.first { it != winner }
            val full = Array<Stone?>(81) { board[it] ?: winner }
            assertTrue(!joined(full, loser))
        }
        assertEquals(4, winners.size)
    }

    @Test fun `every full board joins exactly one color`() {
        val random = Random(5)
        repeat(2_000) {
            val board = Array<Stone?>(81) { Stone.entries[random.nextInt(2)] }
            assertEquals(1, Stone.entries.count { joined(board, it) })
        }
    }
}
