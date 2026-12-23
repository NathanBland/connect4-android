package io.github.nathanbland.passandplay.chess

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.nathanbland.passandplay.showGame
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChessUiTest {
    @get:Rule val rule = createComposeRule()

    private fun square(name: String) = (8 - name[1].digitToInt()) * SIZE + (name[0] - 'a')

    private fun moves(text: String) = text.split(" ").map {
        chessMove(square(it.substring(0, 2)), square(it.substring(2, 4)))
    }.toIntArray()

    private fun show(text: String = "") =
        rule.showGame(Chess, *if (text.isEmpty()) intArrayOf() else moves(text))

    private fun cell(name: String) = rule.onNodeWithTag("cell-${square(name)}")

    private fun tap(vararg names: String) = names.forEach { cell(it).performClick() }

    private fun says(name: String, state: String) =
        cell(name).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, state))

    @Test fun selectingAPieceAndATargetMovesIt() {
        val match = show()
        tap("e2")
        says("e2", "White pawn, selected")
        says("e4", "Empty, can move here")
        tap("e4")
        assertEquals(moves("e2e4").toList(), match.moves)
        says("e4", "White pawn, last move")
        rule.onNodeWithText("Black’s turn").assertIsDisplayed()
    }

    @Test fun tappingAnotherPieceChangesTheSelection() {
        val match = show()
        tap("e2", "d2")
        says("e2", "White pawn")
        says("d2", "White pawn, selected")
        tap("d4")
        assertEquals(moves("d2d4").toList(), match.moves)
    }

    @Test fun tappingTheSelectionOrElsewhereClearsIt() {
        val match = show()
        cell("e4").assertIsNotEnabled()
        tap("e2", "e2")
        cell("e4").assertIsNotEnabled()
        tap("e2", "e5")
        cell("e4").assertIsNotEnabled()
        says("e2", "White pawn")
        assertEquals(emptyList<Int>(), match.moves)
    }

    @Test fun onlyPiecesThatCanMoveAreEnabled() {
        show()
        cell("b1").assertIsEnabled()
        // Blocked, the other side's, and empty.
        for (name in listOf("a1", "c1", "e1", "e7", "e4")) cell(name).assertIsNotEnabled()
    }

    @Test fun aPinnedPieceIsDisabled() {
        show("d2d4 e7e6 b1c3 f8b4")
        cell("c3").assertIsNotEnabled()
        cell("g1").assertIsEnabled()
    }

    @Test fun castlingByTappingTheKingAndTwoSquaresAlong() {
        val match = show("e2e4 e7e5 g1f3 b8c6 f1c4 f8c5")
        tap("e1", "g1")
        assertEquals(moves("e1g1").single(), match.moves.last())
        says("g1", "White king, last move")
        says("f1", "White rook")
        says("h1", "Empty")
    }

    @Test fun promotionOffersFourPiecesAndCanBeDismissed() {
        val before = "a2a4 b7b5 a4b5 a7a6 b5a6 c8b7 a6b7 b8c6"
        val match = show(before)
        tap("b7", "a8")
        for (name in listOf("queen", "rook", "bishop", "knight")) {
            rule.onNodeWithContentDescription("Promote to $name").assertIsDisplayed()
        }
        cell("g1").assertIsNotEnabled()
        rule.onNodeWithTag("promote-cancel").performTouchInput { click(Offset(centerX, height * 0.1f)) }
        rule.onNodeWithTag("promote-q").assertDoesNotExist()
        assertEquals(moves(before).toList(), match.moves)
        says("b7", "White pawn")

        tap("b7", "a8")
        rule.onNodeWithTag("promote-n").performClick()
        assertEquals(chessMove(square("b7"), square("a8"), 4), match.moves.last())
        says("a8", "White knight, last move")
    }

    @Test fun undoForgetsTheSelection() {
        val match = show("e2e4 e7e5")
        tap("g1")
        rule.onNodeWithContentDescription("Undo").performClick()
        says("g1", "White knight")
        cell("f3").assertIsNotEnabled()
        assertEquals(moves("e2e4").toList(), match.moves)
    }

    @Test fun checkIsAnnounced() {
        show("e2e4 f7f5")
        tap("d1", "h5")
        rule.onNodeWithText("Check!").assertIsDisplayed()
        says("e8", "Black king, in check")
    }

    @Test fun checkmateWins() {
        show("e2e4 f7f6 d2d4 g7g5")
        tap("d1", "h5")
        rule.onNodeWithText("White wins!").assertIsDisplayed()
        rule.onNodeWithText("Checkmate").assertIsDisplayed()
        cell("e1").assertIsNotEnabled()
    }

    @Test fun stalemateIsADraw() {
        show(
            "e2e3 a7a5 d1h5 a8a6 h5a5 h7h5 h2h4 a6h6 a5c7 f7f6 c7d7 e8f7 d7b7 d8d3 b7b8 d3h7 b8c8 f7g6",
        )
        tap("c8", "e6")
        rule.onNodeWithText("It’s a draw").assertIsDisplayed()
        rule.onNodeWithText("Stalemate").assertIsDisplayed()
    }
}
