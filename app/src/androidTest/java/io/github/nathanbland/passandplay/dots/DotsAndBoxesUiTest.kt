package io.github.nathanbland.passandplay.dots

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.showGame
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DotsAndBoxesUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun tappingDrawsThatLineOnce() {
        val match = rule.showGame(DotsAndBoxes)
        rule.onNodeWithTag("line-7").assertIsEnabled().performClick()
        assertEquals(listOf(7), match.moves)
        rule.onNodeWithTag("line-7").assertIsNotEnabled().performClick()
        assertEquals(listOf(7), match.moves)
        rule.onNodeWithText("Orange’s turn").assertIsDisplayed()
    }

    @Test fun edgeLinesReachIntoTheMargin() {
        val match = rule.showGame(DotsAndBoxes)
        rule.onNodeWithTag("line-0").performTouchInput { click(Offset(width * 0.1f, height * 0.1f)) }
        rule.onNodeWithTag("line-59").performTouchInput { click(Offset(width * 0.9f, height * 0.9f)) }
        rule.onNodeWithTag("line-30").performTouchInput { click(Offset(width * 0.1f, height * 0.1f)) }
        assertEquals(listOf(0, 59, 30), match.moves)
    }

    @Test fun closingABoxScoresAndKeepsTheTurn() {
        val match = rule.showGame(DotsAndBoxes, 0, 5, 30)
        rule.onNodeWithTag("line-31").performClick()
        assertEquals(listOf(0, 5, 30, 31), match.moves)
        rule.onNodeWithTag("box-0").assertIsDisplayed()
        rule.onNodeWithTag("points-TWO", useUnmergedTree = true).assertTextEquals("1")
        rule.onNodeWithText("Orange scored and goes again").assertIsDisplayed()
        rule.onNodeWithText("Orange’s turn").assertIsDisplayed()
    }

    @Test fun lastLineEndsTheGame() {
        val match = rule.showGame(DotsAndBoxes, *IntArray(59) { it })
        rule.onNodeWithTag("line-59").performClick()
        val name = if (match.state.count(Player.ONE) >= 13) "Blue" else "Orange"
        rule.onNodeWithText("$name wins!").assertIsDisplayed()
        rule.onNodeWithTag("line-0").assertIsNotEnabled()
    }
}
