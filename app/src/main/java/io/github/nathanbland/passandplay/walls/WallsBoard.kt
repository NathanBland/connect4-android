package io.github.nathanbland.passandplay.walls

import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.nathanbland.passandplay.Facing
import io.github.nathanbland.passandplay.FittedText
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.RoundFade
import io.github.nathanbland.passandplay.isOver
import kotlin.math.roundToInt

/** Fixed colors, so the board and the two sides look the same in any theme. */
internal object WallsColors {
    val groove = Color(0xFF4A3426)
    val square = Color(0xFFEFE0C2)
    val wall = Color(0xFFFFB81F)
    val rim = Color(0xFFFFFDF7)
    val dot = Color(0xFF3A2A1E)
    val bad = Color(0xFFE5332A)

    fun of(player: Player) = if (player == Player.ONE) Color(0xFFC0262C) else Color(0xFF1D4FBF)
}

/** Sizes across the board, in squares. A groove runs between neighbors and round the outside. */
private const val GROOVE = 0.24f
private const val PITCH = 1 + GROOVE
private const val ACROSS = SIZE * PITCH + GROOVE

/** The height of each row of spare walls, as a fraction of the board's width. */
private const val SUPPLY = 0.055f

@Composable
internal fun WallsBoard(state: WallsState, round: Int, onMove: (Int) -> Boolean, modifier: Modifier) {
    RoundFade(state, round, modifier) { shown ->
        // Whatever was being chosen is forgotten once the position changes.
        var placing by remember(shown) { mutableStateOf(false) }
        var spot by remember(shown) { mutableStateOf<Pair<Int, Int>?>(null) }
        var horizontal by remember { mutableStateOf(true) }
        val wall = spot?.let { Wall(horizontal, it.first, it.second) }.takeIf { placing }

        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f), Alignment.Center) {
                Facing(Player.ONE) {
                    Column(Modifier.aspectRatio(1 / (1 + 2 * SUPPLY))) {
                        Supply(shown, Player.TWO, Modifier.weight(SUPPLY))
                        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                            Grid(shown, placing, wall, onMove) { row, column ->
                                // Tapping the chosen spot again turns the wall.
                                if (spot == row to column) horizontal = !horizontal else spot = row to column
                            }
                            if (placing) {
                                Slider(onSpot = { spot = it }, chosen = { spot }, turn = { horizontal = !horizontal })
                            }
                        }
                        Supply(shown, Player.ONE, Modifier.weight(SUPPLY))
                    }
                }
            }
            Controls(
                shown, placing, wall, horizontal,
                start = { placing = true },
                cancel = { placing = false; spot = null },
                turn = { horizontal = !horizontal },
                place = { wall?.let { onMove(it.move) } },
            )
        }
    }
}

/**
 * Follows a finger on the board while a wall is being placed, moving it to the nearest spot. A tap
 * that doesn't move it turns it.
 */
@Composable
private fun Slider(onSpot: (Pair<Int, Int>) -> Unit, chosen: () -> Pair<Int, Int>?, turn: () -> Unit) {
    val currentOnSpot by rememberUpdatedState(onSpot)
    val currentChosen by rememberUpdatedState(chosen)
    val currentTurn by rememberUpdatedState(turn)
    Box(
        Modifier.fillMaxSize().testTag("wall-area").pointerInput(Unit) {
            fun at(position: Offset): Pair<Int, Int> {
                val square = size.width / ACROSS
                fun squares(v: Float) = (v / square - GROOVE / 2) / PITCH
                return nearestSpot(squares(position.x), squares(position.y))
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                val before = currentChosen()
                var spot = at(down.position)
                var moved = spot != before
                currentOnSpot(spot)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) {
                        if (!moved) currentTurn()
                        break
                    }
                    val now = at(change.position)
                    if (now != spot) {
                        spot = now
                        moved = true
                        currentOnSpot(now)
                    }
                }
            }
        },
    )
}

/** Places a child using fractions of the board's size. */
private fun Modifier.area(left: Float, top: Float, width: Float, height: Float) = layout { measurable, constraints ->
    val w = constraints.maxWidth
    val h = constraints.maxHeight
    val placeable = measurable.measure(
        Constraints.fixed((width / ACROSS * w).roundToInt(), (height / ACROSS * h).roundToInt()),
    )
    layout(w, h) { placeable.place((left / ACROSS * w).roundToInt(), (top / ACROSS * h).roundToInt()) }
}

private fun corner(cell: Int) = Offset(GROOVE + (cell % SIZE) * PITCH, GROOVE + (cell / SIZE) * PITCH)
private fun middle(cell: Int) = corner(cell) + Offset(0.5f, 0.5f)

/** Top left corner and size of a wall, in squares. */
private fun bounds(wall: Wall): Pair<Offset, Size> {
    val from = corner(wall.row * SIZE + wall.column)
    val length = 2 + GROOVE
    return if (wall.horizontal) {
        Offset(from.x, from.y + 1) to Size(length, GROOVE)
    } else {
        Offset(from.x + 1, from.y) to Size(GROOVE, length)
    }
}

/** The squares, pawns and walls, with a node for each thing a screen reader can find. */
@Composable
private fun Grid(
    state: WallsState,
    placing: Boolean,
    wall: Wall?,
    onMove: (Int) -> Boolean,
    onChoose: (row: Int, column: Int) -> Unit,
) {
    val pawns = Player.entries.map { player ->
        val at by animateOffsetAsState(middle(state.pawn(player)), spring(stiffness = 500f), label = "pawn")
        at
    }
    val problem = remember(state, wall) { wall?.let(state::problem) }
    Canvas(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(WallsColors.groove)) {
        val unit = size.width / ACROSS
        for (cell in 0 until CELLS) {
            val row = cell / SIZE
            val goal = Player.entries.firstOrNull { it.goalRow == row }
            drawSquare(corner(cell) * unit, unit, goal)
            if (!placing && cell in state.steps) drawCircle(WallsColors.dot, unit * 0.15f, middle(cell) * unit, 0.5f)
        }
        state.walls.forEach { move ->
            val (at, extent) = bounds(Wall.of(move))
            drawWall(at * unit, extent * unit, WallsColors.wall)
            // A dot marks the wall just placed.
            if (move == state.last) {
                drawCircle(WallsColors.dot, unit * 0.08f, (at + Offset(extent.width / 2, extent.height / 2)) * unit)
            }
        }
        Player.entries.forEach { drawPawn(it, unit * 0.38f, pawns[it.ordinal] * unit) }
        if (wall != null) {
            val (at, extent) = bounds(wall)
            // A wall still being chosen glows. One that doesn't fit is red with a dashed outline.
            val halo = unit * 0.16f
            drawWall(
                at * unit - Offset(halo, halo), Size(extent.width * unit + 2 * halo, extent.height * unit + 2 * halo),
                WallsColors.rim.copy(alpha = 0.7f),
            )
            if (problem == null) {
                drawWall(at * unit, extent * unit, WallsColors.wall)
                drawWall(at * unit, extent * unit, WallsColors.dot, Stroke(unit * 0.07f))
            } else {
                drawWall(at * unit, extent * unit, WallsColors.bad)
                drawWall(
                    at * unit, extent * unit, WallsColors.dot,
                    Stroke(unit * 0.09f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(unit * 0.25f, unit * 0.18f))),
                )
            }
        }
    }
    if (placing) Spots(state, wall, onChoose) else Squares(state, onMove)
    PlacedWalls(state)
}

private fun DrawScope.drawSquare(at: Offset, unit: Float, goal: Player?) {
    val round = CornerRadius(unit * 0.14f)
    drawRoundRect(WallsColors.square, at, Size(unit, unit), round)
    if (goal != null) {
        // The row each player is heading for carries their color and the shape of their pawn.
        drawRoundRect(WallsColors.of(goal).copy(alpha = 0.22f), at, Size(unit, unit), round)
        val middle = at + Offset(unit / 2, unit / 2)
        val r = unit * 0.16f
        val color = WallsColors.of(goal).copy(alpha = 0.45f)
        if (goal == Player.ONE) {
            drawCircle(color, r, middle, style = Stroke(unit * 0.06f))
        } else {
            val points = listOf(Offset(0f, -r), Offset(r, 0f), Offset(0f, r), Offset(-r, 0f))
            for (i in points.indices) drawLine(color, middle + points[i], middle + points[(i + 1) % 4], unit * 0.06f)
        }
    }
}

private fun DrawScope.drawWall(
    at: Offset,
    extent: Size,
    color: Color,
    style: DrawStyle = Fill,
) = drawRoundRect(color, at, extent, CornerRadius(minOf(extent.width, extent.height) / 2), style)

/** One target per square. Only those the pawn can move to can be tapped. */
@Composable
private fun Squares(state: WallsState, onMove: (Int) -> Boolean) {
    val moveHere = stringResource(R.string.walls_move)
    val empty = stringResource(R.string.walls_empty)
    val walls = listOf(
        R.string.walls_wall_above, R.string.walls_wall_below, R.string.walls_wall_left, R.string.walls_wall_right,
    ).map { stringResource(it) }
    val pawnNames = Player.entries.map { stringResource(R.string.walls_pawn, stringResource(it.wallsName)) }
    val goals = Player.entries.map { stringResource(R.string.walls_goal, stringResource(it.wallsName)) }
    val placed = remember(state) { state.walls.map(Wall::of) }
    for (cell in 0 until CELLS) {
        val row = cell / SIZE
        val column = cell % SIZE
        val name = stringResource(R.string.walls_square, row + 1, column + 1)
        val contents = buildList {
            val pawn = Player.entries.firstOrNull { state.pawn(it) == cell }
            add(if (pawn == null) empty else pawnNames[pawn.ordinal])
            Player.entries.firstOrNull { it.goalRow == row }?.let { add(goals[it.ordinal]) }
            val across = placed.filter { it.horizontal && (column == it.column || column == it.column + 1) }
            val down = placed.filter { !it.horizontal && (row == it.row || row == it.row + 1) }
            if (across.any { it.row == row - 1 }) add(walls[0])
            if (across.any { it.row == row }) add(walls[1])
            if (down.any { it.column == column - 1 }) add(walls[2])
            if (down.any { it.column == column }) add(walls[3])
        }.joinToString()
        val at = corner(cell)
        // The target takes in the groove round the square, so there are no dead strips.
        Box(
            Modifier
                .area(at.x - GROOVE / 2, at.y - GROOVE / 2, PITCH, PITCH)
                .testTag("square-$cell")
                .clickable(cell in state.steps, moveHere) { onMove(cell) }
                .semantics {
                    contentDescription = name
                    stateDescription = contents
                },
        )
    }
}

/**
 * What a screen reader uses to choose where a wall goes. Touches pass through to the [Slider] above,
 * so these only have semantics.
 */
@Composable
private fun Spots(state: WallsState, wall: Wall?, onChoose: (row: Int, column: Int) -> Unit) {
    val choose = stringResource(R.string.walls_choose)
    val chosen = stringResource(R.string.walls_chosen)
    val horizontal = wall?.horizontal ?: true
    for (row in 0 until SPOTS) {
        for (column in 0 until SPOTS) {
            val name = stringResource(R.string.walls_spot, row + 1, column + 1)
            val problem = remember(state, horizontal) { state.problem(Wall(horizontal, row, column)) }
            val fits = problemText(problem) ?: stringResource(R.string.walls_fits)
            val selected = wall != null && wall.row == row && wall.column == column
            val at = corner(row * SIZE + column)
            Box(
                Modifier
                    .area(at.x + 0.5f + GROOVE / 2, at.y + 0.5f + GROOVE / 2, PITCH, PITCH)
                    .testTag("spot-$row-$column")
                    .semantics {
                        contentDescription = name
                        stateDescription = if (selected) "$chosen, $fits" else fits
                        onClick(choose) { onChoose(row, column); true }
                    },
            )
        }
    }
}

@Composable
private fun PlacedWalls(state: WallsState) {
    for (move in state.walls) {
        val wall = Wall.of(move)
        val name = if (wall.horizontal) {
            stringResource(R.string.walls_placed_across, wall.row + 1, wall.column + 1, wall.column + 2)
        } else {
            stringResource(R.string.walls_placed_down, wall.column + 1, wall.row + 1, wall.row + 2)
        }
        val (at, extent) = bounds(wall)
        Box(
            Modifier.area(at.x, at.y, extent.width, extent.height)
                .testTag("wall-$move")
                .semantics { contentDescription = name },
        )
    }
}

/** A player's unused walls, standing by their own side of the board. */
@Composable
private fun Supply(state: WallsState, player: Player, modifier: Modifier) {
    val left = state.wallsLeft(player)
    val name = pluralStringResource(R.plurals.walls_supply, left, stringResource(player.wallsName), left)
    val spent = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.fillMaxWidth().testTag("supply-$player").semantics { contentDescription = name }) {
        val each = size.width / WALLS_EACH
        val extent = Size(each * 0.16f, size.height * 0.72f)
        for (i in 0 until WALLS_EACH) {
            val at = Offset((i + 0.5f) * each - extent.width / 2, (size.height - extent.height) / 2)
            if (i < left) {
                drawWall(at, extent, WallsColors.wall)
                drawWall(at, extent, WallsColors.groove, Stroke(1.dp.toPx()))
            } else {
                drawWall(at, extent, spent)
            }
        }
    }
}

@Composable
private fun problemText(problem: WallProblem?): String? = when (problem) {
    null -> null
    WallProblem.NoneLeft -> stringResource(R.string.walls_none)
    WallProblem.Overlaps -> stringResource(R.string.walls_overlaps)
    WallProblem.Crosses -> stringResource(R.string.walls_crosses)
    is WallProblem.CutsOff -> stringResource(R.string.walls_cuts_off, stringResource(problem.player.wallsName))
}

/** One button to start a wall; then cancel, turn and place, the last saying why it can't. */
@Composable
private fun Controls(
    state: WallsState,
    placing: Boolean,
    wall: Wall?,
    horizontal: Boolean,
    start: () -> Unit,
    cancel: () -> Unit,
    turn: () -> Unit,
    place: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (!placing) {
            val left = state.wallsLeft(state.turn)
            val label = if (left > 0) pluralStringResource(R.plurals.walls_add, left, left) else stringResource(R.string.walls_none)
            Box(Modifier.weight(1f), Alignment.Center) {
                FilledTonalButton(start, Modifier.testTag("add-wall"), enabled = left > 0 && !state.isOver) {
                    FittedText(label, MaterialTheme.typography.labelLarge)
                }
            }
        } else {
            val way = stringResource(if (horizontal) R.string.walls_across else R.string.walls_down)
            val turnDescription = stringResource(R.string.walls_turn_description, way)
            val problem = remember(state, wall) { wall?.let(state::problem) }
            ControlButton(Modifier.weight(1f).testTag("cancel-wall"), stringResource(R.string.walls_cancel), cancel)
            ControlButton(
                Modifier.weight(1f).testTag("turn-wall").semantics { contentDescription = turnDescription },
                stringResource(R.string.walls_turn),
                turn,
            )
            Button(
                place,
                Modifier.weight(1.5f).fillMaxHeight().testTag("place-wall"),
                enabled = wall != null && problem == null,
                contentPadding = PaddingValues(horizontal = 8.dp),
                // The reason a wall can't go there has to stay easy to read.
                colors = ButtonDefaults.buttonColors(
                    disabledContentColor = MaterialTheme.colorScheme.run { if (problem != null) error else onSurfaceVariant },
                ),
            ) {
                val label = if (wall == null) {
                    stringResource(R.string.walls_pick)
                } else {
                    problemText(problem) ?: stringResource(R.string.walls_place)
                }
                FittedText(label, MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun RowScope.ControlButton(modifier: Modifier, label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick,
        modifier.fillMaxHeight().padding(vertical = 2.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        FittedText(label, MaterialTheme.typography.labelLarge)
    }
}
