package io.github.nathanbland.passandplay.fourinarow

import androidx.compose.ui.test.assertIsDisplayed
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
class PopOutUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun bottomDiscPopsAndTheRestOfTheColumnDrops() {
        val match = rule.showGame(PopOut, 0, 1)
        rule.onNodeWithTag("column-0").performClick()
        assertEquals(listOf(0, 1, 0), match.moves)
        rule.onNodeWithContentDescription("Pop Yellow disc out of column 2").performClick()
        assertEquals(listOf(0, 1, 0, COLUMNS + 1), match.moves)
        rule.onNodeWithText("Red’s turn").assertIsDisplayed()
    }

    @Test fun opponentsBottomDiscMeansDrop() {
        val match = rule.showGame(PopOut, 0)
        rule.onNodeWithTag("pop-0").performClick()
        assertEquals(listOf(0, 0), match.moves)
    }
}
