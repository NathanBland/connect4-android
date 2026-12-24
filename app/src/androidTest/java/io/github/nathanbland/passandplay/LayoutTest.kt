package io.github.nathanbland.passandplay

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.LayoutDirection
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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

/** Checks that every game stays whole and usable at many window sizes. */
@RunWith(AndroidJUnit4::class)
class LayoutTest {
    @get:Rule val rule = createComposeRule()

    /** [minBoard] is the least acceptable board width for a square board. */
    private fun check(
        width: Int, height: Int, fontScale: Float = 1f, minBoard: Int,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) {
        val store = object : MatchStore {
            override fun get(id: String): String? = null
            override fun set(id: String, value: String) = Unit
        }
        var match: Match<*> by mutableStateOf(GAMES.first().match(store) { 0 })
        rule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(width.dp, height.dp)) then
                    DeviceConfigurationOverride.FontScale(fontScale) then
                    DeviceConfigurationOverride.LayoutDirection(direction) then
                    // The test device's own bars would be scaled up with the forced size.
                    DeviceConfigurationOverride.WindowInsets(WindowInsetsCompat.CONSUMED),
            ) { AppTheme { key(match) { GameScreen(match, onBack = {}) } } }
        }
        for (game in GAMES) {
            match = game.match(store) { 0 }
            rule.waitForIdle()
            val screen = rule.onNodeWithTag("screen").getBoundsInRoot()
            val board = rule.onNodeWithTag("board").assertIsDisplayed().getBoundsInRoot()
            assertEquals(game.id, game.aspectRatio, board.width / board.height, 0.03f)
            val least = (minBoard * minOf(1f, game.aspectRatio)).dp
            assertTrue("${game.id} board is ${board.width} wide", board.width >= least)
            for (text in listOf("Undo", "How to play", "Back to all games")) {
                val button = rule.onNodeWithContentDescription(text)
                if (width > height) button.performScrollTo()
                button.assertIsDisplayed()
            }
            val button = rule.onNodeWithText("New game")
            if (width > height) button.performScrollTo()
            button.assertIsDisplayed()
            assertTrue(game.id, button.getBoundsInRoot().run { bottom <= screen.bottom && right <= screen.right })
        }
    }

    @Test fun phone() = check(411, 891, minBoard = 360)
    @Test fun smallPhone() = check(320, 480, minBoard = 220)
    @Test fun smallPhoneHugeFont() = check(320, 568, fontScale = 2f, minBoard = 200)
    @Test fun phoneHugeFont() = check(411, 891, fontScale = 2f, minBoard = 360)
    @Test fun landscape() = check(891, 411, minBoard = 360)
    @Test fun landscapeHugeFont() = check(640, 320, fontScale = 2f, minBoard = 270)
    @Test fun splitScreen() = check(411, 400, minBoard = 200)
    @Test fun tablet() = check(800, 1280, minBoard = 640)
    @Test fun tabletLandscape() = check(1280, 800, minBoard = 640)
    @Test fun rightToLeft() = check(411, 891, minBoard = 360, direction = LayoutDirection.Rtl)

    /** Tall enough to show the whole list at once. */
    private fun checkHome(width: Int, columns: Int, fontScale: Float = 1f) {
        val store = object : MatchStore {
            override fun get(id: String): String? = null
            override fun set(id: String, value: String) = Unit
        }
        rule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(width.dp, 3000.dp)) then
                    DeviceConfigurationOverride.FontScale(fontScale) then
                    DeviceConfigurationOverride.WindowInsets(WindowInsetsCompat.CONSUMED),
            ) { AppTheme { HomeScreen(GAMES.map { game -> game.match(store) { 0 } }, onOpen = {}) } }
        }
        val rows = GAMES.map { rule.onNodeWithTag("game-${it.id}").getBoundsInRoot() }.chunked(columns)
        for (row in rows) {
            for (card in row) {
                assertEquals(row[0].top.value, card.top.value, 1f)
                assertEquals(row[0].bottom.value, card.bottom.value, 1f)
                assertEquals(rows[0][0].width.value, card.width.value, 1f)
            }
        }
    }

    @Test fun homeOnPhone() = checkHome(390, columns = 2)
    @Test fun homeOnPhoneHugeFont() = checkHome(390, columns = 2, fontScale = 2f)
    @Test fun homeOnTinyPhone() = checkHome(320, columns = 1)
    @Test fun homeOnTablet() = checkHome(800, columns = 4)
}
