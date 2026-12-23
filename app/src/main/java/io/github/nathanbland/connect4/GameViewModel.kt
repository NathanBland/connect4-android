package io.github.nathanbland.connect4

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel

data class MatchState(
    val round: Int = 0,
    val game: Game = Game(),
    val wins: Map<Player, Int> = Player.entries.associateWith { 0 },
)

/** Holds the match and writes it to saved state, so it survives rotation and process death. */
class GameViewModel(
    private val saved: SavedStateHandle,
    private val now: () -> Long,
) : ViewModel() {

    // Found by reflection by the default ViewModel factory.
    @Suppress("unused")
    constructor(saved: SavedStateHandle) : this(saved, SystemClock::uptimeMillis)

    var state by mutableStateOf(restore())
        private set

    private var lockedUntil = 0L

    /**
     * Drops a disc for the current player. Returns false and changes nothing if the move is
     * illegal, or if the previous disc is still falling: otherwise a double tap, or two fingers
     * at once, would play the other person's turn for them.
     */
    fun drop(column: Int): Boolean {
        val time = now()
        if (time < lockedUntil) return false
        val game = state.game.drop(column) ?: return false
        val outcome = game.outcome
        val wins = if (outcome is Outcome.Win) {
            state.wins + (outcome.player to state.wins.getValue(outcome.player) + 1)
        } else {
            state.wins
        }
        val distance = ROWS - game.column(column).lastIndex
        lockedUntil = time + DropMotion.landMillis(distance).coerceAtLeast(MIN_LOCK_MILLIS)
        update(state.copy(game = game, wins = wins))
        return true
    }

    /**
     * Clears the board. The official rules swap who starts after each game; a game abandoned
     * part way does not count, so the same player starts again.
     */
    fun newGame() {
        val game = state.game
        if (game.moves.isEmpty()) return
        val first = if (game.isOver) game.firstPlayer.other else game.firstPlayer
        update(state.copy(round = state.round + 1, game = Game(first)))
    }

    private fun update(new: MatchState) {
        state = new
        saved[KEY_ROUND] = new.round
        saved[KEY_FIRST] = new.game.firstPlayer.ordinal
        saved[KEY_MOVES] = new.game.moves.toIntArray()
        saved[KEY_WINS] = Player.entries.map(new.wins::getValue).toIntArray()
    }

    private fun restore(): MatchState {
        val first = Player.entries.getOrNull(saved[KEY_FIRST] ?: 0) ?: Player.RED
        val moves = saved.get<IntArray>(KEY_MOVES)?.toList().orEmpty()
        val wins = saved.get<IntArray>(KEY_WINS)
        return MatchState(
            round = saved[KEY_ROUND] ?: 0,
            game = Game.replay(first, moves) ?: Game(first),
            wins = Player.entries.associateWith { wins?.getOrNull(it.ordinal) ?: 0 },
        )
    }

    companion object {
        const val MIN_LOCK_MILLIS = 250
        private const val KEY_ROUND = "round"
        private const val KEY_FIRST = "first"
        private const val KEY_MOVES = "moves"
        private const val KEY_WINS = "wins"
    }
}
