package io.github.nathanbland.passandplay.hex

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
import kotlin.math.cos
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class HexUiTest {
    @get:Rule val rule = createComposeRule()

    private fun cell(cell: Int) = rule.onNodeWithTag("cell-$cell")

    @Test fun tappingPlacesAStoneAndTakesTheCell() {
        val match = rule.showGame(Hex)
        rule.onNodeWithContentDescription("Row 5, column 5").performClick()
        assertEquals(listOf(40), match.moves)
        cell(40).assertIsNotEnabled().assert(hasStateDescription("Red stone, last move"))
        rule.onNodeWithText("Blue’s turn").assertIsDisplayed()
        rule.onNodeWithText("Place a stone, or swap sides").assertIsDisplayed()
    }

    @Test fun aTapPlaysTheHexagonUnderTheFinger() {
        val match = rule.showGame(Hex)
        // Just inside four of the six edges, whose middles are 15, 195, 255 and 75 degrees around.
        for ((cell, degrees) in listOf(40 to 15, 41 to 195, 31 to 255, 49 to 75)) {
            val angle = Math.toRadians(degrees.toDouble())
            val out = 0.45f / 1.115f
            cell(cell).performTouchInput {
                click(percentOffset(0.5f + out * cos(angle).toFloat(), 0.5f + out * sin(angle).toFloat()))
            }
        }
        assertEquals(listOf(40, 41, 31, 49), match.moves)
        // Just past the left edge of one hexagon, still inside its bounding square, is its neighbor.
        cell(60).performTouchInput { click(percentOffset(0.03f, 0.3f)) }
        assertEquals(listOf(40, 41, 31, 49, 59), match.moves)
    }

    @Test fun swapChangesSidesOnce() {
        val match = rule.showGame(Hex, 40)
        rule.onNodeWithTag("swap").performClick()
        assertEquals(listOf(40, SWAP), match.moves)
        assertEquals(Stone.RED, match.state.colorOf(Player.TWO))
        assertEquals(Player.ONE, match.state.turn)
        rule.onNodeWithTag("swap").assertDoesNotExist()
        rule.onNodeWithText("Blue’s turn").assertIsDisplayed()
        rule.onNodeWithText("Sides swapped").assertIsDisplayed()
        rule.onNodeWithContentDescription("Undo").performClick()
        rule.onNodeWithTag("swap").assertIsDisplayed()
    }

    @Test fun aChainWinsAndClosesTheBoard() {
        val moves = (0 until 8).flatMap { listOf(it * SIZE + 4, it * SIZE) }
        rule.showGame(Hex, *moves.toIntArray())
        cell(76).performClick()
        rule.onNodeWithText("Red wins!").assertIsDisplayed()
        rule.onNodeWithTag("win-line").assertExists()
        cell(1).assertIsNotEnabled()
    }
}
