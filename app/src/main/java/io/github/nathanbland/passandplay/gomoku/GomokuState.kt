package io.github.nathanbland.passandplay.gomoku

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Position

const val SIZE = 15
const val POINTS = SIZE * SIZE
const val CONNECT = 5

/** Freestyle Gomoku: five or more in a row wins. A move is row * 15 + column, row 0 at the top. */
class GomokuState private constructor(
    override val first: Player,
    private val points: List<Player?>,
    val moveCount: Int,
    val lastMove: Int?,
    override val outcome: Outcome,
    /** Every run of five or more the final stone completed, each ordered end to end. */
    val winningLines: List<List<Int>>,
) : Position<GomokuState> {
    constructor(first: Player) :
        this(first, List(POINTS) { null }, 0, null, Outcome.InProgress, emptyList())

    override val turn: Player get() = if (moveCount % 2 == 0) first else first.other

    operator fun get(point: Int): Player? = points[point]

    fun canPlay(move: Int): Boolean =
        outcome == Outcome.InProgress && move in 0 until POINTS && points[move] == null

    override fun play(move: Int): GomokuState? {
        if (!canPlay(move)) return null
        val player = turn
        val next = points.toMutableList().also { it[move] = player }
        val lines = linesThrough(next, move)
        val newOutcome = when {
            lines.isNotEmpty() -> Outcome.Win(player)
            moveCount + 1 == POINTS -> Outcome.Draw
            else -> Outcome.InProgress
        }
        return GomokuState(first, next, moveCount + 1, move, newOutcome, lines)
    }

    private companion object {
        /** Row and column steps: across, down and both diagonals. */
        val DIRECTIONS = listOf(0 to 1, 1 to 0, 1 to 1, 1 to -1)

        fun linesThrough(points: List<Player?>, move: Int): List<List<Int>> {
            val player = points[move]
            return DIRECTIONS.mapNotNull { (dr, dc) ->
                fun run(sign: Int) = generateSequence(1) { it + 1 }
                    .map { move / SIZE + sign * it * dr to move % SIZE + sign * it * dc }
                    .takeWhile { (r, c) -> r in 0 until SIZE && c in 0 until SIZE && points[r * SIZE + c] == player }
                    .map { (r, c) -> r * SIZE + c }
                    .toList()
                (run(-1).reversed() + move + run(1)).takeIf { it.size >= CONNECT }
            }
        }
    }
}
