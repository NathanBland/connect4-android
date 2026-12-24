package io.github.nathanbland.passandplay.morris

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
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

/** Points are numbered row by row from the top: 0, 1 and 2 are the top of the outer square. */
@RunWith(AndroidJUnit4::class)
class MorrisUiTest {
    @get:Rule val rule = createComposeRule()

    private fun cell(point: Int) = rule.onNodeWithTag("cell-$point")

    private fun tap(vararg points: Int) = points.forEach { cell(it).performClick() }

    private fun assertContents(point: Int, contents: String) {
        cell(point).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, contents))
    }

    private fun place(vararg points: Int) = points.map { moveOf(HAND, it) }.toIntArray()

    /** All eighteen men placed without a mill; white's turn. */
    private val placed = place(0, 2, 1, 4, 5, 3, 7, 8, 9, 6, 11, 10, 14, 12, 15, 16, 20, 19)

    @Test fun tappingAnEmptyPointPlacesAMan() {
        val match = rule.showGame(Morris)
        rule.onNodeWithContentDescription("Row 1, column 1").assertIsEnabled()
        rule.onNodeWithText("Place a man, 9 in hand").assertIsDisplayed()
        tap(0)
        assertEquals(listOf(moveOf(HAND, 0)), match.moves)
        assertContents(0, "White man")
        cell(0).assertIsNotEnabled()
        rule.onNodeWithText("Black’s turn").assertIsDisplayed()
        assertContents(1, "Can place here")
    }

    @Test fun aMillLetsTheSamePlayerRemoveAMan() {
        val match = rule.showGame(Morris, *place(0, 3, 1, 4))
        tap(2)
        rule.onNodeWithText("Mill! Remove a Black man").assertIsDisplayed()
        rule.onNodeWithText("White’s turn").assertIsDisplayed()
        assertContents(3, "Black man, can be removed")
        cell(0).assertIsNotEnabled()
        cell(5).assertIsNotEnabled()
        tap(3)
        rule.onNodeWithText("Black’s turn").assertIsDisplayed()
        assertContents(3, "Can place here")
        rule.onNodeWithContentDescription("Undo").performClick()
        assertContents(3, "Black man, can be removed")
        assertEquals(5, match.moves.size)
    }

    @Test fun aSelectedManShowsWhereItCanGoAndCanBePutDown() {
        val match = rule.showGame(Morris, *placed)
        // 14 is on the right of the outer square, with 13 and 23 empty beside it.
        assertContents(14, "White man, can move")
        tap(14)
        assertContents(14, "White man, selected")
        assertContents(13, "Can move here")
        assertContents(23, "Can move here")
        tap(14)
        assertContents(13, "Empty")
        cell(13).assertIsNotEnabled()
        tap(14, 23)
        assertEquals(moveOf(14, 23), match.moves.last())
        assertContents(14, "Empty")
        assertContents(23, "White man")
    }
}
