package io.github.nathanbland.passandplay

import android.content.Context
import android.content.pm.ActivityInfo
import android.view.KeyEvent
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.nathanbland.passandplay.fourinarow.COLUMNS
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Drives the real activity, with real saved matches, through the Four in a Row board. */
@RunWith(AndroidJUnit4::class)
class AppUiTest {
    @get:Rule val rule = createEmptyComposeRule()
    private lateinit var activity: ActivityScenario<MainActivity>

    @Before fun launchClean() {
        InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences(AppViewModel.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        activity = ActivityScenario.launch(MainActivity::class.java)
    }

    @After fun close() = activity.close()

    private fun pressBack() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        rule.waitForIdle()
    }

    private fun openFour() = rule.onNodeWithTag("game-four").performClick()
    private fun column(index: Int) = rule.onNodeWithTag("column-$index")
    private fun contains(index: Int, text: String) = column(index).assert(hasStateDescription(text))

    private fun play(vararg columns: Int) = columns.forEach {
        column(it).performClick()
        rule.waitForIdle()
        // The tap lock follows real time, not the test clock.
        Thread.sleep(400)
    }

    @Test fun everyGameOpensExplainsItselfAndGoesBack() {
        for (game in GAMES) {
            rule.onNodeWithTag("home").performScrollToNode(hasTestTag("game-${game.id}"))
            rule.onNodeWithTag("game-${game.id}").performClick()
            rule.onNodeWithTag("board").assertIsDisplayed()
            rule.onNodeWithContentDescription("How to play").performClick()
            rule.onNodeWithTag("rules").assertIsDisplayed()
            pressBack()
            rule.onNodeWithTag("rules").assertDoesNotExist()
            pressBack()
            rule.onNodeWithTag("home").assertIsDisplayed()
        }
    }

    @Test fun twoPhonesIsOnlyAnOfferAfterTheGames() {
        // The usual way to play comes first and asks for nothing.
        rule.onNodeWithTag("game-four").assertIsDisplayed()
        rule.onNodeWithTag("home").performScrollToNode(hasTestTag("two-phones-offer"))
        rule.onNodeWithTag("two-phones-offer").performClick()
        rule.onNodeWithTag("two-phones").assertIsDisplayed()
        activity.recreate()
        rule.onNodeWithTag("two-phones").assertIsDisplayed()
        pressBack()
        rule.onNodeWithTag("home").assertIsDisplayed()
    }

    @Test fun winEndsTheGameAndTheOtherPlayerStartsNext() {
        openFour()
        play(0, 1, 0, 1, 0, 1, 0)
        rule.onNodeWithText("Red wins!").assertIsDisplayed()
        rule.onNodeWithText("1 win").assertExists()
        rule.onNodeWithTag("win-line").assertExists()
        rule.onNodeWithContentDescription("Undo").assertIsNotEnabled()
        for (c in 0 until COLUMNS) column(c).assertIsNotEnabled()

        rule.onNodeWithText("New game").performClick()
        rule.onNodeWithText("Yellow’s turn").assertIsDisplayed()
        rule.onAllNodesWithTag("win-line").assertCountEquals(0)
        for (c in 0 until COLUMNS) contains(c, "Empty")
    }

    @Test fun fullColumnIsDisabled() {
        openFour()
        play(0, 0, 0, 0, 0, 0)
        column(0).assertIsNotEnabled()
        column(1).assertIsEnabled()
        rule.onNodeWithText("Red’s turn").assertIsDisplayed()
    }

    @Test fun doubleTapPlaysOnce() {
        openFour()
        column(2).performTouchInput { click(); advanceEventTime(60); click() }
        contains(2, "From the bottom: Red")
    }

    @Test fun twoFingersAtOncePlayOnce() {
        openFour()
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
        openFour()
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

    @Test fun undoTakesBackAMove() {
        openFour()
        play(3, 3)
        rule.onNodeWithContentDescription("Undo").performClick()
        contains(3, "From the bottom: Red")
        rule.onNodeWithText("Yellow’s turn").assertIsDisplayed()
        play(3)
        contains(3, "From the bottom: Red, Yellow")
    }

    @Test fun newGameWhileTheLastDiscIsFalling() {
        openFour()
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
        openFour()
        play(3, 4)
        rule.mainClock.autoAdvance = false
        column(3).performClick()
        rule.mainClock.advanceTimeBy(80)
        activity.recreate()
        rule.mainClock.autoAdvance = true
        contains(3, "From the bottom: Red, Red")
        rule.onNodeWithText("Yellow’s turn").assertIsDisplayed()
    }

    @Test fun matchIsStillThereAfterClosingTheApp() {
        openFour()
        play(3, 4)
        activity.close()
        activity = ActivityScenario.launch(MainActivity::class.java)
        rule.onNodeWithText("Game in progress").assertIsDisplayed()
        openFour()
        contains(4, "From the bottom: Yellow")
    }

    @Test fun survivesRotationAfterAWin() {
        openFour()
        play(0, 1, 0, 1, 0, 1, 0)
        activity.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        Thread.sleep(2000)
        rule.waitForIdle()
        rule.onNodeWithText("Red wins!").assertIsDisplayed()
        rule.onNodeWithTag("win-line").assertExists()
        rule.onNodeWithTag("board").assertIsDisplayed()
    }
}
