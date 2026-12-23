package io.github.nathanbland.passandplay.chess

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Position
import kotlin.math.abs

const val SIZE = 8
const val SQUARES = SIZE * SIZE

enum class Kind { PAWN, KNIGHT, BISHOP, ROOK, QUEEN, KING }

data class Piece(val kind: Kind, val white: Boolean)

/** One physical piece. The id stays with it as it moves, even through promotion. */
data class PlacedPiece(val id: Int, val piece: Piece, val square: Int)

/** Why a game ended. */
enum class End { CHECKMATE, STALEMATE, REPETITION, FIFTY_MOVES, MATERIAL }

/** What a pawn can become, in the order of the promotion part of a move: 1 is the first. */
val PROMOTIONS = listOf(Kind.QUEEN, Kind.ROOK, Kind.BISHOP, Kind.KNIGHT)

/**
 * A move is from + 64 * to + 4096 * promotion, where promotion is 0 for none or an index into
 * [PROMOTIONS] plus one. A square is row * 8 + column, with row 0 at the top: Black's back row.
 */
fun chessMove(from: Int, to: Int, promotion: Int = 0): Int = from + SQUARES * to + SQUARES * SQUARES * promotion

val Int.from: Int get() = this % SQUARES
val Int.to: Int get() = this / SQUARES % SQUARES
val Int.promotion: Int get() = this / (SQUARES * SQUARES)

internal const val WHITE_SHORT = 1
internal const val WHITE_LONG = 2
internal const val BLACK_SHORT = 4
internal const val BLACK_LONG = 8

/**
 * Chess under the FIDE Laws, with one difference: a threefold repetition and the 50-move rule, which
 * a player has to claim in tournament play, end the game here automatically. White is [first].
 */
class ChessState private constructor(
    override val first: Player,
    private val board: Array<Piece?>,
    private val ids: IntArray,
    private val whiteToMove: Boolean,
    private val castling: Int,
    /** The square a pawn has just skipped with a double step, or -1. */
    private val skipped: Int,
    /** Moves by either side since the last capture or pawn move. */
    private val quietPlies: Int,
    earlier: List<String>,
    val lastMove: Int?,
) : Position<ChessState> {
    /** A new game. */
    constructor(first: Player) : this(
        first, startBoard(), IntArray(SQUARES) { it }, true,
        WHITE_SHORT or WHITE_LONG or BLACK_SHORT or BLACK_LONG, -1, 0, emptyList(), null,
    )

    /** Any position, for tests. Castling rights without a king and rook at home are dropped. */
    internal constructor(
        first: Player,
        pieces: List<Piece?>,
        whiteToMove: Boolean,
        castling: Int,
        skipped: Int,
        quietPlies: Int,
    ) : this(
        first, pieces.toTypedArray(), IntArray(SQUARES) { it }, whiteToMove,
        castling and possibleCastling(pieces), skipped, quietPlies, emptyList(), null,
    )

    override val turn: Player get() = if (whiteToMove) first else first.other

    /** Whether the player to move is in check. */
    val inCheck: Boolean = attacked(board, kingSquare(whiteToMove), !whiteToMove)

    private val candidates: List<Int> = legal()

    /** Positions since the last capture or pawn move, which are the only ones that can recur. */
    private val history: List<String> = earlier + key()

    /** Null while the game goes on. */
    val end: End? = when {
        candidates.isEmpty() -> if (inCheck) End.CHECKMATE else End.STALEMATE
        cannotBeWon() -> End.MATERIAL
        quietPlies >= 100 -> End.FIFTY_MOVES
        history.count { it == history.last() } >= 3 -> End.REPETITION
        else -> null
    }

    override val outcome: Outcome = when (end) {
        null -> Outcome.InProgress
        End.CHECKMATE -> Outcome.Win(if (whiteToMove) first.other else first)
        else -> Outcome.Draw
    }

    val legalMoves: List<Int> = if (end == null) candidates else emptyList()

    operator fun get(square: Int): Piece? = board.getOrNull(square)

    val pieces: List<PlacedPiece>
        get() = (0 until SQUARES).mapNotNull { square -> board[square]?.let { PlacedPiece(ids[square], it, square) } }

    fun kingSquare(white: Boolean): Int = board.indexOfFirst { it?.kind == Kind.KING && it.white == white }

    override fun play(move: Int): ChessState? {
        if (move !in legalMoves) return null
        val from = move.from
        val to = move.to
        val piece = board[from]!!
        val pawn = piece.kind == Kind.PAWN
        val quiet = !pawn && board[to] == null
        val newIds = ids.copyOf()
        newIds[to] = ids[from]
        if (piece.kind == Kind.KING && abs(to - from) == 2) {
            newIds[(from + to) / 2] = ids[rookHome(from, to)]
        }
        return ChessState(
            first, moved(board, move, skipped), newIds, !whiteToMove,
            castling and rightsKept(from) and rightsKept(to),
            if (pawn && abs(to - from) == 2 * SIZE) (from + to) / 2 else -1,
            if (quiet) quietPlies + 1 else 0,
            if (quiet) history else emptyList(),
            move,
        )
    }

    private fun legal(): List<Int> {
        val moves = mutableListOf<Int>()
        for (from in 0 until SQUARES) {
            val piece = board[from] ?: continue
            if (piece.white != whiteToMove) continue
            when (piece.kind) {
                Kind.PAWN -> pawnMoves(from, moves)
                Kind.KNIGHT -> stepMoves(from, KNIGHT_STEPS, moves)
                Kind.BISHOP -> slideMoves(from, DIAGONALS, moves)
                Kind.ROOK -> slideMoves(from, STRAIGHTS, moves)
                Kind.QUEEN -> slideMoves(from, KING_STEPS, moves)
                Kind.KING -> {
                    stepMoves(from, KING_STEPS, moves)
                    castlingMoves(from, moves)
                }
            }
        }
        return moves.filter { move ->
            val after = moved(board, move, skipped)
            val king = if (board[move.from]!!.kind == Kind.KING) move.to else kingSquare(whiteToMove)
            !attacked(after, king, !whiteToMove)
        }
    }

    private fun pawnMoves(from: Int, moves: MutableList<Int>) {
        val forward = if (whiteToMove) -1 else 1
        val home = if (whiteToMove) 6 else 1
        fun add(to: Int) {
            if (to / SIZE == 0 || to / SIZE == SIZE - 1) {
                for (promotion in 1..PROMOTIONS.size) moves += chessMove(from, to, promotion)
            } else {
                moves += chessMove(from, to)
            }
        }
        val ahead = offset(from, forward, 0)
        if (ahead >= 0 && board[ahead] == null) {
            add(ahead)
            val two = offset(from, 2 * forward, 0)
            if (from / SIZE == home && board[two] == null) add(two)
        }
        for (side in intArrayOf(-1, 1)) {
            val to = offset(from, forward, side)
            if (to < 0) continue
            val target = board[to]
            if (target != null && target.white != whiteToMove || to == skipped) add(to)
        }
    }

    private fun stepMoves(from: Int, steps: List<Pair<Int, Int>>, moves: MutableList<Int>) {
        for ((rows, columns) in steps) {
            val to = offset(from, rows, columns)
            if (to >= 0 && board[to]?.white != whiteToMove) moves += chessMove(from, to)
        }
    }

    private fun slideMoves(from: Int, directions: List<Pair<Int, Int>>, moves: MutableList<Int>) {
        for ((rows, columns) in directions) {
            var to = offset(from, rows, columns)
            while (to >= 0 && board[to]?.white != whiteToMove) {
                moves += chessMove(from, to)
                if (board[to] != null) break
                to = offset(to, rows, columns)
            }
        }
    }

    /** The king may not castle out of, through or into check. Landing in check is caught by [legal]. */
    private fun castlingMoves(from: Int, moves: MutableList<Int>) {
        if (inCheck) return
        val short = if (whiteToMove) WHITE_SHORT else BLACK_SHORT
        val long = if (whiteToMove) WHITE_LONG else BLACK_LONG
        fun free(vararg steps: Int) = steps.all { board[from + it] == null }
        if (castling and short != 0 && free(1, 2) && !attacked(board, from + 1, !whiteToMove)) {
            moves += chessMove(from, from + 2)
        }
        if (castling and long != 0 && free(-1, -2, -3) && !attacked(board, from - 1, !whiteToMove)) {
            moves += chessMove(from, from - 2)
        }
    }

    /** What makes two positions the same for the repetition rule. */
    private fun key(): String = buildString {
        for (piece in board) {
            append(if (piece == null) '.' else 'a' + piece.kind.ordinal + if (piece.white) 0 else Kind.entries.size)
        }
        append(whiteToMove).append(castling)
        // En passant only makes a position different if the capture is actually legal.
        val enPassant = candidates.any { it.to == skipped && board[it.from]!!.kind == Kind.PAWN }
        if (enPassant) append(skipped)
    }

    /** King against king, one minor piece, or any number of bishops all on one square color. */
    private fun cannotBeWon(): Boolean {
        val others = (0 until SQUARES).filter { board[it] != null && board[it]!!.kind != Kind.KING }
        if (others.size == 1 && board[others[0]]!!.kind == Kind.KNIGHT) return true
        return others.all { board[it]!!.kind == Kind.BISHOP } &&
            others.map { (it / SIZE + it % SIZE) % 2 }.distinct().size <= 1
    }
}

private val STRAIGHTS = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
private val DIAGONALS = listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
private val KING_STEPS = STRAIGHTS + DIAGONALS
private val KNIGHT_STEPS = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)

/** The square that many rows and columns away, or -1 if it is off the board. */
private fun offset(square: Int, rows: Int, columns: Int): Int {
    val row = square / SIZE + rows
    val column = square % SIZE + columns
    return if (row in 0 until SIZE && column in 0 until SIZE) row * SIZE + column else -1
}

private fun attacked(board: Array<Piece?>, square: Int, byWhite: Boolean): Boolean {
    fun holds(at: Int, vararg kinds: Kind): Boolean {
        val piece = if (at >= 0) board[at] else null
        return piece != null && piece.white == byWhite && piece.kind in kinds
    }
    // A white pawn attacks up the board, so it stands a row below its target.
    val behind = if (byWhite) 1 else -1
    if (holds(offset(square, behind, -1), Kind.PAWN) || holds(offset(square, behind, 1), Kind.PAWN)) return true
    if (KNIGHT_STEPS.any { (r, c) -> holds(offset(square, r, c), Kind.KNIGHT) }) return true
    if (KING_STEPS.any { (r, c) -> holds(offset(square, r, c), Kind.KING) }) return true
    return KING_STEPS.any { (r, c) ->
        var at = offset(square, r, c)
        while (at >= 0 && board[at] == null) at = offset(at, r, c)
        holds(at, Kind.QUEEN, if (r == 0 || c == 0) Kind.ROOK else Kind.BISHOP)
    }
}

/** The board after a move that is already known to fit the piece making it. */
private fun moved(board: Array<Piece?>, move: Int, skipped: Int): Array<Piece?> {
    val from = move.from
    val to = move.to
    val piece = board[from]!!
    val after = board.copyOf()
    after[from] = null
    after[to] = if (move.promotion == 0) piece else Piece(PROMOTIONS[move.promotion - 1], piece.white)
    if (piece.kind == Kind.PAWN && to == skipped) after[from / SIZE * SIZE + to % SIZE] = null
    if (piece.kind == Kind.KING && abs(to - from) == 2) {
        val rook = rookHome(from, to)
        after[(from + to) / 2] = after[rook]
        after[rook] = null
    }
    return after
}

private fun rookHome(from: Int, to: Int) = from / SIZE * SIZE + if (to > from) SIZE - 1 else 0

/** The castling rights that survive a piece leaving or arriving on [square]. */
private fun rightsKept(square: Int): Int = when (square) {
    60 -> (WHITE_SHORT or WHITE_LONG).inv()
    63 -> WHITE_SHORT.inv()
    56 -> WHITE_LONG.inv()
    4 -> (BLACK_SHORT or BLACK_LONG).inv()
    7 -> BLACK_SHORT.inv()
    0 -> BLACK_LONG.inv()
    else -> -1
}

private fun possibleCastling(board: List<Piece?>): Int {
    fun home(row: Int, rookColumn: Int, white: Boolean) =
        board[row * SIZE + 4] == Piece(Kind.KING, white) && board[row * SIZE + rookColumn] == Piece(Kind.ROOK, white)
    var rights = 0
    if (home(7, 7, true)) rights = rights or WHITE_SHORT
    if (home(7, 0, true)) rights = rights or WHITE_LONG
    if (home(0, 7, false)) rights = rights or BLACK_SHORT
    if (home(0, 0, false)) rights = rights or BLACK_LONG
    return rights
}

private fun startBoard(): Array<Piece?> {
    val back = listOf(
        Kind.ROOK, Kind.KNIGHT, Kind.BISHOP, Kind.QUEEN, Kind.KING, Kind.BISHOP, Kind.KNIGHT, Kind.ROOK,
    )
    return Array(SQUARES) {
        val column = it % SIZE
        when (it / SIZE) {
            0 -> Piece(back[column], false)
            1 -> Piece(Kind.PAWN, false)
            6 -> Piece(Kind.PAWN, true)
            7 -> Piece(back[column], true)
            else -> null
        }
    }
}
