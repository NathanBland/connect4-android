package io.github.nathanbland.connect4

import android.content.pm.ActivityInfo
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.assert
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Drives the real activity. */
@RunWith(AndroidJUnit4::class)
class GameUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun column(index: Int) = rule.onNodeWithTag("column-$index")
    private fun contains(index: Int, text: String) = column(index).assert(hasStateDescription(text))

    private fun play(vararg columns: Int) = columns.forEach {
        column(it).performClick()
        rule.waitForIdle()
        // The drop lock follows real time, not the test clock.
        Thread.sleep(400)
    }

    @Test fun turnsAlternate() {
        rule.onNodeWithText("Red’s turn").assertIsDisplayed()
        play(3)
        rule.onNodeWithText("Yellow’s turn").assertIsDisplayed()
        play(3)
        contains(3, "From the bottom: Red, Yellow")
    }

    @Test fun winEndsTheGameAndTheOtherPlayerStartsNext() {
        play(0, 1, 0, 1, 0, 1, 0)
        rule.onNodeWithText("Red wins!").assertIsDisplayed()
        rule.onNodeWithText("1 win").assertExists()
        rule.onNodeWithTag("win-line").assertExists()
        for (c in 0 until COLUMNS) column(c).assertIsNotEnabled()

        rule.onNodeWithText("New game").performClick()
        rule.onNodeWithText("Yellow’s turn").assertIsDisplayed()
        rule.onAllNodesWithTag("win-line").assertCountEquals(0)
        for (c in 0 until COLUMNS) contains(c, "Empty")
    }

    @Test fun fullBoardIsADraw() {
        // Fills the board without four in a row anywhere.
        play(*DRAW)
        rule.onNodeWithText("It’s a draw").assertIsDisplayed()
        rule.onNodeWithText("New game").performClick()
        rule.onNodeWithText("Yellow’s turn").assertIsDisplayed()
    }

    @Test fun fullColumnIsDisabled() {
        play(0, 0, 0, 0, 0, 0)
        column(0).assertIsNotEnabled()
        column(1).assertIsEnabled()
        rule.onNodeWithText("Red’s turn").assertIsDisplayed()
    }

    @Test fun doubleTapPlaysOnce() {
        rule.mainClock.autoAdvance = false
        column(2).performTouchInput { click(); advanceEventTime(60); click() }
        rule.mainClock.autoAdvance = true
        contains(2, "From the bottom: Red")
    }

    @Test fun twoFingersAtOncePlayOnce() {
        rule.onNodeWithTag("board").performTouchInput {
            down(1, percentOffset(0.2f, 0.5f))
            down(2, percentOffset(0.8f, 0.5f))
            up(1)
            up(2)
        }
        contains(1, "From the bottom: Red")
        contains(5, "Empty")
    }

    @Test fun startingOverAsksFirst() {
        rule.onNodeWithText("New game").assertIsNotEnabled()
        play(3)
        rule.onNodeWithText("New game").performClick()
        rule.onNodeWithText("Keep playing").performClick()
        contains(3, "From the bottom: Red")
        rule.onNodeWithText("New game").performClick()
        rule.onNodeWithText("Start over").performClick()
        contains(3, "Empty")
        rule.onNodeWithText("Red’s turn").assertIsDisplayed()
    }

    @Test fun newGameWhileTheLastDiscIsFalling() {
        play(0, 1, 0, 1, 0, 1)
        rule.mainClock.autoAdvance = false
        column(0).performClick()
        rule.mainClock.advanceTimeBy(80)
        rule.onNodeWithText("New game").performClick()
        rule.mainClock.advanceTimeBy(80)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        for (c in 0 until COLUMNS) contains(c, "Empty")
        rule.onAllNodesWithTag("win-line").assertCountEquals(0)
    }

    @Test fun survivesRecreationMidDrop() {
        play(3, 4)
        rule.mainClock.autoAdvance = false
        column(3).performClick()
        rule.mainClock.advanceTimeBy(80)
        rule.activityRule.scenario.recreate()
        rule.mainClock.autoAdvance = true
        contains(3, "From the bottom: Red, Red")
        contains(4, "From the bottom: Yellow")
        rule.onNodeWithText("Yellow’s turn").assertIsDisplayed()
    }

    @Test fun survivesRotationAfterAWin() {
        play(0, 1, 0, 1, 0, 1, 0)
        rule.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        Thread.sleep(2000)
        rule.waitForIdle()
        rule.onNodeWithText("Red wins!").assertIsDisplayed()
        rule.onNodeWithText("1 win").assertExists()
        rule.onNodeWithTag("win-line").assertExists()
        rule.onNodeWithTag("board").assertIsDisplayed()
    }

    private companion object {
        val DRAW = intArrayOf(
            5, 4, 5, 0, 6, 2, 4, 5, 5, 0, 4, 1, 1, 0, 4, 5, 6, 5, 3, 1, 1, 2, 2, 6, 2, 6, 6, 3, 6, 2, 0, 3, 0, 3, 3, 4, 3, 1, 4, 2, 1, 0,
        )
    }
}
