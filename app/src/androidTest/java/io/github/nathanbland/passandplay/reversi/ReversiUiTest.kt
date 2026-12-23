package io.github.nathanbland.passandplay.reversi

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
class ReversiUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun tappingALegalSquarePlaysIt() {
        val match = rule.showGame(Reversi)
        rule.onNodeWithTag("cell-19").performClick()
        assertEquals(listOf(19), match.moves)
        rule.onNodeWithText("White’s turn").assertIsDisplayed()
    }

    @Test fun otherSquaresAreDisabled() {
        rule.showGame(Reversi)
        rule.onNodeWithTag("cell-0").assertIsNotEnabled()
        rule.onNodeWithTag("cell-27").assertIsNotEnabled()
        rule.onNodeWithTag("cell-18").assertIsNotEnabled()
    }

    @Test fun aSkippedTurnIsExplained() {
        rule.showGame(Reversi, 19, 18, 44, 11, 3, 4, 9, 2)
        rule.onNodeWithText("White’s turn").assertIsDisplayed()
        rule.onNodeWithText("Black has no moves, so White goes again").assertIsDisplayed()
    }

    @Test fun winningShowsTheResultAndScore() {
        val match = rule.showGame(Reversi, 19, 18, 37, 29, 21, 11, 3, 20)
        rule.onNodeWithTag("cell-17").performClick()
        assertEquals(9, match.moves.size)
        rule.onNodeWithText("Black wins!").assertIsDisplayed()
        rule.onNodeWithTag("points-ONE", useUnmergedTree = true).assertTextEquals("13")
        rule.onNodeWithTag("points-TWO", useUnmergedTree = true).assertTextEquals("0")
    }

    @Test fun equalDiscsShowADraw() {
        rule.showGame(
            Reversi,
            19, 34, 45, 20, 21, 54, 42, 13, 44, 18, 33, 37, 38, 46, 30, 22, 12, 29, 17, 16, 15, 23, 63, 52, 43, 5, 9,
            49, 51, 59, 25, 7, 4, 2, 10, 32, 0, 1, 24, 11, 39, 41, 53, 47, 55, 3, 8, 62, 61, 60, 48, 26, 58, 40, 50,
            56, 31, 57, 6, 14,
        )
        rule.onNodeWithText("It’s a draw").assertIsDisplayed()
    }
}
