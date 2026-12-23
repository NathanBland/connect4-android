package io.github.nathanbland.passandplay

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** Where matches are kept between launches, one string per game. */
interface MatchStore {
    operator fun get(id: String): String?
    operator fun set(id: String, value: String)
}

/** A run of games between two people: the current position, its history, and the win count. */
@Stable
class Match<S : Position<S>>(
    val info: GameInfo<S>,
    private val store: MatchStore,
    private val now: () -> Long,
) {
    private data class Snapshot<S>(val round: Int, val state: S, val moves: List<Int>, val wins: List<Int>)

    private var snapshot by mutableStateOf(restore())
    private var lockedUntil = 0L

    val state: S get() = snapshot.state
    val round: Int get() = snapshot.round
    val moves: List<Int> get() = snapshot.moves
    val canUndo: Boolean get() = moves.isNotEmpty() && !state.isOver
    val inProgress: Boolean get() = moves.isNotEmpty() && !state.isOver

    fun wins(player: Player): Int = snapshot.wins[player.ordinal]
    fun side(player: Player): Side = info.side(state, player)
    fun points(player: Player): Int? = info.points?.invoke(state, player)

    /**
     * Plays a move for whoever's turn it is. Returns false and changes nothing if it is illegal, or
     * if the last move is still settling: otherwise a double tap, or two fingers at once, would
     * play the other person's turn for them.
     */
    fun play(move: Int): Boolean {
        val time = now()
        if (time < lockedUntil) return false
        val next = state.play(move) ?: return false
        val winner = (next.outcome as? Outcome.Win)?.player
        val wins = snapshot.wins.mapIndexed { i, n -> if (i == winner?.ordinal) n + 1 else n }
        lockedUntil = time + info.lockMillis(next)
        update(snapshot.copy(state = next, moves = moves + move, wins = wins))
        return true
    }

    /** Takes back the last move. A finished game stays finished. */
    fun undo() {
        if (!canUndo) return
        val earlier = moves.dropLast(1)
        update(snapshot.copy(state = replay(state.first, earlier)!!, moves = earlier))
    }

    /**
     * Clears the board. The other player starts next; a game abandoned part way does not count, so
     * then the same player starts again.
     */
    fun newGame() {
        if (moves.isEmpty()) return
        val first = if (state.isOver) state.first.other else state.first
        lockedUntil = now() + GameInfo.MIN_LOCK_MILLIS
        update(snapshot.copy(round = round + 1, state = info.start(first), moves = emptyList()))
    }

    @Composable
    fun Board(modifier: Modifier) {
        val haptics = LocalHapticFeedback.current
        val onMove = { move: Int ->
            play(move).also { if (it) haptics.performHapticFeedback(HapticFeedbackType.ContextClick) }
        }
        info.board(state, round, onMove, modifier)
    }

    @Composable
    fun note(): String? = info.note(state)

    private fun replay(first: Player, moves: List<Int>): S? =
        moves.fold(info.start(first) as S?) { state, move -> state?.play(move) }

    private fun update(new: Snapshot<S>) {
        snapshot = new
        store[info.id] = listOf(
            listOf(new.state.first.ordinal), new.wins, new.moves,
        ).joinToString(";") { it.joinToString(",") }
    }

    /** Anything missing or corrupt falls back to a fresh game. */
    private fun restore(): Snapshot<S> {
        val saved = store[info.id].orEmpty().split(";")
            .map { part -> part.split(",").mapNotNull(String::toIntOrNull) }
        val first = Player.entries.getOrNull(saved[0].firstOrNull() ?: 0) ?: Player.ONE
        val wins = saved.getOrNull(1)?.takeIf { it.size == 2 && it.all { n -> n >= 0 } } ?: listOf(0, 0)
        val moves = saved.getOrNull(2).orEmpty()
        val state = replay(first, moves)
        return if (state == null) {
            Snapshot(0, info.start(first), emptyList(), wins)
        } else {
            Snapshot(0, state, moves, wins)
        }
    }
}
