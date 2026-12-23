package io.github.nathanbland.passandplay.dots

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

class DotsAndBoxesStateTest {
    private fun play(vararg moves: Int) = moves.fold(DotsAndBoxesState(ONE)) { state, move ->
        requireNotNull(state.play(move)) { "illegal move $move" }
    }

    @Test fun `a new game is empty and the first player moves`() {
        val state = DotsAndBoxesState(TWO)
        assertEquals(TWO, state.turn)
        assertEquals(60, state.lines.size)
        assertTrue(state.lines.all { it == null } && state.boxes.all { it == null })
        assertEquals(Outcome.InProgress, state.outcome)
        assertNull(state.last)
    }

    @Test fun `out of range and repeated lines are illegal`() {
        val state = play(0)
        for (move in listOf(0, -1, -60, 60, 61, Int.MAX_VALUE, Int.MIN_VALUE)) assertNull(state.play(move))
    }

    @Test fun `a line that claims nothing passes the turn`() {
        val state = play(0)
        assertEquals(TWO, state.turn)
        assertEquals(ONE, state.lines[0])
        assertEquals(0, state.claimed)
        assertEquals(Line(0), state.last)
    }

    @Test fun `the fourth side claims the box and the player goes again`() {
        // The top left box: top 0, bottom 5, left 30, right 31.
        val state = play(0, 5, 30, 31)
        assertEquals(TWO, state.boxes[0])
        assertEquals(TWO, state.turn)
        assertEquals(1, state.claimed)
        assertEquals(1, state.count(TWO))
        assertEquals(0, state.count(ONE))
        val after = state.play(59)!!
        assertEquals(ONE, after.turn)
        assertEquals(0, after.claimed)
    }

    @Test fun `one line can claim two boxes`() {
        // Everything around the top two left boxes except their shared side, line 31.
        val state = play(0, 1, 5, 6, 30, 32, 31)
        assertEquals(listOf(ONE, ONE), state.boxes.take(2))
        assertEquals(2, state.claimed)
        assertEquals(ONE, state.turn)
    }

    @Test fun `line numbering covers the grid`() {
        assertEquals(5 to 4, Line(29).row to Line(29).column)
        assertTrue(Line(29).horizontal && !Line(30).horizontal)
        assertEquals(4 to 5, Line(59).row to Line(59).column)
        assertEquals(listOf(24, 29, 58, 59), sides(24))
    }

    @Test fun `the game ends only with all sixty lines and more boxes wins`() {
        var state = DotsAndBoxesState(ONE)
        for (move in 0 until 60) {
            assertEquals(Outcome.InProgress, state.outcome)
            state = state.play(move)!!
        }
        assertEquals(25, state.count(ONE) + state.count(TWO))
        val more = if (state.count(ONE) > state.count(TWO)) ONE else TWO
        assertEquals(Outcome.Win(more), state.outcome)
        for (move in -1..60) assertNull(state.play(move))
    }

    @Test fun `random games match a dot by dot model`() {
        // The model knows lines only as pairs of dots.
        fun dot(row: Int, column: Int) = row * 10 + column
        val pairs = buildList {
            for (r in 0..5) for (c in 0..4) add(setOf(dot(r, c), dot(r, c + 1)))
            for (r in 0..4) for (c in 0..5) add(setOf(dot(r, c), dot(r + 1, c)))
        }
        val corners = buildList {
            for (r in 0..4) for (c in 0..4) add(listOf(dot(r, c), dot(r, c + 1), dot(r + 1, c + 1), dot(r + 1, c)))
        }
        val random = Random(11)
        var doubles = 0
        var streaks = 0
        val winners = mutableSetOf<Player>()
        repeat(600) { game ->
            val first = Player.entries[game % 2]
            var state = DotsAndBoxesState(first)
            var mover = first
            val drawn = mutableSetOf<Set<Int>>()
            val owners = arrayOfNulls<Player>(corners.size)
            var streak = 0
            while (!state.isOver) {
                val legal = pairs.indices.filter { pairs[it] !in drawn }
                for (move in -1..60) assertEquals(move in legal, state.play(move) != null)
                val move = legal.random(random)
                state = state.play(move)!!
                drawn += pairs[move]
                val closed = corners.indices.filter { box ->
                    owners[box] == null && corners[box].indices.all {
                        setOf(corners[box][it], corners[box][(it + 1) % 4]) in drawn
                    }
                }
                closed.forEach { owners[it] = mover }
                assertEquals(closed.size, state.claimed)
                if (closed.size == 2) doubles++
                if (closed.isEmpty()) {
                    mover = mover.other
                    streak = 0
                } else if (++streak == 3) {
                    streaks++
                }
                assertEquals(mover, state.turn)
                assertEquals(owners.toList(), state.boxes)
            }
            assertEquals(60, drawn.size)
            val one = owners.count { it == ONE }
            assertEquals(Outcome.Win(if (one >= 13) ONE else TWO), state.outcome)
            winners += if (one >= 13) ONE else TWO
        }
        assertTrue("$doubles $streaks", doubles > 0 && streaks > 0)
        assertEquals(Player.entries.toSet(), winners)
    }
}
