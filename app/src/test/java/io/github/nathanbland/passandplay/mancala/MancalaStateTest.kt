package io.github.nathanbland.passandplay.mancala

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

class MancalaStateTest {
    /** A position given as each side's six pits and store, from that player's left. */
    private fun position(one: List<Int>, two: List<Int>, turn: Player = ONE): MancalaState {
        assertEquals(48, one.sum() + two.sum())
        return MancalaState(ONE, turn, one + two, null, 0)
    }

    private fun MancalaState.side(player: Player) = if (player == ONE) holes.take(7) else holes.drop(7)

    @Test fun `each side starts with four seeds in six pits`() {
        val state = MancalaState(TWO)
        assertEquals(TWO, state.turn)
        assertEquals(listOf(4, 4, 4, 4, 4, 4, 0), state.side(ONE))
        assertEquals(state.side(ONE), state.side(TWO))
        assertEquals(Outcome.InProgress, state.outcome)
        assertNull(state.last)
    }

    @Test fun `seeds are sown one per hole and the turn passes`() {
        val state = MancalaState(ONE).play(0)!!
        assertEquals(listOf(0, 5, 5, 5, 5, 4, 0), state.side(ONE))
        assertEquals(TWO, state.turn)
        assertEquals(listOf(1, 2, 3, 4), state.last!!.path)
    }

    @Test fun `ending in your own store gives another turn`() {
        val state = MancalaState(ONE).play(2)!!
        assertEquals(ONE, state.turn)
        assertTrue(state.goesAgain)
        assertEquals(1, state.holes[store(ONE)])
        val two = MancalaState(TWO).play(2)!!
        assertEquals(TWO, two.turn)
        assertTrue(two.goesAgain)
    }

    @Test fun `illegal moves are refused`() {
        val state = MancalaState(ONE).play(2)!!
        for (move in listOf(2, -1, 6, 7, 13, Int.MAX_VALUE, Int.MIN_VALUE)) assertNull(state.play(move))
    }

    @Test fun `the other player's store is skipped`() {
        // Ten seeds from the last pit: own store, six pits opposite, then straight back to pits 1 to 3.
        val state = position(listOf(0, 0, 1, 0, 0, 10, 0), listOf(4, 4, 4, 4, 4, 4, 13)).play(5)!!
        assertEquals(listOf(1, 1, 2, 0, 0, 0, 1), state.side(ONE))
        assertEquals(listOf(5, 5, 5, 5, 5, 5, 13), state.side(TWO))
    }

    @Test fun `thirteen seeds lap the board and capture from the pit they left`() {
        val state = position(listOf(13, 1, 1, 1, 1, 1, 0), listOf(5, 5, 5, 5, 5, 5, 0)).play(0)!!
        assertEquals(13, state.last!!.path.size)
        assertEquals(0, state.last.path.last())
        assertEquals(listOf(0, 0), listOf(state.holes[0], state.holes[12]))
        assertEquals(listOf(0, 12), state.last.captured)
        assertEquals(7, state.last.capturedSeeds)
        assertEquals(1 + 7, state.holes[store(ONE)])
        assertEquals(TWO, state.turn)
    }

    @Test fun `landing in your own empty pit captures the seeds opposite`() {
        val state = position(listOf(1, 0, 2, 2, 2, 2, 3), listOf(4, 4, 4, 4, 9, 4, 7)).play(0)!!
        assertEquals(listOf(0, 0, 2, 2, 2, 2, 13), state.side(ONE))
        assertEquals(listOf(4, 4, 4, 4, 0, 4, 7), state.side(TWO))
        assertEquals(10, state.last!!.capturedSeeds)
        assertEquals(TWO, state.turn)
    }

    @Test fun `no capture when the opposite pit is empty`() {
        val state = position(listOf(1, 0, 2, 2, 2, 2, 3), listOf(4, 4, 4, 4, 0, 13, 7)).play(0)!!
        assertEquals(1, state.holes[1])
        assertTrue(state.last!!.captured.isEmpty())
    }

    @Test fun `no capture on the other side`() {
        val state = position(listOf(4, 4, 4, 4, 4, 2, 5), listOf(0, 4, 4, 4, 4, 4, 1)).play(5)!!
        assertEquals(1, state.holes[firstPit(TWO)])
        assertTrue(state.last!!.captured.isEmpty())
    }

    @Test fun `emptying your side ends the game and the other side keeps its seeds`() {
        val state = position(listOf(0, 0, 0, 0, 0, 1, 20), listOf(3, 3, 3, 3, 3, 3, 9)).play(5)!!
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 21), state.side(ONE))
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 27), state.side(TWO))
        assertEquals(Outcome.Win(TWO), state.outcome)
        assertEquals((7..12).toList(), state.last!!.swept)
        assertTrue(!state.goesAgain)
        for (move in -1..6) assertNull(state.play(move))
    }

    @Test fun `capturing the last seeds opposite ends the game`() {
        val state = position(listOf(1, 0, 3, 0, 0, 0, 20), listOf(0, 0, 0, 0, 5, 0, 19)).play(0)!!
        assertEquals(29, state.holes[store(ONE)])
        assertEquals(Outcome.Win(ONE), state.outcome)
    }

    @Test fun `twenty four each is a draw`() {
        val state = position(listOf(0, 0, 0, 0, 0, 1, 23), listOf(1, 0, 0, 0, 0, 0, 23)).play(5)!!
        assertEquals(Outcome.Draw, state.outcome)
    }

    @Test fun `a move takes at most 900 milliseconds however many seeds`() {
        for (seeds in 1..48) {
            val sowing = Sowing(ONE, 0, List(HOLES) { 0 }, List(seeds) { 1 }, listOf(0, 12), listOf(1))
            assertTrue(Timeline(sowing).totalMillis in 1..Timeline.MAX_MILLIS)
        }
    }

    @Test fun `random games match a lap counting model`() {
        val random = Random(5)
        val reached = mutableMapOf<String, Int>()
        fun count(what: String) = reached.merge(what, 1, Int::plus)
        repeat(3_000) { game ->
            var state = MancalaState(Player.entries[game % 2])
            // Each side is its six pits followed by its store.
            val sides = Player.entries.associateWith { intArrayOf(4, 4, 4, 4, 4, 4, 0) }
            var turn = state.first
            while (!state.isOver) {
                val own = sides.getValue(turn)
                val other = sides.getValue(turn.other)
                val legal = (0..5).filter { own[it] > 0 }
                for (move in -1..6) assertEquals(move in legal, state.play(move) != null)
                val move = legal.random(random)
                state = state.play(move)!!

                // From the mover's view there are 13 holes to sow: own pits and store, then their pits.
                val ring = IntArray(13) { if (it < 7) own[it] else other[it - 7] }
                val seeds = ring[move]
                ring[move] = 0
                for (i in 0 until 13) {
                    val ahead = (i - move - 1 + 26) % 13
                    ring[i] += seeds / 13 + if (ahead < seeds % 13) 1 else 0
                }
                val end = (move + seeds) % 13
                if (seeds >= 13) count("lap")
                if (seeds == 13) count("back to start")
                for (i in 0 until 7) own[i] = ring[i]
                for (i in 0 until 6) other[i] = ring[7 + i]
                if (end < 6 && own[end] == 1) {
                    if (other[5 - end] > 0) {
                        own[6] += 1 + other[5 - end]
                        own[end] = 0
                        other[5 - end] = 0
                        count("capture")
                    } else {
                        count("nothing opposite")
                    }
                }
                val over = sides.values.any { side -> side.take(6).sum() == 0 }
                if (over) {
                    if (own.take(6).sum() == 0 && other.take(6).sum() > 0) count("mover emptied")
                    if (other.take(6).sum() == 0 && own.take(6).sum() > 0) count("opponent emptied")
                    for (side in sides.values) {
                        side[6] += side.take(6).sum()
                        side.fill(0, 0, 6)
                    }
                } else if (end == 6) {
                    count("again")
                } else {
                    turn = turn.other
                }

                assertEquals(sides.getValue(ONE).toList() + sides.getValue(TWO).toList(), state.holes)
                assertEquals(48, state.holes.sum())
                assertEquals(over, state.isOver)
                if (!over) assertEquals(turn, state.turn)
            }
            val difference = sides.getValue(ONE)[6] - sides.getValue(TWO)[6]
            val expected = if (difference == 0) Outcome.Draw else Outcome.Win(if (difference > 0) ONE else TWO)
            assertEquals(expected, state.outcome)
            if (difference == 0) count("draw")
        }
        val rare = listOf(
            "lap", "back to start", "capture", "nothing opposite", "again", "mover emptied", "opponent emptied", "draw",
        )
        assertEquals("$reached", emptyList<String>(), rare.filterNot { it in reached })
    }
}
