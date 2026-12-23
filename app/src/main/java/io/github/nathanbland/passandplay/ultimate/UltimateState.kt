package io.github.nathanbland.passandplay.ultimate

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Position

/** The rows, columns and diagonals of a 3 by 3 grid numbered 0 to 8. */
val LINES: List<List<Int>> = listOf(
    listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8),
    listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8),
    listOf(0, 4, 8), listOf(2, 4, 6),
)

/** Ultimate Tic-Tac-Toe. A move is board * 9 + cell, both numbered in reading order. */
class UltimateState private constructor(
    override val first: Player,
    override val turn: Player,
    private val boards: List<List<Player?>>,
    private val winners: List<Player?>,
    /** The only board the next move may use, or null for any open board. */
    val target: Int?,
    val lastMove: Int?,
    override val outcome: Outcome,
    /** Lines of three small boards that won the game. */
    val winningLines: List<List<Int>>,
) : Position<UltimateState> {
    constructor(first: Player) : this(
        first, first, List(9) { List(9) { null } }, List(9) { null }, null, null,
        Outcome.InProgress, emptyList(),
    )

    fun cells(board: Int): List<Player?> = boards[board]

    /** Who won a small board, or null if nobody has. */
    fun winner(board: Int): Player? = winners[board]

    /** Won or full: no more moves can be made there. */
    fun isClosed(board: Int): Boolean = isClosed(boards[board], winners[board])

    fun isPlayable(board: Int): Boolean =
        outcome == Outcome.InProgress && (target == null || target == board) && !isClosed(board)

    fun canPlay(move: Int): Boolean =
        move in 0 until 81 && isPlayable(move / 9) && boards[move / 9][move % 9] == null

    override fun play(move: Int): UltimateState? {
        if (!canPlay(move)) return null
        val board = move / 9
        val cell = move % 9
        val cells = boards[board].toMutableList().also { it[cell] = turn }
        val newBoards = boards.toMutableList().also { it[board] = cells }
        val newWinners = winners.toMutableList()
        if (LINES.any { line -> line.all { cells[it] == turn } }) newWinners[board] = turn

        val lines = LINES.filter { line -> line.all { newWinners[it] == turn } }
        val newOutcome = when {
            lines.isNotEmpty() -> Outcome.Win(turn)
            (0 until 9).all { isClosed(newBoards[it], newWinners[it]) } -> Outcome.Draw
            else -> Outcome.InProgress
        }
        val newTarget = cell.takeUnless { isClosed(newBoards[it], newWinners[it]) }
        return UltimateState(first, turn.other, newBoards, newWinners, newTarget, move, newOutcome, lines)
    }

    private companion object {
        fun isClosed(cells: List<Player?>, winner: Player?) = winner != null || cells.none { it == null }
    }
}
