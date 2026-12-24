package io.github.nathanbland.passandplay.morris

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.zIndex
import io.github.nathanbland.passandplay.CellGrid
import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.rememberBoardReady

private const val SLIDE_MILLIS = 220
private const val FADE_MILLIS = 150
private const val MAN_RADIUS = 0.42f // of a cell

/** Fixed colors, so the board and men look the same whatever the theme is. */
internal object MorrisColors {
    val board = Color(0xFFE7C98F)
    val line = Color(0xFF5B3A17)
    val last = Color(0x99FFF3C4)
    val selected = Color(0xFFFF8F00)
    val mark = Color(0xFF1B5E20)
    val mill = Color(0xFFFF8F00)
    val remove = Color(0xFFB3261E)
}

/** How long the last move takes to finish. */
internal fun moveMillis(state: MorrisState): Int =
    if (state.last?.let { fromOf(it) != HAND && toOf(it) != HAND } == true) SLIDE_MILLIS else FADE_MILLIS

/** A white man with a ring cut into it, or a black man with a pale center: unlike in shape and shade. */
internal fun DrawScope.drawMan(white: Boolean, radius: Float, at: Offset = center) {
    drawCircle(Color.Black.copy(alpha = 0.3f), radius, at + Offset(0f, radius * 0.12f))
    val colors = if (white) {
        listOf(Color.White, Color(0xFFE4DECF))
    } else {
        listOf(Color(0xFF4A4A52), Color(0xFF121216))
    }
    val light = at - Offset(radius * 0.35f, radius * 0.35f)
    drawCircle(Brush.radialGradient(colors, light, radius * 1.7f), radius, at)
    drawCircle(if (white) Color(0xFF4A463C) else Color(0xFFB9B9C4), radius * 0.95f, at, style = Stroke(radius * 0.1f))
    if (white) {
        drawCircle(Color(0xFF4A463C), radius * 0.48f, at, style = Stroke(radius * 0.16f))
    } else {
        drawCircle(Color(0xFFE8E8EE), radius * 0.3f, at)
    }
}

private fun at(point: Int, cell: Float) = Offset((columnOf(point) + 0.5f) * cell, (rowOf(point) + 0.5f) * cell)

/** The three squares, the lines that join them and a dot at every point. */
internal fun DrawScope.drawLines(cell: Float, width: Float = cell * 0.07f) {
    for ((a, _, c) in LINES) drawLine(MorrisColors.line, at(a, cell), at(c, cell), width, StrokeCap.Round)
    for (point in 0 until POINTS) drawCircle(MorrisColors.line, cell * 0.12f, at(point, cell))
}

@Composable
internal fun MorrisBoard(state: MorrisState, onMove: (Int) -> Boolean) {
    val ready = rememberBoardReady()
    // Selecting is only about what is shown, and any change to the game clears it.
    var selected by remember(state) { mutableStateOf<Int?>(null) }
    val legal = state.legalMoves
    val placing = !state.removing && state.inHand(state.turn) > 0
    val movable = remember(state) { legal.map(::fromOf).filter { it != HAND && !state.removing }.toSet() }
    val removable = remember(state) { if (state.removing) legal.map(::fromOf).toSet() else emptySet() }
    val targets = remember(state, selected) {
        val source = if (placing) HAND else selected
        if (state.removing) emptySet() else legal.filter { fromOf(it) == source }.map(::toOf).toSet()
    }
    // Hints and the result wait for the man to arrive.
    val reveal = remember(state) { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(reveal) { reveal.animateTo(1f, tween(FADE_MILLIS, moveMillis(state))) }

    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).drawBehind {
            val cell = size.width / GRID
            drawRect(MorrisColors.board)
            drawLines(cell)
            val last = state.last
            if (last != null) {
                for (point in listOf(fromOf(last), toOf(last))) {
                    if (point != HAND) drawCircle(MorrisColors.last, cell * 0.5f, at(point, cell))
                }
            }
            for ((a, _, c) in state.mills) {
                drawLine(MorrisColors.mill, at(a, cell), at(c, cell), cell * 0.2f, StrokeCap.Round)
            }
            selected?.let { drawCircle(MorrisColors.selected, cell * 0.5f, at(it, cell)) }
        },
    ) {
        Men(state, ready) { reveal.value }
        Canvas(Modifier.fillMaxSize()) {
            val cell = size.width / GRID
            for (point in movable) {
                if (point == selected) continue
                drawCircle(
                    MorrisColors.mark.copy(alpha = reveal.value), cell * 0.47f, at(point, cell),
                    style = Stroke(cell * 0.06f),
                )
            }
            for (point in removable) {
                val center = at(point, cell)
                val color = MorrisColors.remove.copy(alpha = reveal.value)
                drawCircle(color, cell * 0.47f, center, style = Stroke(cell * 0.09f))
                // A cross as well, so the mark does not rely on color.
                val arm = cell * 0.14f
                for (side in listOf(-1f, 1f)) {
                    val half = Offset(arm, arm * side)
                    drawLine(Color.White, center - half, center + half, cell * 0.13f, StrokeCap.Round)
                }
                for (side in listOf(-1f, 1f)) {
                    val half = Offset(arm, arm * side)
                    drawLine(color, center - half, center + half, cell * 0.07f, StrokeCap.Round)
                }
            }
            for (point in targets) {
                drawCircle(Color.White.copy(alpha = 0.9f * reveal.value), cell * 0.21f, at(point, cell))
                drawCircle(MorrisColors.mark.copy(alpha = reveal.value), cell * 0.15f, at(point, cell))
            }
        }

        val white = stringResource(R.string.morris_white)
        val black = stringResource(R.string.morris_black)
        val man = stringResource(R.string.morris_man)
        val empty = stringResource(R.string.morris_empty)
        val isSelected = stringResource(R.string.morris_selected)
        val canMove = stringResource(R.string.morris_can_move)
        val canRemove = stringResource(R.string.morris_can_remove)
        val placeHere = stringResource(R.string.morris_can_place)
        val destination = stringResource(R.string.morris_destination)
        val place = stringResource(R.string.morris_place_here)
        val select = stringResource(R.string.morris_select)
        val remove = stringResource(R.string.morris_remove_man)
        val clear = stringResource(R.string.morris_clear)
        val move = stringResource(R.string.morris_move)
        val points = remember { (0 until POINTS).associateBy { rowOf(it) * GRID + columnOf(it) } }
        CellGrid(GRID, GRID, Modifier.fillMaxSize()) { row, column, cell ->
            val point = points[row * GRID + column]
            if (point == null) {
                Box(cell.fillMaxSize())
                return@CellGrid
            }
            val piece = state[point]
            val target = point in targets
            val choose = point in movable && point != selected
            val take = point in removable
            val clears = selected != null && (point == selected || piece == null)
            val name = stringResource(R.string.morris_point, row + 1, column + 1)
            val contents = when {
                piece != null -> listOfNotNull(
                    (if (piece.player == state.first) white else black) + " " + man,
                    when (point) {
                        selected -> isSelected
                        in movable -> canMove
                        in removable -> canRemove
                        else -> null
                    },
                ).joinToString()
                target -> if (placing) placeHere else destination
                else -> empty
            }
            val label = when {
                target -> if (placing) place else move
                take -> remove
                choose -> select
                else -> clear
            }
            Box(
                cell
                    .fillMaxSize()
                    .testTag("cell-$point")
                    .clickable(target || take || choose || clears, label) {
                        when {
                            target -> onMove(moveOf(if (placing) HAND else selected!!, point))
                            take -> onMove(moveOf(point, HAND))
                            choose -> selected = point
                            else -> selected = null
                        }
                    }
                    .semantics {
                        contentDescription = name
                        stateDescription = contents
                    },
            )
        }
    }
}

@Composable
private fun Men(state: MorrisState, ready: () -> Boolean, reveal: () -> Float) {
    val winner = (state.outcome as? Outcome.Win)?.player
    // The man just removed stays for as long as it takes to fade away.
    val shown = (0 until POINTS).mapNotNull { point -> state[point]?.let { Triple(it, point, true) } } +
        listOfNotNull(state.removed?.let { Triple(it.man, it.point, false) })
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cell = constraints.maxWidth / GRID.toFloat()
        val box = Modifier.size(with(LocalDensity.current) { cell.toDp() })
        for ((man, point, alive) in shown.sortedBy { it.first.id }) {
            key(man.id) {
                val moved = state.last?.let(::toOf) == point
                ManView(
                    white = man.player == state.first,
                    point = point,
                    cell = cell,
                    alive = alive,
                    won = winner == man.player,
                    lost = winner != null && winner != man.player,
                    ready = ready,
                    reveal = reveal,
                    modifier = box.zIndex(if (moved) 1f else 0f),
                )
            }
        }
    }
}

/** One man. It slides to a new point, and shrinks away when removed (growing back on undo). */
@Composable
private fun ManView(
    white: Boolean,
    point: Int,
    cell: Float,
    alive: Boolean,
    won: Boolean,
    lost: Boolean,
    ready: () -> Boolean,
    reveal: () -> Float,
    modifier: Modifier,
) {
    val goal = Offset(columnOf(point).toFloat(), rowOf(point).toFloat())
    val at = remember { Animatable(goal, Offset.VectorConverter) }
    LaunchedEffect(goal) { at.animateTo(goal, tween(SLIDE_MILLIS)) }
    val presence = remember { Animatable(if (alive && !ready()) 1f else 0f) }
    LaunchedEffect(alive) { presence.animateTo(if (alive) 1f else 0f, tween(FADE_MILLIS)) }
    Canvas(
        modifier.graphicsLayer {
            translationX = at.value.x * cell
            translationY = at.value.y * cell
            scaleX = 0.5f + 0.5f * presence.value
            scaleY = scaleX
            alpha = presence.value * if (lost) 1f - 0.55f * reveal() else 1f
        },
    ) {
        val radius = size.minDimension * MAN_RADIUS
        drawMan(white, radius)
        if (won) {
            drawCircle(
                MorrisColors.mill.copy(alpha = reveal()), radius * 1.1f, style = Stroke(radius * 0.18f),
            )
        }
    }
}
