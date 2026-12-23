package io.github.nathanbland.passandplay.fourinarow

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Position
import io.github.nathanbland.passandplay.isOver

const val COLUMNS = 7
const val ROWS = 6
const val CONNECT = 4

/** A slot in the grid. Row 0 is the bottom row, column 0 the leftmost. */
data class Cell(val column: Int, val row: Int)

/** Four in a Row. A move is the column to drop into. */
class FourState private constructor(
    override val first: Player,
    val moves: List<Int>,
    private val grid: List<List<Player>>,
    override val outcome: Outcome,
    /** Every line of four or more the final disc completed, each ordered end to end. */
    val winningLines: List<List<Cell>>,
) : Position<FourState> {
    constructor(first: Player) :
        this(first, emptyList(), List(COLUMNS) { emptyList() }, Outcome.InProgress, emptyList())

    override val turn: Player get() = playerOfMove(moves.size)

    fun playerOfMove(index: Int): Player = if (index % 2 == 0) first else first.other

    operator fun get(cell: Cell): Player? = grid.getOrNull(cell.column)?.getOrNull(cell.row)

    /** The discs in a column, bottom first. */
    fun column(column: Int): List<Player> = grid[column]

    fun canDrop(column: Int): Boolean =
        !isOver && column in 0 until COLUMNS && grid[column].size < ROWS

    override fun play(move: Int): FourState? {
        if (!canDrop(move)) return null
        val player = turn
        val cell = Cell(move, grid[move].size)
        val newGrid = grid.mapIndexed { i, discs -> if (i == move) discs + player else discs }
        val newMoves = moves + move
        val lines = linesThrough(newGrid, cell)
        val newOutcome = when {
            lines.isNotEmpty() -> Outcome.Win(player)
            newMoves.size == COLUMNS * ROWS -> Outcome.Draw
            else -> Outcome.InProgress
        }
        return FourState(first, newMoves, newGrid, newOutcome, lines)
    }

    /** Every disc on the board, in play order. */
    val discs: List<PlacedDisc>
        get() {
            val heights = IntArray(COLUMNS)
            return moves.mapIndexed { i, column ->
                PlacedDisc(Disc(i, playerOfMove(i)), Cell(column, heights[column]++))
            }
        }
}

private val DIRECTIONS = listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)

/** Lines of four or more of one player's discs that pass through [cell]. Columns are bottom first. */
internal fun linesThrough(grid: List<List<Player>>, cell: Cell): List<List<Cell>> {
    val player = grid[cell.column][cell.row]
    return DIRECTIONS.mapNotNull { (dc, dr) ->
        fun run(sign: Int) = generateSequence(1) { it + 1 }
            .map { Cell(cell.column + sign * it * dc, cell.row + sign * it * dr) }
            .takeWhile { grid.getOrNull(it.column)?.getOrNull(it.row) == player }
            .toList()
        (run(-1).reversed() + cell + run(1)).takeIf { it.size >= CONNECT }
    }
}

/** One physical disc. The id stays with it as it moves, so the board can animate it. */
data class Disc(val id: Int, val player: Player)

data class PlacedDisc(val disc: Disc, val cell: Cell)

internal fun place(grid: List<List<Disc>>): List<PlacedDisc> =
    grid.flatMapIndexed { c, discs -> discs.mapIndexed { r, disc -> PlacedDisc(disc, Cell(c, r)) } }
