package io.github.nathanbland.passandplay

import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope

/** How one player appears in one game: a name such as "Red", and their piece. */
class Side(@param:StringRes val name: Int, val drawPiece: DrawScope.(radius: Float) -> Unit)

/** Everything the app needs to list, play and explain one game. */
class GameInfo<S : Position<S>>(
    /** Key for saved matches. Never change it once released. */
    val id: String,
    @param:StringRes val title: Int,
    /** One short line for the home screen. */
    @param:StringRes val summary: Int,
    /** "How to play": the goal first, then one rule per item. */
    @param:ArrayRes val rules: Int,
    /** Small square artwork for the home screen. */
    val icon: DrawScope.() -> Unit,
    /** A new game with the given player moving first. */
    val start: (first: Player) -> S,
    /** Which side a player has. Games where a color always starts can derive it from `first`. */
    val side: (S, Player) -> Side,
    /** Width divided by height of the board. */
    val aspectRatio: Float = 1f,
    /** Points shown on the player cards, for games that are scored. */
    val points: ((S, Player) -> Int)? = null,
    /** How long to ignore taps after a move, so a double tap can't play the other person's turn. */
    val lockMillis: (S) -> Int = { MIN_LOCK_MILLIS },
    /** An extra status line, such as "Check!", or null. */
    val note: @Composable (S) -> String? = { null },
    /**
     * Draws the board and handles taps. [round][Match.round] changes when a new game starts.
     * `onMove` returns false if the move was not accepted.
     */
    val board: @Composable (state: S, round: Int, onMove: (Int) -> Boolean, modifier: Modifier) -> Unit,
) {
    fun match(store: MatchStore, now: () -> Long): Match<S> = Match(this, store, now)

    companion object {
        const val MIN_LOCK_MILLIS = 250
    }
}
