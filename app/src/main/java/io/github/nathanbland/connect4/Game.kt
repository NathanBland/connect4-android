package io.github.nathanbland.connect4

const val COLUMNS = 7
const val ROWS = 6
const val CONNECT = 4

enum class Player {
    RED, YELLOW;

    val other: Player get() = if (this == RED) YELLOW else RED
}

/** A slot in the grid. Row 0 is the bottom row, column 0 the leftmost. */
data class Cell(val column: Int, val row: Int)

sealed interface Outcome {
    data object InProgress : Outcome
    data object Draw : Outcome

    /** Every line of four or more the final disc completed, each ordered end to end. */
    data class Win(val player: Player, val lines: List<List<Cell>>) : Outcome
}

/**
 * An immutable Connect 4 game. The move list plus the starting player fully describe it,
 * which also makes it trivial to save and restore.
 */
class Game private constructor(
    val firstPlayer: Player,
    val moves: List<Int>,
    private val grid: List<List<Player>>,
    val outcome: Outcome,
) {
    constructor(firstPlayer: Player = Player.RED) :
        this(firstPlayer, emptyList(), List(COLUMNS) { emptyList() }, Outcome.InProgress)

    val isOver: Boolean get() = outcome != Outcome.InProgress

    /** Whose turn it is. Once the game is over, nobody can move. */
    val nextPlayer: Player get() = playerOfMove(moves.size)

    fun playerOfMove(index: Int): Player = if (index % 2 == 0) firstPlayer else firstPlayer.other

    operator fun get(cell: Cell): Player? = grid.getOrNull(cell.column)?.getOrNull(cell.row)

    /** The discs in a column, bottom first. */
    fun column(column: Int): List<Player> = grid[column]

    fun canDrop(column: Int): Boolean =
        !isOver && column in 0 until COLUMNS && grid[column].size < ROWS

    /** Drops the next player's disc, or returns null (nothing changes) if the move is illegal. */
    fun drop(column: Int): Game? {
        if (!canDrop(column)) return null
        val player = nextPlayer
        val cell = Cell(column, grid[column].size)
        val newGrid = grid.mapIndexed { i, discs -> if (i == column) discs + player else discs }
        val newMoves = moves + column
        val lines = linesThrough(newGrid, cell, player)
        val newOutcome = when {
            lines.isNotEmpty() -> Outcome.Win(player, lines)
            newMoves.size == COLUMNS * ROWS -> Outcome.Draw
            else -> Outcome.InProgress
        }
        return Game(firstPlayer, newMoves, newGrid, newOutcome)
    }

    /** The slot each move landed in, in play order. */
    fun placements(): List<Cell> {
        val heights = IntArray(COLUMNS)
        return moves.map { Cell(it, heights[it]++) }
    }

    companion object {
        private val DIRECTIONS = listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)

        /** Rebuilds a game from saved moves, or returns null if they are not a legal game. */
        fun replay(firstPlayer: Player, moves: List<Int>): Game? =
            moves.fold(Game(firstPlayer) as Game?) { game, column -> game?.drop(column) }

        private fun linesThrough(grid: List<List<Player>>, cell: Cell, player: Player) =
            DIRECTIONS.mapNotNull { (dc, dr) ->
                fun run(sign: Int) = generateSequence(1) { it + 1 }
                    .map { Cell(cell.column + sign * it * dc, cell.row + sign * it * dr) }
                    .takeWhile { grid.getOrNull(it.column)?.getOrNull(it.row) == player }
                    .toList()
                (run(-1).reversed() + cell + run(1)).takeIf { it.size >= CONNECT }
            }
    }
}
