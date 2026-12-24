package io.github.nathanbland.passandplay.walls

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.nathanbland.passandplay.showGame
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WallsUiTest {
    @get:Rule val rule = createComposeRule()

    private fun tap(tag: String) = rule.onNodeWithTag(tag).performClick()

    /** Touches the board where the middle of a wall at this spot would be. */
    private fun touch(row: Int, column: Int) = rule.onNodeWithTag("wall-area").performTouchInput {
        click(Offset(width * (column + 1) / 9f, height * (row + 1) / 9f))
    }

    @Test fun oneTapMovesThePawn() {
        val match = rule.showGame(WallRace)
        rule.onNodeWithTag("square-58").assertIsNotEnabled()
        rule.onNodeWithTag("square-67").assertIsEnabled().performClick()
        assertEquals(listOf(67), match.moves)
        rule.onNodeWithText("Blue’s turn").assertIsDisplayed()
    }

    @Test fun aWallIsPreviewedTurnedAndThenPlaced() {
        val match = rule.showGame(WallRace)
        tap("add-wall")
        rule.onNodeWithTag("place-wall").assertIsNotEnabled()
        touch(2, 5)
        assertEquals(emptyList<Int>(), match.moves)
        // The same spot again turns it.
        touch(2, 5)
        tap("place-wall")
        assertEquals(listOf(Wall(false, 2, 5).move), match.moves)
        rule.onNodeWithContentDescription("Wall right of column 6, rows 3, 4").assertExists()
        rule.onNodeWithContentDescription("Red has 9 walls left").assertExists()
        rule.onNodeWithTag("points-ONE", useUnmergedTree = true).assertTextEquals("9")
        rule.onNodeWithTag("add-wall").assertIsDisplayed()
    }

    @Test fun slidingMovesThePreviewWithoutTurningIt() {
        val match = rule.showGame(WallRace)
        tap("add-wall")
        rule.onNodeWithTag("wall-area").performTouchInput {
            down(Offset(width * 2 / 9f, height * 2 / 9f))
            moveTo(Offset(width * 5 / 9f, height * 6 / 9f))
            up()
        }
        tap("place-wall")
        assertEquals(listOf(Wall(true, 5, 4).move), match.moves)
    }

    @Test fun aWallThatDoesNotFitSaysWhy() {
        val match = rule.showGame(WallRace, Wall(true, 3, 3).move)
        tap("add-wall")
        touch(3, 4)
        rule.onNodeWithText("Overlaps a wall").assertIsDisplayed()
        rule.onNodeWithTag("place-wall").assertIsNotEnabled()
        tap("turn-wall")
        rule.onNodeWithTag("place-wall").assertIsEnabled()
        touch(3, 3)
        rule.onNodeWithText("Crosses a wall").assertIsDisplayed()
        tap("cancel-wall")
        tap("square-13")
        assertEquals(listOf(Wall(true, 3, 3).move, 13), match.moves)
    }

    @Test fun aScreenReaderCanPlaceAWall() {
        val match = rule.showGame(WallRace)
        tap("add-wall")
        rule.onNodeWithContentDescription("Wall spot below row 2, right of column 3")
            .performSemanticsAction(SemanticsActions.OnClick)
        tap("place-wall")
        assertEquals(listOf(Wall(true, 1, 2).move), match.moves)
    }

    @Test fun aWinEndsTheGame() {
        val match = rule.showGame(WallRace, 67, 3, 58, 2, 49, 3, 40, 2, 31, 3, 22, 2, 13, 3)
        tap("square-4")
        assertEquals(15, match.moves.size)
        rule.onNodeWithText("Red wins!").assertIsDisplayed()
        rule.onNodeWithTag("add-wall").assertIsNotEnabled()
    }
}
