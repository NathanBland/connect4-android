package io.github.nathanbland.connect4

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Checks that the board stays whole and usable at many window sizes. */
@RunWith(AndroidJUnit4::class)
class LayoutTest {
    @get:Rule val rule = createComposeRule()

    private fun show(width: Int, height: Int, fontScale: Float = 1f, minBoard: Int) {
        val state = MatchState(game = Game.replay(Player.RED, listOf(3, 3, 4))!!)
        rule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(width.dp, height.dp)) then
                    DeviceConfigurationOverride.FontScale(fontScale) then
                    // The test device's own bars would be scaled up with the forced size.
                    DeviceConfigurationOverride.WindowInsets(WindowInsetsCompat.CONSUMED),
            ) { Connect4Theme { GameScreen(state, { true }, {}) } }
        }
        val board = rule.onNodeWithTag("board").assertIsDisplayed().getBoundsInRoot()
        assertEquals(COLUMNS / ROWS.toFloat(), board.width / board.height, 0.02f)
        assertTrue("board is ${board.width} wide", board.width >= minBoard.dp)
        rule.onNodeWithText("Red").assertIsDisplayed()
        rule.onNodeWithText("Yellow").assertIsDisplayed()
        val button = rule.onNodeWithText("New game")
        if (width > height) button.performScrollTo()
        button.assertIsDisplayed()
        assertTrue(button.getBoundsInRoot().bottom <= rule.onNodeWithTag("screen").getBoundsInRoot().bottom)
    }

    @Test fun phone() = show(411, 891, minBoard = 360)
    @Test fun smallPhone() = show(320, 480, minBoard = 260)
    @Test fun smallPhoneHugeFont() = show(320, 568, fontScale = 2f, minBoard = 200)
    @Test fun phoneHugeFont() = show(411, 891, fontScale = 2f, minBoard = 360)
    @Test fun landscape() = show(891, 411, minBoard = 380)
    @Test fun landscapeHugeFont() = show(640, 320, fontScale = 2f, minBoard = 280)
    @Test fun splitScreen() = show(411, 400, minBoard = 200)
    @Test fun tablet() = show(800, 1280, minBoard = 640)
    @Test fun tabletLandscape() = show(1280, 800, minBoard = 640)

    @Test fun columnOneIsOnTheLeftInRightToLeftLanguages() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Connect4Theme { GameScreen(MatchState(), { true }, {}) }
            }
        }
        assertTrue(
            rule.onNodeWithTag("column-0").getBoundsInRoot().left <
                rule.onNodeWithTag("column-6").getBoundsInRoot().left,
        )
    }
}
