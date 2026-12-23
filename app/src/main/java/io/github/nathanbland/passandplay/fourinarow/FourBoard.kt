package io.github.nathanbland.passandplay.fourinarow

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.nathanbland.passandplay.LeftToRight
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.rememberBoardReady

private const val HOLE_RADIUS = 0.41f // of a cell
private const val CLEAR_MILLIS = 380

/** Fixed colors: the board and discs must stay recognizable whatever the wallpaper is. */
internal object BoardColors {
    val face = Color(0xFF2456C8)
    val rim = Color(0xFF1A429E)
    val back = Color(0xFF0E1D45)
    val win = Color.White

    fun disc(player: Player) = if (player == Player.ONE) Color(0xFFE5383B) else Color(0xFFFFC928)
    fun mark(player: Player) = if (player == Player.ONE) Color(0xFF8E1116) else Color(0xFF8A5A00)
}

/** What the grid shows, for either game played on it. */
internal data class GridView(
    val round: Int,
    val discs: List<PlacedDisc>,
    val popped: PopOutState.Popped?,
    val winningLines: List<List<Cell>>,
    /** How long the last move takes to land, so the winning line can wait for it. */
    val landMillis: Int,
)

/**
 * The grid, drawn in layers: dark backing, discs, then a blue face with holes cut in it, so the
 * discs really do fall behind the board. Animated values are read only while drawing, so a falling
 * disc never triggers recomposition or layout. [targets] goes on top and handles taps.
 */
@Composable
internal fun DiscGrid(view: GridView, modifier: Modifier, targets: @Composable BoxScope.() -> Unit) = LeftToRight {
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(BoardColors.back)) {
        AnimatedContent(
            targetState = view,
            contentKey = GridView::round,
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
            Discs(shown, Modifier.fillMaxSize().graphicsLayer { translationY = clear * size.height })
        }
        Spacer(Modifier.fillMaxSize().boardFace())
        if (view.winningLines.isNotEmpty()) {
            key(view.round) { WinLines(view, Modifier.fillMaxSize()) }
        }
        targets()
    }
}

@Composable
private fun Discs(view: GridView, modifier: Modifier) {
    val ready = rememberBoardReady()
    // A popped disc sits one row below the grid, and falls there from the bottom row.
    val placed = view.discs + listOfNotNull(view.popped?.let { PlacedDisc(it.disc, Cell(it.column, -1)) })
    Layout(
        modifier = modifier,
        content = {
            for ((disc, cell) in placed) key(disc.id) { FallingDisc(disc.player, cell.row, ready) }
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
                val cell = placed[index].cell
                placeable.place((cell.column * cellWidth).toInt(), ((ROWS - 1 - cell.row) * cellHeight).toInt())
            }
        }
    }
}

/** Falls from the top when it first appears, and from its old row when a pop lowers its column. */
@Composable
private fun FallingDisc(player: Player, row: Int, ready: () -> Boolean) {
    val fallenFrom = remember { intArrayOf(if (ready()) ROWS else row) }
    val distance = remember(row) { (fallenFrom[0] - row).coerceAtLeast(0).also { fallenFrom[0] = row } }
    val progress = remember(row) { Animatable(0f) }
    val duration = DropMotion.totalMillis(distance)
    LaunchedEffect(progress) { progress.animateTo(1f, tween(duration, easing = LinearEasing)) }
    Canvas(
        Modifier.graphicsLayer {
            translationY = -DropMotion.height(distance, progress.value * duration) * size.height
        },
    ) { drawDisc(player, size.minDimension * (HOLE_RADIUS + 0.03f)) }
}

/** Red has a ring and yellow a diamond, so the sides differ by shape as well as color. */
internal fun DrawScope.drawDisc(player: Player, radius: Float, at: Offset = center) {
    drawCircle(BoardColors.disc(player), radius, at)
    val mark = BoardColors.mark(player)
    when (player) {
        Player.ONE -> drawCircle(mark, radius * 0.5f, at, style = Stroke(radius * 0.16f))
        Player.TWO -> {
            val r = radius * 0.55f
            val diamond = Path().apply {
                moveTo(at.x, at.y - r)
                lineTo(at.x + r, at.y)
                lineTo(at.x, at.y + r)
                lineTo(at.x - r, at.y)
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
private fun WinLines(view: GridView, modifier: Modifier) {
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(Unit) { sweep.animateTo(1f, tween(450, view.landMillis, FastOutSlowInEasing)) }
    Canvas(modifier.testTag("win-line")) {
        if (sweep.value == 0f) return@Canvas
        val cellWidth = size.width / COLUMNS
        val cellHeight = size.height / ROWS
        val radius = minOf(cellWidth, cellHeight) * HOLE_RADIUS
        fun center(cell: Cell) = Offset((cell.column + 0.5f) * cellWidth, (ROWS - 0.5f - cell.row) * cellHeight)
        for (line in view.winningLines) {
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
