package io.github.nathanbland.passandplay.ultimate

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.isOver
import io.github.nathanbland.passandplay.showGame
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class UltimateUiTest {
    @get:Rule val rule = createComposeRule()

    private fun SemanticsNodeInteraction.assertState(text: String) = assert(hasStateDescription(text))

    @Test fun yourSquarePicksTheNextBoard() {
        val match = rule.showGame(Ultimate)
        rule.onNodeWithContentDescription("Top left board, row 1, column 3").performClick()
        assertEquals(listOf(2), match.moves)
        rule.onNodeWithText("Play in the top right board").assertIsDisplayed()
        rule.onNodeWithTag("board-2").assertState("Play here")
        rule.onNodeWithTag("cell-18").assertIsEnabled()
        rule.onNodeWithTag("cell-36").assertIsNotEnabled()
        rule.onNodeWithTag("cell-2").assertIsNotEnabled()
        rule.onNodeWithText("O’s turn").assertIsDisplayed()
    }

    @Test fun beingSentToAWonBoardOpensEveryOpenBoard() {
        // X takes the center board on its diagonal.
        rule.showGame(Ultimate, 36, 4, 44, 76, 40)
        rule.onNodeWithTag("board-4").assertState("Won by X")
        rule.onNodeWithTag("cell-37").assertIsNotEnabled()
        // O plays a center square, which points at the won board.
        rule.onNodeWithTag("cell-13").performClick()
        rule.onNodeWithText("Play in any open board").assertIsDisplayed()
        rule.onNodeWithTag("cell-20").assertIsEnabled()
        rule.onNodeWithTag("cell-39").assertIsNotEnabled()
    }

    @Test fun winningThreeBoardsEndsTheGame() {
        val (moves, winner) = game { it.outcome is Outcome.Win }
        rule.showGame(Ultimate, *moves.toIntArray())
        rule.onNodeWithText(if (winner == Player.ONE) "X wins!" else "O wins!").assertIsDisplayed()
        rule.onNodeWithTag("win-line").assertExists()
    }

    @Test fun allBoardsFinishedWithNoLineIsADraw() {
        val (moves, _) = game { it.outcome == Outcome.Draw }
        rule.showGame(Ultimate, *moves.toIntArray())
        rule.onNodeWithText("It’s a draw").assertIsDisplayed()
    }

    /** The first seeded random game that ends as wanted, and who won it. */
    private fun game(wanted: (UltimateState) -> Boolean): Pair<List<Int>, Player?> {
        val random = Random(1)
        while (true) {
            var state = UltimateState(Player.ONE)
            val moves = mutableListOf<Int>()
            while (!state.isOver) {
                moves += (0 until 81).filter(state::canPlay).random(random)
                state = state.play(moves.last())!!
            }
            if (wanted(state)) return moves to (state.outcome as? Outcome.Win)?.player
        }
    }
}
