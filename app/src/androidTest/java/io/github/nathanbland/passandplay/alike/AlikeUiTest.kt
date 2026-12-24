package io.github.nathanbland.passandplay.alike

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.unit.width
import androidx.compose.ui.unit.times
import androidx.compose.ui.test.getBoundsInRoot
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
class AlikeUiTest {
    @get:Rule val rule = createComposeRule()

    private fun piece(id: Int) = rule.onNodeWithTag("piece-$id")
    private fun cell(id: Int) = rule.onNodeWithTag("cell-$id")

    @Test fun choosingAndPlacingTakeTurns() {
        val match = rule.showGame(Alike)
        rule.onNodeWithText("Choose for Player 2").assertIsDisplayed()
        cell(0).assertIsNotEnabled()
        piece(0).assertIsEnabled().performClick()
        rule.onNodeWithText("Player 2’s turn").assertIsDisplayed()
        rule.onNodeWithText("Place your piece").assertIsDisplayed()
        piece(0).assert(hasStateDescription("To be placed"))
        piece(1).assertIsNotEnabled()
        cell(5).assert(hasStateDescription("Empty")).assertIsEnabled().performClick()
        cell(5).assert(hasStateDescription("large, light, round, solid")).assertIsNotEnabled()
        piece(0).assert(hasStateDescription("On the board")).assertIsNotEnabled()
        rule.onNodeWithText("Player 2’s turn").assertIsDisplayed()
        rule.onNodeWithText("Choose for Player 1").assertIsDisplayed()
        assertEquals(listOf(give(0), place(5)), match.moves)
        rule.onNodeWithContentDescription("Undo").performClick()
        cell(5).assert(hasStateDescription("Empty")).assertIsEnabled()
    }

    @Test fun aWinningLineIsShownWithWhatItShares() {
        // Three large light solid pieces along the top, two of them round.
        rule.showGame(Alike, give(0), place(0), give(2), place(1), give(4), place(2), give(8))
        cell(3).performClick()
        rule.onNodeWithText("Player 1 wins!").assertIsDisplayed()
        rule.onNodeWithText("All light, solid").assertDoesNotExist()
        rule.onNodeWithText("All light").assertIsDisplayed()
        // The line spans the whole board, not just one spot.
        val spot = cell(0).getBoundsInRoot()
        val line = rule.onNodeWithTag("win-line").getBoundsInRoot()
        assertEquals((spot.width * SIZE).value, line.width.value, 1f)
        for (i in 0 until CELLS) cell(i).assertIsNotEnabled()
        for (i in 0 until PIECES) piece(i).assertIsNotEnabled()
    }
}
