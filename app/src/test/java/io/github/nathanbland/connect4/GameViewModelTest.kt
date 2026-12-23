package io.github.nathanbland.connect4

import androidx.lifecycle.SavedStateHandle
import io.github.nathanbland.connect4.Player.RED
import io.github.nathanbland.connect4.Player.YELLOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameViewModelTest {
    private var time = 0L
    private val saved = SavedStateHandle()
    private val model = GameViewModel(saved) { time }

    private fun GameViewModel.play(vararg columns: Int) = columns.forEach {
        time += 1000
        assertTrue(drop(it))
    }

    private val redWin = intArrayOf(0, 1, 0, 1, 0, 1, 0)

    @Test fun `second tap while a disc is falling is ignored`() {
        assertTrue(model.drop(3))
        assertFalse(model.drop(3))
        assertFalse(model.drop(4))
        assertEquals(1, model.state.game.moves.size)
        time += DropMotion.landMillis(ROWS)
        assertTrue(model.drop(4))
    }

    @Test fun `short falls still block a double tap`() {
        model.play(0, 0, 0, 0, 0, 0)
        time += GameViewModel.MIN_LOCK_MILLIS - 1
        assertFalse(model.drop(1))
        time += 1
        assertTrue(model.drop(1))
    }

    @Test fun `rejected move does not lock the next one`() {
        model.play(0, 0, 0, 0, 0, 0)
        time += 1000
        assertFalse(model.drop(0))
        assertTrue(model.drop(1))
    }

    @Test fun `win is counted once and the other player starts next`() {
        model.play(*redWin)
        assertEquals(mapOf(RED to 1, YELLOW to 0), model.state.wins)
        time += 1000
        assertFalse(model.drop(2))
        assertEquals(1, model.state.wins[RED])
        model.newGame()
        assertEquals(YELLOW, model.state.game.nextPlayer)
        model.play(*redWin)
        assertEquals(mapOf(RED to 1, YELLOW to 1), model.state.wins)
        model.newGame()
        assertEquals(RED, model.state.game.nextPlayer)
    }

    @Test fun `abandoned game keeps the starter and the score`() {
        model.play(3)
        model.newGame()
        assertEquals(RED, model.state.game.nextPlayer)
        assertEquals(mapOf(RED to 0, YELLOW to 0), model.state.wins)
    }

    @Test fun `new game on an empty board does nothing`() {
        model.newGame()
        assertEquals(0, model.state.round)
    }

    @Test fun `new game while a disc is falling clears it`() {
        model.drop(3)
        model.newGame()
        assertTrue(model.state.game.moves.isEmpty())
    }

    @Test fun `match survives process death`() {
        model.play(*redWin)
        model.newGame()
        model.play(3, 2)
        val restored = GameViewModel(saved) { time }.state
        assertEquals(listOf(3, 2), restored.game.moves)
        assertEquals(YELLOW, restored.game.firstPlayer)
        assertEquals(model.state.wins, restored.wins)
        assertEquals(1, restored.round)
    }

    @Test fun `corrupt saved state falls back to an empty board`() {
        val bad = SavedStateHandle(mapOf("first" to 7, "moves" to intArrayOf(9), "wins" to intArrayOf()))
        val state = GameViewModel(bad) { 0 }.state
        assertTrue(state.game.moves.isEmpty())
        assertEquals(mapOf(RED to 0, YELLOW to 0), state.wins)
    }
}
