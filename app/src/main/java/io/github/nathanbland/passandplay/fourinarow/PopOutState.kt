package io.github.nathanbland.passandplay.fourinarow

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Position
import io.github.nathanbland.passandplay.isOver

/**
 * Pop Out: Four in a Row where a turn may instead push one of your own discs out of the bottom row.
 * Moves 0 to 6 drop into that column; 7 to 13 pop from column (move - 7).
 */
class PopOutState private constructor(
    override val first: Player,
    override val turn: Player,
    private val grid: List<List<Disc>>,
    private val nextId: Int,
    override val outcome: Outcome,
    val winningLines: List<List<Cell>>,
    /** The disc the last move pushed out, if it was a pop. */
    val popped: Popped?,
    private val history: List<Key>,
) : Position<PopOutState> {
    /** What makes two positions the same for the repetition rule. */
    private data class Key(val owners: List<List<Player>>, val turn: Player)

    data class Popped(val disc: Disc, val column: Int)

    constructor(first: Player) : this(
        first, first, List(COLUMNS) { emptyList() }, 0, Outcome.InProgress, emptyList(), null,
        listOf(Key(List(COLUMNS) { emptyList() }, first)),
    )

    /** The discs in a column, bottom first. */
    fun column(column: Int): List<Player> = grid[column].map(Disc::player)

    val discs: List<PlacedDisc> get() = place(grid)

    fun canDrop(column: Int) = !isOver && column in 0 until COLUMNS && grid[column].size < ROWS

    fun canPop(column: Int) =
        !isOver && column in 0 until COLUMNS && grid[column].firstOrNull()?.player == turn

    override fun play(move: Int): PopOutState? {
        val pop = move >= COLUMNS
        val column = if (pop) move - COLUMNS else move
        if (!(if (pop) canPop(column) else canDrop(column))) return null

        val newGrid = grid.mapIndexed { i, discs ->
            when {
                i != column -> discs
                pop -> discs.drop(1)
                else -> discs + Disc(nextId, turn)
            }
        }
        val owners = newGrid.map { it.map(Disc::player) }
        val lines = allLines(owners)
        // If a pop gives both players four in a row, the player who popped wins.
        val winner = listOf(turn, turn.other).find { player -> lines.any { owners.at(it[0]) == player } }
        val key = Key(owners, turn.other)
        val newHistory = history + key
        val newOutcome = when {
            winner != null -> Outcome.Win(winner)
            // A player can always move: with the board full and none of their discs in the bottom row,
            // the other player would already have four in a row there.
            newHistory.count { it == key } >= REPETITIONS -> Outcome.Draw
            else -> Outcome.InProgress
        }
        return PopOutState(
            first, turn.other, newGrid, if (pop) nextId else nextId + 1, newOutcome,
            lines.filter { owners.at(it[0]) == winner },
            if (pop) Popped(grid[column][0], column) else null, newHistory,
        )
    }

    companion object {
        const val REPETITIONS = 3

        private fun List<List<Player>>.at(cell: Cell) = this[cell.column][cell.row]

        private fun allLines(owners: List<List<Player>>): List<List<Cell>> =
            owners.flatMapIndexed { c, discs -> discs.indices.flatMap { linesThrough(owners, Cell(c, it)) } }
                .distinct()
    }
}
