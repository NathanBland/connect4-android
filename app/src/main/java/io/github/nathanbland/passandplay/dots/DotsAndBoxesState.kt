package io.github.nathanbland.passandplay.dots

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Position
import io.github.nathanbland.passandplay.isOver

/** Boxes along each side of the grid; there is one more dot than that. */
internal const val SIZE = 5
internal const val DOTS = SIZE + 1
internal const val HORIZONTAL_LINES = DOTS * SIZE
internal const val LINES = 2 * HORIZONTAL_LINES

/**
 * A line between two neighboring dots, named by its move. Moves 0 to 29 are horizontal, row by row
 * from the top; 30 to 59 are vertical, again row by row.
 */
@JvmInline
value class Line(val move: Int) {
    val horizontal: Boolean get() = move < HORIZONTAL_LINES

    /** Row and column of the dot it starts from: the left or upper end. */
    val row: Int get() = if (horizontal) move / SIZE else (move - HORIZONTAL_LINES) / DOTS
    val column: Int get() = if (horizontal) move % SIZE else (move - HORIZONTAL_LINES) % DOTS
}

/** The four lines around a box. Boxes are numbered row by row from the top left. */
internal fun sides(box: Int): List<Int> {
    val row = box / SIZE
    val column = box % SIZE
    val top = row * SIZE + column
    val left = HORIZONTAL_LINES + row * DOTS + column
    return listOf(top, top + SIZE, left, left + 1)
}

class DotsAndBoxesState private constructor(
    override val first: Player,
    override val turn: Player,
    /** Who drew each line, or null where there is none yet. */
    val lines: List<Player?>,
    /** Who claimed each box. */
    val boxes: List<Player?>,
    /** The line the last move drew. */
    val last: Line?,
    /** How many boxes the last move claimed. */
    val claimed: Int,
) : Position<DotsAndBoxesState> {
    constructor(first: Player) :
        this(first, first, List(LINES) { null }, List(SIZE * SIZE) { null }, null, 0)

    override val outcome: Outcome
        get() = when {
            lines.any { it == null } -> Outcome.InProgress
            // There is an odd number of boxes, so one player always has more.
            else -> Outcome.Win(if (count(Player.ONE) > count(Player.TWO)) Player.ONE else Player.TWO)
        }

    fun count(player: Player): Int = boxes.count { it == player }

    fun canDraw(move: Int): Boolean = !isOver && move in 0 until LINES && lines[move] == null

    override fun play(move: Int): DotsAndBoxesState? {
        if (!canDraw(move)) return null
        val newLines = lines.toMutableList().also { it[move] = turn }
        val newBoxes = boxes.mapIndexed { box, owner ->
            owner ?: turn.takeIf { sides(box).all { newLines[it] != null } }
        }
        val claimed = newBoxes.count { it != null } - boxes.count { it != null }
        val next = if (claimed > 0) turn else turn.other
        return DotsAndBoxesState(first, next, newLines, newBoxes, Line(move), claimed)
    }
}
