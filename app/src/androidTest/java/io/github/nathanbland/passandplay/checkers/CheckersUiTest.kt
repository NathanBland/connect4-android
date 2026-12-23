package io.github.nathanbland.passandplay.checkers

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
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.showGame
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CheckersUiTest {
    @get:Rule val rule = createComposeRule()

    private fun square(name: String) = (8 - (name[1] - '0')) * 8 + (name[0] - 'a')

    private fun move(from: String, to: String) = square(from) * 64 + square(to)

    private fun cell(name: String) = rule.onNodeWithTag("cell-${square(name)}")

    private fun tap(vararg names: String) = names.forEach { cell(it).performClick() }

    private fun assertContents(name: String, contents: String) {
        cell(name).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, contents))
    }

    /** The real game, but beginning from a position set up by hand, listed like "rc3 wd4". */
    private fun from(pieces: String, quiet: Int = 0): GameInfo<CheckersState> {
        val cells = CharArray(64) { '.' }
        for (piece in pieces.split(" ")) cells[square(piece.drop(1))] = piece[0]
        val rows = Array(8) { String(cells, it * 8, 8) }
        return with(Checkers) {
            GameInfo(
                id, title, summary, rules, icon, { CheckersState.at(it, it, *rows, quietTurns = quiet) }, side,
                aspectRatio, points, lockMillis, note, board,
            )
        }
    }

    @Test fun selectingAPieceShowsWhereItCanGo() {
        val match = rule.showGame(Checkers)
        rule.onNodeWithContentDescription("Row 6, column 3").assertIsEnabled()
        tap("c3")
        assertContents("c3", "Red man, selected")
        assertContents("b4", "Can move here")
        assertContents("d4", "Can move here")
        tap("d4")
        assertEquals(listOf(move("c3", "d4")), match.moves)
        rule.onNodeWithText("White’s turn").assertIsDisplayed()
        assertContents("b4", "Empty")
        cell("b4").assertIsNotEnabled()
    }

    @Test fun theSelectionCanBeChangedOrDropped() {
        val match = rule.showGame(Checkers)
        tap("c3", "g3")
        assertContents("b4", "Empty")
        assertContents("h4", "Can move here")
        tap("g3")
        assertContents("h4", "Empty")
        cell("h4").assertIsNotEnabled()
        tap("c3", "h4")
        assertContents("b4", "Empty")
        assertContents("c3", "Red man, can move")
        assertEquals(emptyList<Int>(), match.moves)
    }

    @Test fun piecesThatCannotMoveAndOpposingPiecesAreDisabled() {
        rule.showGame(Checkers)
        cell("a1").assertIsNotEnabled()
        cell("b6").assertIsNotEnabled()
        cell("d4").assertIsNotEnabled()
    }

    @Test fun aForcedJumpDisablesEverythingElse() {
        val match = rule.showGame(from("rc3 rg1 wd4 wh8"))
        rule.onNodeWithText("Red must jump").assertIsDisplayed()
        cell("g1").assertIsNotEnabled()
        tap("c3", "e5")
        assertEquals(listOf(move("c3", "e5")), match.moves)
        assertContents("d4", "Empty")
    }

    @Test fun aMultipleJumpKeepsThePieceSelected() {
        val match = rule.showGame(from("rc3 rg1 wd4 wf6 wa7"))
        tap("c3", "e5")
        rule.onNodeWithText("Keep jumping").assertIsDisplayed()
        rule.onNodeWithText("Red’s turn").assertIsDisplayed()
        assertContents("e5", "Red man, selected")
        cell("e5").assertIsNotEnabled()
        cell("g1").assertIsNotEnabled()
        assertContents("g7", "Can move here")
        tap("g7")
        assertEquals(listOf(move("c3", "e5"), move("e5", "g7")), match.moves)
        rule.onNodeWithText("White’s turn").assertIsDisplayed()
    }

    @Test fun undoPutsAJumpedPieceBack() {
        val match = rule.showGame(from("rc3 wd4 wh8"))
        tap("c3", "e5")
        rule.onNodeWithContentDescription("Undo").performClick()
        assertEquals(emptyList<Int>(), match.moves)
        assertContents("d4", "White man")
        assertContents("c3", "Red man, can move")
        assertContents("e5", "Empty")
    }

    @Test fun reachingTheFarRowMakesAKing() {
        rule.showGame(from("rc7 wh2"))
        tap("c7", "b8")
        assertContents("b8", "Red king")
    }

    @Test fun takingTheLastPieceWins() {
        rule.showGame(from("rc3 wd4"))
        tap("c3", "e5")
        rule.onNodeWithText("Red wins!").assertIsDisplayed()
        cell("e5").assertIsNotEnabled()
    }

    @Test fun fortyMovesEachWithoutProgressIsADraw() {
        rule.showGame(from("Ra1 Wh8", quiet = 79))
        tap("a1", "b2")
        rule.onNodeWithText("It’s a draw").assertIsDisplayed()
        rule.onNodeWithText("40 moves each with no progress").assertIsDisplayed()
    }
}
