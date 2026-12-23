package io.github.nathanbland.passandplay.reversi

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Position

const val SIZE = 8
const val SQUARES = SIZE * SIZE

/**
 * Reversi. A move is the square to place a disc on, row * 8 + column with row 0 at the top. Whoever
 * is [first] plays black. A player with no legal move is skipped as part of the previous move.
 */
class ReversiState private constructor(
    override val first: Player,
    override val turn: Player,
    /** Bit sets of the squares each color holds, bit n being square n. */
    private val black: Long,
    private val white: Long,
    /** The square the last move placed a disc on. */
    val last: Int?,
    /** The discs the last move turned over. */
    private val flipped: Long,
    /** Whether the last move left the other player with no legal move. */
    val passed: Boolean,
    override val outcome: Outcome,
    private val legal: Long,
) : Position<ReversiState> {
    constructor(first: Player) : this(
        first, first, bit(28) or bit(35), bit(27) or bit(36), null, 0L, false, Outcome.InProgress,
        legalMoves(bit(28) or bit(35), bit(27) or bit(36)),
    )

    /** Who holds the disc on [square], or null if it is empty. */
    operator fun get(square: Int): Player? = when {
        black has square -> first
        white has square -> first.other
        else -> null
    }

    fun count(player: Player): Int = (if (player == first) black else white).countOneBits()

    fun isLegal(move: Int): Boolean = legal has move

    fun wasFlipped(square: Int): Boolean = flipped has square

    override fun play(move: Int): ReversiState? {
        if (!isLegal(move)) return null
        val own = if (turn == first) black else white
        val other = if (turn == first) white else black
        val turned = flips(own, other, move)
        val newOwn = own or turned or bit(move)
        val newOther = other and turned.inv()
        val newBlack = if (turn == first) newOwn else newOther
        val newWhite = if (turn == first) newOther else newOwn

        var next = turn.other
        var moves = legalMoves(newOther, newOwn)
        var skipped = false
        if (moves == 0L) {
            moves = legalMoves(newOwn, newOther)
            next = turn
            skipped = moves != 0L
        }
        val outcome = if (moves != 0L) {
            Outcome.InProgress
        } else {
            val lead = newBlack.countOneBits() - newWhite.countOneBits()
            when {
                lead > 0 -> Outcome.Win(first)
                lead < 0 -> Outcome.Win(first.other)
                else -> Outcome.Draw
            }
        }
        return ReversiState(first, next, newBlack, newWhite, move, turned, skipped, outcome, moves)
    }
}

private const val NOT_LEFT = -0x0101010101010102L // every column but 0
private const val NOT_RIGHT = 0x7F7F7F7F7F7F7F7FL // every column but 7

private fun bit(square: Int) = 1L shl square

private infix fun Long.has(square: Int) = square in 0 until SQUARES && this and bit(square) != 0L

/** Moves every square of [set] one step in [direction], dropping those that leave the board. */
private fun step(set: Long, direction: Int): Long = when (direction) {
    0 -> (set shl 1) and NOT_LEFT
    1 -> (set ushr 1) and NOT_RIGHT
    2 -> set shl 8
    3 -> set ushr 8
    4 -> (set shl 9) and NOT_LEFT
    5 -> (set ushr 9) and NOT_RIGHT
    6 -> (set shl 7) and NOT_RIGHT
    else -> (set ushr 7) and NOT_LEFT
}

private fun legalMoves(own: Long, other: Long): Long {
    var moves = 0L
    for (direction in 0 until 8) {
        var run = step(own, direction) and other
        repeat(SIZE - 3) { run = run or (step(run, direction) and other) }
        moves = moves or step(run, direction)
    }
    return moves and (own or other).inv()
}

private fun flips(own: Long, other: Long, move: Int): Long {
    var turned = 0L
    for (direction in 0 until 8) {
        var line = 0L
        var next = step(bit(move), direction)
        while (next and other != 0L) {
            line = line or next
            next = step(next, direction)
        }
        if (next and own != 0L) turned = turned or line
    }
    return turned
}
