package io.github.nathanbland.passandplay

/** The two people playing. Which color or side each one has is up to the game. */
enum class Player {
    ONE, TWO;

    val other: Player get() = if (this == ONE) TWO else ONE
}

sealed interface Outcome {
    data object InProgress : Outcome
    data object Draw : Outcome
    data class Win(val player: Player) : Outcome
}

/**
 * An immutable position in a game: pure Kotlin, no Android. Every move is a single Int, encoded
 * however the game likes, so any game can be saved, restored and undone by replaying its moves.
 */
interface Position<S : Position<S>> {
    /** Who made the first move of this game. */
    val first: Player

    /** Who moves next. Meaningless once the game is over. */
    val turn: Player

    val outcome: Outcome

    /** The position after [move], or null if the move is illegal or the game is over. */
    fun play(move: Int): S?
}

val Position<*>.isOver: Boolean get() = outcome != Outcome.InProgress
