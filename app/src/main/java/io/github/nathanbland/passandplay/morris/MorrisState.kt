package io.github.nathanbland.passandplay.morris

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Position
import io.github.nathanbland.passandplay.isOver

/** The board is drawn on a grid this wide and high. */
const val GRID = 7
const val POINTS = 24
const val MEN = 9

/** Stands for a player's hand, where a man is placed from and a removed man goes to. */
const val HAND = POINTS

/** Turns in a row, once all men are placed, without a mill that draw the game: 50 for each side. */
const val QUIET_LIMIT = 100
const val REPETITIONS = 3

fun moveOf(from: Int, to: Int): Int = from * (POINTS + 1) + to
fun fromOf(move: Int): Int = move / (POINTS + 1)
fun toOf(move: Int): Int = move % (POINTS + 1)

/** Points are numbered row by row from the top. These are their grid rows and columns. */
private val PLACES = listOf(
    0 to 0, 0 to 3, 0 to 6,
    1 to 1, 1 to 3, 1 to 5,
    2 to 2, 2 to 3, 2 to 4,
    3 to 0, 3 to 1, 3 to 2, 3 to 4, 3 to 5, 3 to 6,
    4 to 2, 4 to 3, 4 to 4,
    5 to 1, 5 to 3, 5 to 5,
    6 to 0, 6 to 3, 6 to 6,
)

fun rowOf(point: Int): Int = PLACES[point].first
fun columnOf(point: Int): Int = PLACES[point].second

/** Every line of three points that makes a mill. Neighbors along a line are one step apart. */
val LINES: List<List<Int>> = listOf(
    // Across
    listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8), listOf(9, 10, 11),
    listOf(12, 13, 14), listOf(15, 16, 17), listOf(18, 19, 20), listOf(21, 22, 23),
    // Down
    listOf(0, 9, 21), listOf(3, 10, 18), listOf(6, 11, 15), listOf(1, 4, 7),
    listOf(16, 19, 22), listOf(8, 12, 17), listOf(5, 13, 20), listOf(2, 14, 23),
)

private val NEIGHBORS: List<List<Int>> = List(POINTS) { point ->
    LINES.flatMap { (a, b, c) ->
        when (point) {
            a, c -> listOf(b)
            b -> listOf(a, c)
            else -> emptyList()
        }
    }
}

/** The id stays with a man as it moves, so the board can animate it. */
data class Man(val id: Int, val player: Player)

data class Removed(val man: Man, val point: Int)

enum class DrawReason { REPETITION, FIFTY_MOVES }

/**
 * Nine Men's Morris. A move is from * 25 + to, with [HAND] as the source when a man is placed and as
 * the destination when one is removed. Closing a mill and removing a man are two moves, and the turn
 * does not pass until the second. Whoever is [first] plays white.
 */
class MorrisState private constructor(
    override val first: Player,
    override val turn: Player,
    private val board: List<Man?>,
    /** Men still to be placed by the first player, then by the other. */
    private val hands: List<Int>,
    /** The mills just closed, for which a man is waiting to be removed. */
    val mills: List<List<Int>>,
    /** Turns in a row without a mill since all men were placed. */
    val quietTurns: Int,
    /** The positions at the start of each turn since the last mill. */
    private val history: List<String>,
    /** The move that led here. */
    val last: Int?,
    /** The man the last move removed. */
    val removed: Removed?,
) : Position<MorrisState> {
    constructor(first: Player) : this(first, first, List(POINTS) { null }, listOf(MEN, MEN), 0)

    private constructor(first: Player, turn: Player, board: List<Man?>, hands: List<Int>, quietTurns: Int) : this(
        first, turn, board, hands, emptyList(), quietTurns, listOf(key(first, turn, board, hands)), null, null,
    )

    /** Whether the player to move has a mill to collect on. */
    val removing: Boolean get() = mills.isNotEmpty()

    private val available: List<Int> = when {
        mills.isNotEmpty() -> removable(turn.other).map { moveOf(it, HAND) }
        count(turn) < 3 -> emptyList()
        inHand(turn) > 0 -> empties().map { moveOf(HAND, it) }
        else -> (0 until POINTS).filter { board[it]?.player == turn }.flatMap { from ->
            val to = if (canFly(turn)) empties() else NEIGHBORS[from].filter { board[it] == null }
            to.map { moveOf(from, it) }
        }
    }

    /** Why the game is drawn, or null if it isn't. A player who has lost has lost, whatever else is true. */
    val drawReason: DrawReason? = when {
        mills.isNotEmpty() || available.isEmpty() -> null
        history.count { it == history.last() } >= REPETITIONS -> DrawReason.REPETITION
        quietTurns >= QUIET_LIMIT -> DrawReason.FIFTY_MOVES
        else -> null
    }

    override val outcome: Outcome = when {
        available.isEmpty() -> Outcome.Win(turn.other)
        drawReason != null -> Outcome.Draw
        else -> Outcome.InProgress
    }

    val legalMoves: List<Int> get() = if (isOver) emptyList() else available

    operator fun get(point: Int): Man? = board.getOrNull(point)

    fun inHand(player: Player): Int = hands[if (player == first) 0 else 1]

    /** Men left, on the board and in hand. */
    fun count(player: Player): Int = board.count { it?.player == player } + inHand(player)

    /** A player down to three men, all placed, may move to any empty point. */
    fun canFly(player: Player): Boolean = inHand(player) == 0 && count(player) == 3

    override fun play(move: Int): MorrisState? {
        if (move !in legalMoves) return null
        val from = fromOf(move)
        val to = toOf(move)
        val next = board.toMutableList()
        if (to == HAND) {
            val gone = Removed(next[from]!!, from)
            next[from] = null
            // The turn that closed the mill is over. Nothing from before it can come up again.
            val position = key(first, turn.other, next, hands)
            return MorrisState(first, turn.other, next, hands, emptyList(), 0, listOf(position), move, gone)
        }
        var left = hands
        val man = if (from == HAND) {
            val side = if (turn == first) 0 else 1
            left = hands.mapIndexed { i, n -> if (i == side) n - 1 else n }
            // White's men are 0 to 8 and black's 9 to 17, in the order they are placed.
            Man(side * MEN + MEN - hands[side], turn)
        } else {
            next[from]!!.also { next[from] = null }
        }
        next[to] = man
        val closed = LINES.filter { line -> to in line && line.all { next[it]?.player == turn } }
        if (closed.isNotEmpty() && next.any { it?.player == turn.other }) {
            return MorrisState(first, turn, next, left, closed, 0, history, move, null)
        }
        val quiet = hands.all { it == 0 }
        val position = key(first, turn.other, next, left)
        return MorrisState(
            first, turn.other, next, left, emptyList(), if (quiet) quietTurns + 1 else 0,
            history + position, move, null,
        )
    }

    private fun empties(): List<Int> = (0 until POINTS).filter { board[it] == null }

    /** A man in a mill is safe unless all of that player's men on the board are in mills. */
    private fun removable(player: Player): List<Int> {
        val men = (0 until POINTS).filter { board[it]?.player == player }
        val loose = men.filter { point -> LINES.none { line -> point in line && line.all { board[it]?.player == player } } }
        return loose.ifEmpty { men }
    }

    companion object {
        /**
         * A position set up by hand. [points] gives each point in turn as `w`, `b` or `.`; `w` is the
         * first player's. [whiteHand] and [blackHand] are the men still to be placed.
         */
        internal fun at(
            first: Player, turn: Player, points: String, whiteHand: Int = 0, blackHand: Int = 0,
            quietTurns: Int = 0,
        ): MorrisState {
            require(points.length == POINTS && points.all { it in "wb." })
            var white = 0
            var black = MEN
            val board = points.map {
                when (it) {
                    'w' -> Man(white++, first)
                    'b' -> Man(black++, first.other)
                    else -> null
                }
            }
            return MorrisState(first, turn, board, listOf(whiteHand, blackHand), quietTurns)
        }

        private fun key(first: Player, turn: Player, board: List<Man?>, hands: List<Int>): String {
            val points = board.joinToString("") { man ->
                when (man?.player) {
                    null -> "."
                    first -> "w"
                    else -> "b"
                }
            }
            return "$points${if (turn == first) 'w' else 'b'}${hands[0]}${hands[1]}"
        }
    }
}
