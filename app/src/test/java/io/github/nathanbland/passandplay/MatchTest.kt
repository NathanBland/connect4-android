package io.github.nathanbland.passandplay

import io.github.nathanbland.passandplay.Player.ONE
import io.github.nathanbland.passandplay.Player.TWO
import io.github.nathanbland.passandplay.fourinarow.DropMotion
import io.github.nathanbland.passandplay.fourinarow.FourInARow
import io.github.nathanbland.passandplay.fourinarow.FourState
import io.github.nathanbland.passandplay.fourinarow.ROWS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchTest {
    private class MapStore(val map: MutableMap<String, String> = mutableMapOf()) : MatchStore {
        override fun get(id: String) = map[id]
        override fun set(id: String, value: String) { map[id] = value }
    }

    private var time = 0L
    private val store = MapStore()
    private val match = open()

    private fun open(store: MatchStore = this.store) = Match(FourInARow, store) { time }

    private fun Match<FourState>.playAll(vararg moves: Int) = moves.forEach {
        time += 1000
        assertTrue(play(it))
    }

    private val firstPlayerWin = intArrayOf(0, 1, 0, 1, 0, 1, 0)

    @Test fun `second tap while a disc is falling is ignored`() {
        assertTrue(match.play(3))
        assertFalse(match.play(3))
        assertFalse(match.play(4))
        assertEquals(listOf(3), match.moves)
        time += DropMotion.landMillis(ROWS)
        assertTrue(match.play(4))
    }

    @Test fun `short falls still block a double tap`() {
        match.playAll(0, 0, 0, 0, 0, 0)
        time += GameInfo.MIN_LOCK_MILLIS - 1
        assertFalse(match.play(1))
        time += 1
        assertTrue(match.play(1))
    }

    @Test fun `rejected move does not lock the next one`() {
        match.playAll(0, 0, 0, 0, 0, 0)
        time += 1000
        assertFalse(match.play(0))
        assertTrue(match.play(1))
    }

    @Test fun `win is counted once and the other player starts next`() {
        match.playAll(*firstPlayerWin)
        time += 1000
        assertFalse(match.play(2))
        assertEquals(1, match.wins(ONE))
        match.newGame()
        assertEquals(TWO, match.state.turn)
        match.playAll(*firstPlayerWin)
        assertEquals(1, match.wins(ONE))
        assertEquals(1, match.wins(TWO))
        match.newGame()
        assertEquals(ONE, match.state.turn)
    }

    @Test fun `abandoned game keeps the starter and the score`() {
        match.playAll(3)
        match.newGame()
        assertEquals(ONE, match.state.turn)
        assertEquals(0, match.wins(ONE) + match.wins(TWO))
    }

    @Test fun `new game on an empty board does nothing`() {
        match.newGame()
        assertEquals(0, match.round)
    }

    @Test fun `new game while a disc is falling clears it, and blocks a stray tap`() {
        match.play(3)
        match.newGame()
        assertTrue(match.moves.isEmpty())
        assertFalse(match.play(3))
    }

    @Test fun `undo takes back one move at a time`() {
        assertFalse(match.canUndo)
        match.undo()
        match.playAll(3, 4)
        match.undo()
        assertEquals(listOf(3), match.moves)
        assertEquals(TWO, match.state.turn)
        assertEquals(listOf(3), open().moves)
        match.undo()
        assertTrue(match.moves.isEmpty())
        assertFalse(match.canUndo)
    }

    @Test fun `a finished game cannot be undone`() {
        match.playAll(*firstPlayerWin)
        match.undo()
        assertEquals(7, match.moves.size)
        assertEquals(1, match.wins(ONE))
    }

    @Test fun `match is restored from the store`() {
        match.playAll(*firstPlayerWin)
        match.newGame()
        match.playAll(3, 2)
        val restored = open()
        assertEquals(listOf(3, 2), restored.moves)
        assertEquals(TWO, restored.state.first)
        assertEquals(1, restored.wins(ONE))
        assertTrue(restored.inProgress)
    }

    @Test fun `corrupt saves fall back to an empty board`() {
        for (bad in listOf("", ";", "x", "7;1", "0;1,2,3;0", "0;-1,0;", "0;0,0;9", "0;0,0;0,0,0,0,0,0,0", ";;;;;")) {
            val restored = open(MapStore(mutableMapOf("four" to bad)))
            assertEquals(bad, 0, restored.wins(ONE) + restored.wins(TWO))
            assertFalse(bad, restored.state.isOver)
        }
        // A bad move list doesn't lose the score.
        assertEquals(3, open(MapStore(mutableMapOf("four" to "0;3,1;9"))).wins(ONE))
    }

    @Test fun `every game has its own save key`() {
        assertEquals(GAMES.size, GAMES.map { it.id }.toSet().size)
    }
}
