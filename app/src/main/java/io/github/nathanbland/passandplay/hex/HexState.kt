package io.github.nathanbland.passandplay.hex

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Position

const val SIZE = 9
const val CELLS = SIZE * SIZE

/** The move by which the second player takes over the opening stone instead of placing one. */
const val SWAP = CELLS

/** Red moves first and joins the top row to the bottom row; Blue joins the first and last columns. */
enum class Stone { RED, BLUE }

/**
 * Hex with the swap rule. A move is row * 9 + column, or [SWAP]. On screen the board is a rhombus
 * with row 0 along the top and column 0 down the left.
 */
class HexState private constructor(
    override val first: Player,
    private val cells: List<Stone?>,
    val moveCount: Int,
    /** The cell of the last stone placed. */
    val lastMove: Int?,
    /** Whether the second player took over the opening stone, and with it Red. */
    val swapped: Boolean,
    override val outcome: Outcome,
    /** A shortest chain joining the winner's sides, ordered from one side to the other. */
    val winningChain: List<Int>,
) : Position<HexState> {
    constructor(first: Player) :
        this(first, List(CELLS) { null }, 0, null, false, Outcome.InProgress, emptyList())

    // A swap counts as a move: the player who opened moves next, now with Blue.
    override val turn: Player get() = if (moveCount % 2 == 0) first else first.other

    val canSwap: Boolean get() = moveCount == 1

    operator fun get(cell: Int): Stone? = cells[cell]

    fun colorOf(player: Player): Stone = if ((player == first) != swapped) Stone.RED else Stone.BLUE

    fun canPlay(move: Int): Boolean = outcome == Outcome.InProgress &&
        if (move == SWAP) canSwap else move in 0 until CELLS && cells[move] == null

    override fun play(move: Int): HexState? {
        if (!canPlay(move)) return null
        if (move == SWAP) {
            return HexState(first, cells, moveCount + 1, lastMove, true, outcome, winningChain)
        }
        val color = colorOf(turn)
        val next = cells.toMutableList().also { it[move] = color }
        val chain = chain(next, color)
        val newOutcome = if (chain.isEmpty()) Outcome.InProgress else Outcome.Win(turn)
        return HexState(first, next, moveCount + 1, move, swapped, newOutcome, chain)
    }

    companion object {
        /** The up to six cells that touch [cell]. */
        fun neighbors(cell: Int): List<Int> = NEIGHBORS[cell]

        private val NEIGHBORS = List(CELLS) { cell ->
            listOf(0 to -1, 0 to 1, -1 to 0, 1 to 0, -1 to 1, 1 to -1).mapNotNull { (dr, dc) ->
                val row = cell / SIZE + dr
                val column = cell % SIZE + dc
                if (row in 0 until SIZE && column in 0 until SIZE) row * SIZE + column else null
            }
        }

        /** Breadth first from one of the color's sides to the other; empty if they aren't joined. */
        private fun chain(cells: List<Stone?>, color: Stone): List<Int> {
            val starts = List(SIZE) { if (color == Stone.RED) it else it * SIZE }.filter { cells[it] == color }
            val from = HashMap<Int, Int?>()
            starts.forEach { from[it] = null }
            val queue = ArrayDeque(starts)
            while (queue.isNotEmpty()) {
                val cell = queue.removeFirst()
                if ((if (color == Stone.RED) cell / SIZE else cell % SIZE) == SIZE - 1) {
                    return generateSequence(cell) { from[it] }.toList().reversed()
                }
                for (near in neighbors(cell)) {
                    if (cells[near] == color && near !in from) {
                        from[near] = cell
                        queue.add(near)
                    }
                }
            }
            return emptyList()
        }
    }
}
