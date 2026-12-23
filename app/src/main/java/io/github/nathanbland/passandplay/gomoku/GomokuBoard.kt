package io.github.nathanbland.passandplay.gomoku

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.nathanbland.passandplay.CellGrid
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.RoundFade
import io.github.nathanbland.passandplay.isOver
import io.github.nathanbland.passandplay.rememberBoardReady

private const val STONE_RADIUS = 0.45f // of a cell
private const val PLACE_MILLIS = 160
private const val SWEEP_MILLIS = 280

/** Fixed colors: the board and stones must stay recognizable whatever the wallpaper is. */
internal object GomokuColors {
    val wood = Color(0xFFDCAE68)
    val woodLight = Color(0xFFEAC383)
    val line = Color(0xFF5C3D1A)
    val mark = Color(0xFFE5383B)
}

internal fun DrawScope.drawStone(black: Boolean, radius: Float, at: Offset = center) {
    val colors = if (black) {
        listOf(Color(0xFF5A5A62), Color(0xFF0C0C0F))
    } else {
        listOf(Color.White, Color(0xFFDAD6CC))
    }
    drawCircle(
        Brush.radialGradient(colors, at - Offset(radius, radius) * 0.35f, radius * 1.4f),
        radius,
        at,
    )
    // A contrasting rim keeps each color visible on any background.
    val rim = if (black) Color(0xFF9A948A) else Color(0xFF4A443C)
    drawCircle(rim, radius * 0.96f, at, style = Stroke(radius * 0.08f))
}

@Composable
internal fun GomokuBoard(state: GomokuState, round: Int, onMove: (Int) -> Boolean, modifier: Modifier) {
    val ready = rememberBoardReady()
    val move by rememberUpdatedState(onMove)
    // Stable, so that only the points that change recompose.
    val tap = remember { { point: Int -> move(point); Unit } }
    RoundFade(state, round, modifier) { shown ->
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).drawBehind { drawWood() }) {
            CellGrid(SIZE, SIZE, Modifier.fillMaxSize()) { row, column, cellModifier ->
                val point = row * SIZE + column
                val stone = shown[point]?.let { it == shown.first }
                Point(point, stone, point == shown.lastMove, shown.isOver, ready, tap, cellModifier)
            }
            if (shown.winningLines.isNotEmpty()) WinLines(shown.winningLines, ready)
        }
    }
}

/** One intersection. [black] is null while it is empty. */
@Composable
private fun Point(
    point: Int,
    black: Boolean?,
    last: Boolean,
    over: Boolean,
    ready: () -> Boolean,
    onTap: (Int) -> Unit,
    modifier: Modifier,
) {
    val name = stringResource(R.string.gomoku_point, point / SIZE + 1, point % SIZE + 1)
    val contents = stringResource(
        when (black) {
            null -> R.string.gomoku_empty
            true -> if (last) R.string.gomoku_black_last else R.string.gomoku_black_stone
            false -> if (last) R.string.gomoku_white_last else R.string.gomoku_white_stone
        },
    )
    val place = stringResource(R.string.gomoku_place)
    Box(
        modifier
            .fillMaxHeight()
            .testTag("point-$point")
            .clickable(black == null && !over, place) { onTap(point) }
            .semantics {
                contentDescription = name
                stateDescription = contents
            },
    ) {
        if (black != null) Stone(black, last, ready)
    }
}

@Composable
private fun Stone(black: Boolean, last: Boolean, ready: () -> Boolean) {
    val placed = remember { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(Unit) { placed.animateTo(1f, tween(PLACE_MILLIS, easing = FastOutSlowInEasing)) }
    Canvas(
        Modifier.fillMaxSize().graphicsLayer {
            alpha = placed.value
            scaleX = 1.6f - 0.6f * placed.value
            scaleY = scaleX
        },
    ) {
        val radius = size.minDimension * STONE_RADIUS
        drawStone(black, radius)
        if (last) drawCircle(GomokuColors.mark, radius * 0.32f)
    }
}

private fun DrawScope.drawWood() {
    drawRect(Brush.linearGradient(listOf(GomokuColors.woodLight, GomokuColors.wood)))
    val cell = size.width / SIZE
    val end = size.width - cell / 2
    for (i in 0 until SIZE) {
        val at = (i + 0.5f) * cell
        drawLine(GomokuColors.line, Offset(cell / 2, at), Offset(end, at), cell * 0.05f, StrokeCap.Square)
        drawLine(GomokuColors.line, Offset(at, cell / 2), Offset(at, end), cell * 0.05f, StrokeCap.Square)
    }
    for ((column, row) in listOf(3 to 3, 11 to 3, 7 to 7, 3 to 11, 11 to 11)) {
        drawCircle(GomokuColors.line, cell * 0.13f, Offset((column + 0.5f) * cell, (row + 0.5f) * cell))
    }
}

/** Sweeps a line through each winning run once the final stone is down. */
@Composable
private fun WinLines(lines: List<List<Int>>, ready: () -> Boolean) {
    val sweep = remember { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(Unit) { sweep.animateTo(1f, tween(SWEEP_MILLIS, PLACE_MILLIS, FastOutSlowInEasing)) }
    Canvas(Modifier.fillMaxSize().testTag("win-line")) {
        if (sweep.value == 0f) return@Canvas
        val cell = size.width / SIZE
        fun center(point: Int) = Offset((point % SIZE + 0.5f) * cell, (point / SIZE + 0.5f) * cell)
        for (line in lines) {
            val start = center(line.first())
            val end = start + (center(line.last()) - start) * sweep.value
            drawLine(Color.White, start, end, cell * 0.34f, StrokeCap.Round)
            drawLine(GomokuColors.mark, start, end, cell * 0.2f, StrokeCap.Round)
        }
    }
}
