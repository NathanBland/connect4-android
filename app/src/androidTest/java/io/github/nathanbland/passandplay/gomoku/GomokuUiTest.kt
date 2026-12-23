package io.github.nathanbland.passandplay.gomoku

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.nathanbland.passandplay.showGame
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GomokuUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun tappingPlacesAStoneAndTakesThePoint() {
        val match = rule.showGame(Gomoku)
        rule.onNodeWithContentDescription("Row 8, column 8").performClick()
        assertEquals(listOf(112), match.moves)
        rule.onNodeWithTag("point-112").assertIsNotEnabled()
        rule.onNodeWithText("White’s turn").assertIsDisplayed()
    }

    @Test fun fiveInARowWinsAndClosesTheBoard() {
        rule.showGame(Gomoku, 0, 30, 1, 31, 2, 32, 3, 33)
        rule.onNodeWithTag("point-4").performClick()
        rule.onNodeWithText("Black wins!").assertIsDisplayed()
        rule.onNodeWithTag("win-line").assertExists()
        rule.onNodeWithTag("point-100").assertIsNotEnabled()
    }

    @Test fun fullBoardIsADraw() {
        val (black, white) = (0 until POINTS).partition { (it % SIZE / 2 + it / SIZE) % 2 == 0 }
        val moves = black.indices.flatMap { listOfNotNull(black[it], white.getOrNull(it)) }
        rule.showGame(Gomoku, *moves.toIntArray())
        rule.onNodeWithText("It’s a draw").assertIsDisplayed()
    }
}
