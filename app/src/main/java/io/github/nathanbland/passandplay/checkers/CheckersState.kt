package io.github.nathanbland.passandplay.checkers

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Position
import io.github.nathanbland.passandplay.isOver
import kotlin.math.abs

const val SIZE = 8
const val SQUARES = SIZE * SIZE

/** Turns in a row without a capture or a man moving that draw the game: 40 for each side. */
const val QUIET_LIMIT = 80
const val REPETITIONS = 3

/** The id stays with a piece as it moves, so the board can animate it. */
data class Piece(val id: Int, val player: Player, val king: Boolean)

data class Captured(val piece: Piece, val square: Int)

enum class DrawReason { REPETITION, FORTY_MOVES }

/** From the top: `r` and `w` are red and white men, `R` and `W` kings, `.` is empty. */
private val START = arrayOf(
    ".w.w.w.w",
    "w.w.w.w.",
    ".w.w.w.w",
    "........",
    "........",
    "r.r.r.r.",
    ".r.r.r.r",
    "r.r.r.r.",
)

/**
 * American checkers. A square is row * 8 + column with row 0 at the top, and a move is
 * from * 64 + to. Whoever is [first] plays red, starting at the bottom. Each jump of a multiple jump
 * is its own move, and the turn does not pass until the last one.
 */
class CheckersState private constructor(
    override val first: Player,
    override val turn: Player,
    private val board: List<Piece?>,
    /** The square of the piece that has to carry on jumping, if a multiple jump is under way. */
    val jumping: Int?,
    /** Turns in a row without a capture or a man moving. */
    val quietTurns: Int,
    /** The positions at the start of each of those turns, and of this one. */
    private val history: List<String>,
    /** The move that led here. */
    val last: Int?,
    /** The piece the last move jumped. */
    val captured: Captured?,
    /** Whether the last move made a king. */
    val crowned: Boolean,
) : Position<CheckersState> {
    constructor(first: Player) : this(first, first, parse(first, START), 0)

    private constructor(first: Player, turn: Player, board: List<Piece?>, quietTurns: Int) : this(
        first, turn, board, null, quietTurns, listOf(key(first, turn, board)), null, null, false,
    )

    private val available: List<Int> = if (jumping != null) jumpsFrom(jumping) else {
        val own = (0 until SQUARES).filter { board[it]?.player == turn }
        own.flatMap(::jumpsFrom).ifEmpty { own.flatMap(::stepsFrom) }
    }

    /** Why the game is drawn, or null if it isn't. Having no move loses, whatever else is true. */
    val drawReason: DrawReason? = when {
        jumping != null || available.isEmpty() -> null
        history.count { it == history.last() } >= REPETITIONS -> DrawReason.REPETITION
        quietTurns >= QUIET_LIMIT -> DrawReason.FORTY_MOVES
        else -> null
    }

    override val outcome: Outcome = when {
        available.isEmpty() -> Outcome.Win(turn.other)
        drawReason != null -> Outcome.Draw
        else -> Outcome.InProgress
    }

    val legalMoves: List<Int> get() = if (isOver) emptyList() else available

    /** What has to be equal for two positions to count as a repetition. */
    internal val positionKey: String get() = key(first, turn, board)

    operator fun get(square: Int): Piece? = board.getOrNull(square)

    fun count(player: Player): Int = board.count { it?.player == player }

    override fun play(move: Int): CheckersState? {
        if (move !in legalMoves) return null
        val from = move / SQUARES
        val to = move % SQUARES
        val piece = board[from]!!
        val jump = abs(to / SIZE - from / SIZE) == 2
        val crown = !piece.king && to / SIZE == if (piece.player == first) 0 else SIZE - 1
        val next = board.toMutableList()
        next[from] = null
        next[to] = if (crown) piece.copy(king = true) else piece
        val taken = if (jump) Captured(board[(from + to) / 2]!!, (from + to) / 2) else null
        if (taken != null) next[taken.square] = null

        // Crowning ends the turn, even if the new king could jump again.
        if (jump && !crown) {
            val carryOn = CheckersState(first, turn, next, to, quietTurns, history, move, taken, false)
            if (carryOn.available.isNotEmpty()) return carryOn
        }
        val quiet = !jump && piece.king
        val position = key(first, turn.other, next)
        return CheckersState(
            first, turn.other, next, null, if (quiet) quietTurns + 1 else 0,
            if (quiet) history + position else listOf(position), move, taken, crown,
        )
    }

    private fun jumpsFrom(from: Int): List<Int> = directions(from).mapNotNull { (down, across) ->
        val over = offset(from, down, across)
        val to = offset(from, 2 * down, 2 * across)
        val jumped = over?.let { board[it] }
        if (to == null || board[to] != null || jumped == null || jumped.player == board[from]!!.player) {
            null
        } else {
            from * SQUARES + to
        }
    }

    private fun stepsFrom(from: Int): List<Int> = directions(from).mapNotNull { (down, across) ->
        offset(from, down, across)?.takeIf { board[it] == null }?.let { from * SQUARES + it }
    }

    private fun directions(square: Int): List<Pair<Int, Int>> {
        val piece = board[square]!!
        val forward = if (piece.player == first) -1 else 1
        val ahead = listOf(forward to -1, forward to 1)
        return if (piece.king) ahead + listOf(-forward to -1, -forward to 1) else ahead
    }

    companion object {
        /** A position set up by hand, drawn as [START] is. */
        internal fun at(first: Player, turn: Player, vararg rows: String, quietTurns: Int = 0) =
            CheckersState(first, turn, parse(first, rows), quietTurns)

        private fun parse(first: Player, rows: Array<out String>): List<Piece?> {
            require(rows.size == SIZE && rows.all { it.length == SIZE })
            var id = 0
            return rows.joinToString("").map { char ->
                if (char == '.') {
                    null
                } else {
                    require(char in "rRwW")
                    Piece(id++, if (char.lowercaseChar() == 'r') first else first.other, char.isUpperCase())
                }
            }
        }

        private fun key(first: Player, turn: Player, board: List<Piece?>): String {
            val key = CharArray(SQUARES + 1) { '.' }
            board.forEachIndexed { square, piece ->
                if (piece != null) {
                    val color = if (piece.player == first) 'r' else 'w'
                    key[square] = if (piece.king) color.uppercaseChar() else color
                }
            }
            key[SQUARES] = if (turn == first) 'r' else 'w'
            return String(key)
        }

        private fun offset(square: Int, down: Int, across: Int): Int? {
            val row = square / SIZE + down
            val column = square % SIZE + across
            return if (row in 0 until SIZE && column in 0 until SIZE) row * SIZE + column else null
        }
    }
}
