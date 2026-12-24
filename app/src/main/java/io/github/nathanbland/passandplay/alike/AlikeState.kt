package io.github.nathanbland.passandplay.alike

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Position

/** The board is this many cells across and down. */
const val SIZE = 4
const val CELLS = SIZE * SIZE

/** One piece for every mix of the four traits. */
const val PIECES = 16

/**
 * The ways two pieces can differ. A piece is a number from 0 to 15 with one bit for each trait:
 * clear for large, light, round and solid; set for small, dark, square and hollow.
 */
enum class Trait {
    DARK, SQUARE, SMALL, HOLLOW;

    fun of(piece: Int): Boolean = piece and (1 shl ordinal) != 0
}

/** A trait and which of its two kinds, such as "dark" or "not dark". */
data class Quality(val trait: Trait, val set: Boolean)

/** The rows, columns and diagonals, as cells numbered in reading order. */
val LINES: List<List<Int>> =
    List(SIZE) { row -> List(SIZE) { row * SIZE + it } } +
        List(SIZE) { column -> List(SIZE) { it * SIZE + column } } +
        listOf(List(SIZE) { it * (SIZE + 1) }, List(SIZE) { (it + 1) * (SIZE - 1) })

/** What all of these pieces have in common. */
fun shared(pieces: List<Int>): List<Quality> = Trait.entries.mapNotNull { trait ->
    val set = trait.of(pieces.first())
    if (pieces.all { trait.of(it) == set }) Quality(trait, set) else null
}

/** The move that hands [piece] to the other player. */
fun give(piece: Int): Int = piece

/** The move that puts the piece in hand on [cell]. */
fun place(cell: Int): Int = PIECES + cell

/**
 * Four Alike. A turn is two moves: [place] the piece you were given, then [give] the other player
 * one of the pieces left. The game opens with a [give] alone.
 */
class AlikeState private constructor(
    override val first: Player,
    override val turn: Player,
    /** The piece on each cell, or null. */
    val board: List<Int?>,
    /** The piece [turn] has to place, or null when they have to choose one to give away. */
    val hand: Int?,
    val lastCell: Int?,
    override val outcome: Outcome,
    /** Every line that won, as cells. */
    val winningLines: List<List<Int>>,
) : Position<AlikeState> {
    constructor(first: Player) :
        this(first, first, List(CELLS) { null }, null, null, Outcome.InProgress, emptyList())

    fun canGive(piece: Int): Boolean =
        outcome == Outcome.InProgress && hand == null && piece in 0 until PIECES && piece !in board

    fun canPlace(cell: Int): Boolean =
        outcome == Outcome.InProgress && hand != null && cell in 0 until CELLS && board[cell] == null

    override fun play(move: Int): AlikeState? {
        if (canGive(move)) return AlikeState(first, turn.other, board, move, lastCell, outcome, winningLines)
        val cell = move - PIECES
        if (!canPlace(cell)) return null
        val next = board.toMutableList().also { it[cell] = hand }
        val lines = LINES.filter { line ->
            cell in line && line.all { next[it] != null } && shared(line.map { next[it]!! }).isNotEmpty()
        }
        val result = when {
            lines.isNotEmpty() -> Outcome.Win(turn)
            next.none { it == null } -> Outcome.Draw
            else -> Outcome.InProgress
        }
        // The same player carries on, to choose the next piece.
        return AlikeState(first, turn, next, null, cell, result, lines)
    }
}
