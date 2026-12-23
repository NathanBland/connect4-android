package io.github.nathanbland.connect4

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private const val HOLE_RADIUS = 0.41f // of a cell
private const val CLEAR_MILLIS = 380

/**
 * The grid, drawn in layers: dark backing, discs, then a blue face with holes cut in it, so the
 * discs really do fall behind the board. Animated values are read only while drawing, so a falling
 * disc never triggers recomposition or layout.
 */
@Composable
fun Board(state: MatchState, onDrop: (Int) -> Unit, modifier: Modifier = Modifier) {
    // Column 1 is on the left in every language, as on the real board.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier.clip(RoundedCornerShape(20.dp)).background(BoardColors.back)) {
            AnimatedContent(
                targetState = state,
                contentKey = MatchState::round,
                transitionSpec = {
                    EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished using null
                },
                label = "round",
            ) { shown ->
                // Starting a new game drops the old discs out of the bottom of the grid.
                val clear by transition.animateFloat(
                    transitionSpec = { tween(CLEAR_MILLIS, easing = FastOutLinearInEasing) },
                    label = "clear",
                ) { if (it == EnterExitState.PostExit) 1f else 0f }
                Discs(shown.game, Modifier.fillMaxSize().graphicsLayer { translationY = clear * size.height })
            }
            Spacer(Modifier.fillMaxSize().boardFace())
            (state.game.outcome as? Outcome.Win)?.let { win ->
                key(state.round) { WinLines(win, landMillis(state.game), Modifier.fillMaxSize()) }
            }
            Row(Modifier.fillMaxSize()) {
                for (column in 0 until COLUMNS) {
                    ColumnTarget(state.game, column, { onDrop(column) }, Modifier.weight(1f))
                }
            }
        }
    }
}

private fun landMillis(game: Game): Int {
    val cell = game.placements().lastOrNull() ?: return 0
    return DropMotion.landMillis(ROWS - cell.row)
}

@Composable
private fun Discs(game: Game, modifier: Modifier) {
    // Discs already there when the board first appears (after a rotation, say) do not fall again.
    val settled = remember { game.moves.size }
    val placements = game.placements()
    Layout(
        modifier = modifier,
        content = {
            placements.forEachIndexed { index, cell ->
                key(index) { FallingDisc(game.playerOfMove(index), ROWS - cell.row, index >= settled) }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val cellWidth = width / COLUMNS.toFloat()
        val cellHeight = height / ROWS.toFloat()
        val placeables = measurables.map {
            it.measure(Constraints.fixed(cellWidth.toInt(), cellHeight.toInt()))
        }
        layout(width, height) {
            placeables.forEachIndexed { index, placeable ->
                val cell = placements[index]
                placeable.place((cell.column * cellWidth).toInt(), ((ROWS - 1 - cell.row) * cellHeight).toInt())
            }
        }
    }
}

@Composable
private fun FallingDisc(player: Player, distance: Int, animate: Boolean) {
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    val duration = DropMotion.totalMillis(distance)
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(duration, easing = LinearEasing)) }
    Canvas(
        Modifier.graphicsLayer {
            translationY = -DropMotion.height(distance, progress.value * duration) * size.height
        },
    ) { drawDisc(player, size.minDimension * (HOLE_RADIUS + 0.03f)) }
}

/** Red has a ring and yellow a diamond, so the sides differ by shape as well as color. */
fun DrawScope.drawDisc(player: Player, radius: Float) {
    drawCircle(BoardColors.disc(player), radius)
    val mark = BoardColors.mark(player)
    when (player) {
        Player.RED -> drawCircle(mark, radius * 0.5f, style = Stroke(radius * 0.16f))
        Player.YELLOW -> {
            val r = radius * 0.55f
            val diamond = Path().apply {
                moveTo(center.x, center.y - r)
                lineTo(center.x + r, center.y)
                lineTo(center.x, center.y + r)
                lineTo(center.x - r, center.y)
                close()
            }
            drawPath(diamond, mark)
        }
    }
}

private fun Modifier.boardFace() = drawWithCache {
    val cellWidth = size.width / COLUMNS
    val cellHeight = size.height / ROWS
    val radius = minOf(cellWidth, cellHeight) * HOLE_RADIUS
    val centers = List(COLUMNS * ROWS) {
        Offset((it % COLUMNS + 0.5f) * cellWidth, (it / COLUMNS + 0.5f) * cellHeight)
    }
    val face = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(Offset.Zero, size))
        centers.forEach { addOval(Rect(it, radius)) }
    }
    val rim = Stroke(radius * 0.1f)
    onDrawBehind {
        drawPath(face, BoardColors.face)
        centers.forEach { drawCircle(BoardColors.rim, radius, it, style = rim) }
    }
}

/** Sweeps a line through each winning row once the final disc has landed. */
@Composable
private fun WinLines(win: Outcome.Win, delayMillis: Int, modifier: Modifier) {
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(Unit) { sweep.animateTo(1f, tween(450, delayMillis, FastOutSlowInEasing)) }
    Canvas(modifier.testTag("win-line")) {
        if (sweep.value == 0f) return@Canvas
        val cellWidth = size.width / COLUMNS
        val cellHeight = size.height / ROWS
        val radius = minOf(cellWidth, cellHeight) * HOLE_RADIUS
        fun center(cell: Cell) = Offset((cell.column + 0.5f) * cellWidth, (ROWS - 0.5f - cell.row) * cellHeight)
        for (line in win.lines) {
            val start = center(line.first())
            val end = start + (center(line.last()) - start) * sweep.value
            drawLine(BoardColors.back, start, end, radius * 0.42f, StrokeCap.Round)
            drawLine(BoardColors.win, start, end, radius * 0.24f, StrokeCap.Round)
            line.forEachIndexed { index, cell ->
                val reached = sweep.value * line.lastIndex >= index - 0.01f
                if (reached) drawCircle(BoardColors.win, radius, center(cell), style = Stroke(radius * 0.16f))
            }
        }
    }
}

@Composable
private fun ColumnTarget(game: Game, column: Int, onClick: () -> Unit, modifier: Modifier) {
    val discs = game.column(column)
    val name = stringResource(R.string.column, column + 1)
    val names = Player.entries.associateWith { stringResource(it.label) }
    val contents = when {
        discs.isEmpty() -> stringResource(R.string.column_empty)
        else -> stringResource(R.string.column_contents, discs.joinToString { names.getValue(it) })
    }
    val full = stringResource(R.string.column_full)
    Box(
        modifier
            .fillMaxHeight()
            .testTag("column-$column")
            .clickable(
                enabled = game.canDrop(column),
                onClickLabel = stringResource(R.string.drop_disc, names.getValue(game.nextPlayer)),
                onClick = onClick,
            )
            .semantics {
                contentDescription = name
                stateDescription = if (discs.size == ROWS) "$full. $contents" else contents
            },
    )
}
