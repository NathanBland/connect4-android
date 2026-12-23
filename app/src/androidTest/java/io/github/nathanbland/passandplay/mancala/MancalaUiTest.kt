package io.github.nathanbland.passandplay.mancala

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.showGame
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MancalaUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun tappingAPitSowsItAndOnlyYourOwnAreEnabled() {
        val match = rule.showGame(Mancala)
        rule.onNodeWithTag("pit-TWO-0").assertIsNotEnabled()
        rule.onNodeWithTag("pit-ONE-0").assertIsEnabled().performClick()
        assertEquals(listOf(0), match.moves)
        rule.onNodeWithTag("pit-ONE-1").assertIsNotEnabled()
        rule.onNodeWithTag("pit-TWO-0").assertIsEnabled()
        rule.onNodeWithText("Blue’s turn").assertIsDisplayed()
    }

    @Test fun endingInTheStoreGoesAgain() {
        val match = rule.showGame(Mancala)
        rule.onNodeWithTag("pit-ONE-2").performClick()
        rule.onNodeWithText("Red goes again").assertIsDisplayed()
        rule.onNodeWithTag("points-ONE", useUnmergedTree = true).assertTextEquals("1")
        rule.onNodeWithTag("pit-ONE-2").assertIsNotEnabled()
        assertEquals(listOf(2), match.moves)
    }

    @Test fun finishedGameShowsTheResultAndDisablesEveryPit() {
        // Always sow the first pit that has seeds, stopping one move short of the end.
        val moves = buildList {
            var state = MancalaState(Player.ONE)
            while (true) {
                val move = (0..5).first(state::canSow)
                state = state.play(move)!!
                add(move)
                if (state.outcome != Outcome.InProgress) break
            }
        }
        val match = rule.showGame(Mancala, *moves.dropLast(1).toIntArray())
        rule.onNodeWithTag("pit-${match.state.turn}-${moves.last()}").performClick()
        val outcome = match.state.outcome
        val text = if (outcome is Outcome.Win) {
            if (outcome.player == Player.ONE) "Red wins!" else "Blue wins!"
        } else {
            "It’s a draw"
        }
        rule.onNodeWithText(text).assertIsDisplayed()
        for (player in Player.entries) for (pit in 0..5) rule.onNodeWithTag("pit-$player-$pit").assertIsNotEnabled()
    }
}
