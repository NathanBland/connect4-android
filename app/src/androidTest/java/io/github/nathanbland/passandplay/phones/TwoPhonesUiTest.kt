package io.github.nathanbland.passandplay.phones

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.nathanbland.passandplay.AppTheme
import io.github.nathanbland.passandplay.GAMES
import io.github.nathanbland.passandplay.GameScreen
import io.github.nathanbland.passandplay.Match
import io.github.nathanbland.passandplay.MatchStore
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.chess.chessMove
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class TwoPhonesUiTest {
    @get:Rule val rule = createComposeRule()

    private class MapStore : MatchStore {
        private val map = mutableMapOf<String, String>()
        override fun get(id: String) = map[id]
        override fun set(id: String, value: String) { map[id] = value }
    }

    private var time = 0L
    private fun session(host: Boolean, me: Player) = Session(host, me, GAMES, MapStore()) { time += 10_000; time }

    /** Shows player two's phone, joined directly to an unseen player one. */
    private val here = session(false, Player.TWO)
    private val there = session(true, Player.ONE)

    private fun Session.match(id: String) = matches.first { it.info.id == id }

    private fun show(id: String): Pair<Match<*>, Match<*>> {
        there.connect(here::receive)
        here.connect(there::receive)
        val mine = here.match(id)
        rule.setContent {
            AppTheme {
                GameScreen(mine, here) {}
                FavorDialog(here)
            }
        }
        return mine to there.match(id)
    }

    @Test fun boardFacesWhoeverHoldsThePhone() {
        val (mine, theirs) = show("chess")
        // Player two is black, whose back row is row 0.
        val top = rule.onNodeWithTag("cell-60").getBoundsInRoot()
        val bottom = rule.onNodeWithTag("cell-4").getBoundsInRoot()
        assertTrue(bottom.top > top.bottom)
        rule.runOnIdle { there.play(theirs, chessMove(52, 36)) }
        rule.onNodeWithText("Your turn").assertIsDisplayed()
        rule.onNodeWithTag("cell-12").performClick()
        rule.onNodeWithTag("cell-28").performClick()
        rule.waitForIdle()
        assertEquals(listOf(chessMove(52, 36), chessMove(12, 28)), theirs.moves)
        assertEquals(mine.moves, theirs.moves)
    }

    @Test fun mancalaTurnsToo() {
        val (mine, theirs) = show("mancala")
        rule.runOnIdle { there.play(theirs, 0) }
        rule.onNodeWithTag("pit-TWO-0").performClick()
        rule.waitForIdle()
        assertEquals(2, mine.moves.size)
        val own = rule.onNodeWithTag("pit-TWO-0").getBoundsInRoot()
        val opposite = rule.onNodeWithTag("pit-ONE-0").getBoundsInRoot()
        assertTrue(own.top >= opposite.bottom - 1.dp && own.left < opposite.left)
    }

    @Test fun tapsDoNothingOnTheOtherPlayersTurn() {
        val (mine, theirs) = show("four")
        rule.onNodeWithText("Red’s turn").assertIsDisplayed()
        rule.onNodeWithTag("not-your-turn").performClick()
        rule.waitForIdle()
        assertTrue(mine.moves.isEmpty())
        rule.runOnIdle { there.play(theirs, 3) }
        rule.onNodeWithTag("not-your-turn").assertDoesNotExist()
        rule.onNodeWithText("Yellow (you)").assertIsDisplayed()
    }

    @Test fun undoAsksTheOtherPlayer() {
        val (mine, theirs) = show("four")
        rule.runOnIdle { there.play(theirs, 3); there.undo(theirs) }
        rule.onNodeWithText("Allow an undo?").assertIsDisplayed()
        rule.onNodeWithText("Allow").performClick()
        rule.waitForIdle()
        assertTrue(mine.moves.isEmpty() && theirs.moves.isEmpty())

        rule.runOnIdle { there.play(theirs, 3); here.play(mine, 4) }
        rule.onNodeWithContentDescription("Undo").assertIsEnabled().performClick()
        rule.onNodeWithText("Waiting for an answer…").assertIsDisplayed()
        rule.onNodeWithContentDescription("Undo").assertIsNotEnabled()
        rule.runOnIdle { there.answer(false) }
        rule.onNodeWithText("The other player said no").assertIsDisplayed()
        assertEquals(2, mine.moves.size)
    }

    @Test fun lostConnectionIsShownAndBlocksPlay() {
        val (mine, theirs) = show("four")
        rule.runOnIdle { there.play(theirs, 3); here.disconnect() }
        rule.onNodeWithText("Connection lost. Reconnecting…").assertIsDisplayed()
        rule.onNodeWithTag("not-your-turn").performClick()
        rule.waitForIdle()
        assertEquals(1, mine.moves.size)
        rule.onNodeWithContentDescription("Undo").assertIsNotEnabled()
    }

    @Test fun winnerIsToldSo() {
        val (mine, theirs) = show("four")
        rule.runOnIdle {
            for (column in listOf(0, 1, 0, 1, 0, 1, 2, 1)) {
                if (theirs.state.turn == Player.ONE) there.play(theirs, column) else here.play(mine, column)
            }
        }
        rule.onNodeWithText("You win!").assertIsDisplayed()
        rule.onNodeWithText("New game").performClick()
        rule.waitForIdle()
        assertTrue(theirs.moves.isEmpty())
        assertEquals(1, theirs.wins(Player.TWO))
    }

    private class FakeRadio : Radio {
        override val name = "Test phone"
        override fun scan(): Flow<List<Phone>> = flowOf(listOf(Phone("Other phone", "x")))
        override suspend fun listen(): Pipe = awaitCancellation()
        override suspend fun dial(phone: Phone): Pipe = throw IOException()
    }

    private class FakeInternet : Internet {
        override suspend fun listen(code: String): Pipe = awaitCancellation()
        override suspend fun dial(code: String): Pipe = throw Unreachable(Problem.NO_SUCH_CODE)
    }

    private val scope = CoroutineScope(Dispatchers.Main)

    @After fun tearDown() = scope.cancel()

    @Test fun waitingAndFinding() {
        val phones = TwoPhones(FakeRadio(), FakeInternet(), GAMES, MapStore(), { 0 }, { "me" }, scope)
        rule.setContent {
            AppTheme {
                TwoPhonesScreen(phones, start = { waiting -> if (waiting) phones.waitForPhone() else phones.findPhones() })
            }
        }
        rule.runOnIdle { phones.open() }
        rule.onNodeWithText("Wait for the other phone").performClick()
        rule.onNodeWithText("Waiting for the other phone to find “Test phone”").assertIsDisplayed()
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithText("Find the other phone").performClick()
        rule.onNodeWithText("Other phone").performClick()
        rule.onNodeWithText("Couldn’t connect. Check that Bluetooth is on and the other phone is waiting, then try again.")
            .assertIsDisplayed()
        rule.runOnIdle { phones.notReady() }
        rule.onNodeWithText("Open settings").assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.runOnIdle { assertEquals(Stage.Off, phones.stage) }
    }

    @Test fun lobbyOpensGamesAndConfirmsLeaving() {
        there.connect(here::receive)
        here.connect(there::receive)
        val phones = TwoPhones(FakeRadio(), FakeInternet(), GAMES, MapStore(), { 0 }, { "me" }, scope)
        rule.setContent { AppTheme { Lobby(phones, Stage.Playing(here, "Other phone")) } }
        rule.onNodeWithText("Playing with Other phone").assertIsDisplayed()
        rule.onNodeWithTag("game-four").performClick()
        rule.runOnIdle { assertEquals("four", there.open?.info?.id) }
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Keep playing").performClick()
        rule.runOnIdle { here.disconnect() }
        rule.onNodeWithText("Connection lost. Reconnecting…").assertIsDisplayed()
        rule.onNodeWithTag("game-four").assertIsNotEnabled()
    }

    @Test fun codes() {
        val phones = TwoPhones(FakeRadio(), FakeInternet(), GAMES, MapStore(), { 0 }, { "me" }, scope)
        rule.setContent { AppTheme { TwoPhonesScreen(phones) } }
        rule.runOnIdle { phones.open() }
        rule.onNodeWithText("Get a code").performScrollTo().performClick()
        val code = rule.runOnIdle { (phones.stage as Stage.Inviting).code }
        rule.onNodeWithText(Code.show(code)).assertIsDisplayed()
        rule.onNodeWithText("Share the code").assertIsDisplayed()
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithText("Join").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithTag("code").performTextInput("abc-23d")
        rule.onNodeWithText("Join").performScrollTo().performClick()
        rule.onNodeWithText("Nobody is waiting with that code", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("abc-23d").assertExists()
    }

    @Test fun eachWayToConnectCanBeMissing() {
        val phones = TwoPhones(FakeRadio(), FakeInternet(), GAMES, MapStore(), { 0 }, { "me" }, scope)
        var bluetooth by mutableStateOf(true)
        rule.setContent { AppTheme { TwoPhonesScreen(phones, bluetooth, !bluetooth) } }
        rule.runOnIdle { phones.open() }
        rule.onNodeWithText("In the same room").assertIsDisplayed()
        rule.onNodeWithText("Over the internet").assertDoesNotExist()
        rule.runOnIdle { bluetooth = false }
        rule.onNodeWithText("In the same room").assertDoesNotExist()
        rule.onNodeWithText("Over the internet").assertIsDisplayed()
    }
}
