package io.github.nathanbland.passandplay.walls

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Position
import io.github.nathanbland.passandplay.isOver
import kotlin.math.abs

/** Squares along each side of the board. */
internal const val SIZE = 9
internal const val CELLS = SIZE * SIZE

/** Places along each side where the middle of a wall can go: the corners shared by four squares. */
internal const val SPOTS = SIZE - 1
internal const val WALLS_EACH = 10

/**
 * Moves 0 to 80 move the pawn to that square, numbered row by row from the top left. Moves 81 to 144
 * place a horizontal wall and 145 to 208 a vertical one, again row by row.
 */
internal const val FIRST_WALL = CELLS
internal const val MOVES = FIRST_WALL + 2 * SPOTS * SPOTS

/**
 * A wall two squares long. A horizontal one lies between rows [row] and row + 1, under columns
 * [column] and column + 1; a vertical one between columns [column] and column + 1.
 */
internal data class Wall(val horizontal: Boolean, val row: Int, val column: Int) {
    val move: Int get() = FIRST_WALL + (if (horizontal) 0 else SPOTS * SPOTS) + row * SPOTS + column

    companion object {
        fun of(move: Int): Wall {
            val at = move - FIRST_WALL
            val spot = at % (SPOTS * SPOTS)
            return Wall(at < SPOTS * SPOTS, spot / SPOTS, spot % SPOTS)
        }
    }
}

internal sealed interface WallProblem {
    data object NoneLeft : WallProblem
    data object Overlaps : WallProblem
    data object Crosses : WallProblem

    /** It would leave [player] no way to their goal. */
    data class CutsOff(val player: Player) : WallProblem
}

/** Player one starts at the bottom and heads for the top row; player two the other way. */
internal val Player.goalRow: Int get() = if (this == Player.ONE) 0 else SIZE - 1

private enum class Direction(val rows: Int, val columns: Int) {
    UP(-1, 0), DOWN(1, 0), LEFT(0, -1), RIGHT(0, 1);

    val sideways: List<Direction> get() = if (rows != 0) listOf(LEFT, RIGHT) else listOf(UP, DOWN)
}

/** Whether a wall or the edge of the board stops a step from [cell]. */
private fun blocked(walls: Set<Int>, cell: Int, way: Direction): Boolean {
    val row = cell / SIZE
    val column = cell % SIZE
    if (row + way.rows !in 0 until SIZE || column + way.columns !in 0 until SIZE) return true
    val horizontal = way.rows != 0
    // The groove being crossed, and the two places a wall covering this square can be centered.
    val line = if (horizontal) minOf(row, row + way.rows) else minOf(column, column + way.columns)
    val along = if (horizontal) column else row
    return (along - 1..along).any {
        it in 0 until SPOTS &&
            (if (horizontal) Wall(true, line, it) else Wall(false, it, line)).move in walls
    }
}

private fun step(cell: Int, way: Direction) = cell + way.rows * SIZE + way.columns

/** Whether any path leads from [from] to [row], going round walls. Pawns don't count. */
private fun reaches(walls: Set<Int>, from: Int, row: Int): Boolean {
    val seen = BooleanArray(CELLS)
    val queue = IntArray(CELLS)
    queue[0] = from
    seen[from] = true
    var size = 1
    var next = 0
    while (next < size) {
        val cell = queue[next++]
        if (cell / SIZE == row) return true
        for (way in Direction.entries) {
            if (blocked(walls, cell, way)) continue
            val to = step(cell, way)
            if (!seen[to]) {
                seen[to] = true
                queue[size++] = to
            }
        }
    }
    return false
}

class WallsState private constructor(
    override val first: Player,
    override val turn: Player,
    /** The square of each pawn, indexed by player. */
    private val pawns: List<Int>,
    /** The wall moves played so far, oldest first. */
    val walls: List<Int>,
    private val left: List<Int>,
    /**
     * Every arrangement of pawns and turn since the last wall, newest last. A wall can't be taken
     * back, so nothing from before it can come up again.
     */
    private val seen: List<Int>,
    /** The move that led here, or null at the start. */
    val last: Int?,
) : Position<WallsState> {
    constructor(first: Player) : this(
        first, first, listOf(CELLS - 1 - SIZE / 2, SIZE / 2), emptyList(),
        listOf(WALLS_EACH, WALLS_EACH), listOf(key(listOf(CELLS - 1 - SIZE / 2, SIZE / 2), first)), null,
    )

    private val placed = walls.toSet()

    fun pawn(player: Player): Int = pawns[player.ordinal]
    fun wallsLeft(player: Player): Int = left[player.ordinal]

    /** How many times this position has come up. The third time is a draw. */
    val repeats: Int get() = seen.count { it == seen.last() }

    override val outcome: Outcome
        get() {
            val winner = Player.entries.firstOrNull { pawn(it) / SIZE == it.goalRow }
            return when {
                winner != null -> Outcome.Win(winner)
                repeats >= 3 -> Outcome.Draw
                else -> Outcome.InProgress
            }
        }

    /** The squares the pawn whose turn it is can move to. None once the game is over. */
    val steps: Set<Int> by lazy {
        if (isOver) return@lazy emptySet()
        val from = pawn(turn)
        val other = pawn(turn.other)
        buildSet {
            for (way in Direction.entries) {
                if (blocked(placed, from, way)) continue
                val to = step(from, way)
                when {
                    to != other -> add(to)
                    // Jump straight over, or step to one side of them if something is behind.
                    !blocked(placed, other, way) -> add(step(other, way))
                    else -> way.sideways.filter { !blocked(placed, other, it) }.forEach { add(step(other, it)) }
                }
            }
        }
    }

    /** Why the player to move can't put a wall there, or null if they can. */
    internal fun problem(wall: Wall): WallProblem? {
        if (wallsLeft(turn) == 0) return WallProblem.NoneLeft
        val (horizontal, row, column) = wall
        if (Wall(horizontal, row, column).move in placed) return WallProblem.Overlaps
        for (near in listOf(-1, 1)) {
            val r = if (horizontal) row else row + near
            val c = if (horizontal) column + near else column
            if (r in 0 until SPOTS && c in 0 until SPOTS && Wall(horizontal, r, c).move in placed) {
                return WallProblem.Overlaps
            }
        }
        if (Wall(!horizontal, row, column).move in placed) return WallProblem.Crosses
        val after = placed + wall.move
        // The opponent first: cutting them off is what somebody is more likely to have tried.
        return listOf(turn.other, turn).firstOrNull { !reaches(after, pawn(it), it.goalRow) }
            ?.let { WallProblem.CutsOff(it) }
    }

    override fun play(move: Int): WallsState? {
        if (isOver || move !in 0 until MOVES) return null
        val next = turn.other
        if (move < FIRST_WALL) {
            if (move !in steps) return null
            val moved = pawns.toMutableList().also { it[turn.ordinal] = move }
            return WallsState(first, next, moved, walls, left, seen + key(moved, next), move)
        }
        if (problem(Wall.of(move)) != null) return null
        val fewer = left.toMutableList().also { it[turn.ordinal]-- }
        return WallsState(first, next, pawns, walls + move, fewer, listOf(key(pawns, next)), move)
    }

    private companion object {
        fun key(pawns: List<Int>, turn: Player) = (pawns[0] * CELLS + pawns[1]) * 2 + turn.ordinal
    }
}

/** The spot nearest to a point given in squares from the board's top left corner. */
internal fun nearestSpot(x: Float, y: Float): Pair<Int, Int> {
    fun nearest(at: Float) = (0 until SPOTS).minBy { abs(at - (it + 1)) }
    return nearest(y) to nearest(x)
}
