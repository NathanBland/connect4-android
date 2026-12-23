package io.github.nathanbland.passandplay.ultimate

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.nathanbland.passandplay.CellGrid
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.RoundFade
import io.github.nathanbland.passandplay.rememberBoardReady

private const val MARK_MILLIS = 200
private const val BIG_DELAY = 100
private const val SWEEP_DELAY = 220
private const val SWEEP_MILLIS = 220

/** Fixed colors: the board and marks must stay recognizable whatever the wallpaper is. */
internal object UltimateColors {
    val back = Color(0xFF151927)
    val closed = Color(0xFF232838)
    val open = Color(0xFF3A4563)
    val grid = Color(0xFF66708C)
    val highlight = Color(0xFFFFC928)
    val x = Color(0xFFF4544E)
    val o = Color(0xFF2E9DF0)
}

/** An X or an O drawn as strokes, up to [progress] from 0 to 1. */
internal fun DrawScope.drawMark(x: Boolean, radius: Float, at: Offset = center, progress: Float = 1f) {
    if (progress <= 0f) return
    val width = radius * 0.3f
    if (x) {
        val r = radius * 0.72f
        fun stroke(from: Offset, to: Offset, part: Float) {
            if (part > 0f) drawLine(UltimateColors.x, from, from + (to - from) * part.coerceAtMost(1f), width, StrokeCap.Round)
        }
        stroke(at + Offset(-r, -r), at + Offset(r, r), progress * 2)
        stroke(at + Offset(r, -r), at + Offset(-r, r), progress * 2 - 1)
    } else {
        val r = radius * 0.8f
        drawArc(
            UltimateColors.o, -90f, 360f * progress, useCenter = false,
            topLeft = at - Offset(r, r), size = Size(r * 2, r * 2),
            style = Stroke(width, cap = StrokeCap.Round),
        )
    }
}

@Composable
internal fun UltimateBoard(state: UltimateState, round: Int, onMove: (Int) -> Boolean, modifier: Modifier) {
    val ready = rememberBoardReady()
    val move by rememberUpdatedState(onMove)
    // Stable, so that only the boards that change recompose.
    val tap = remember { { cell: Int -> move(cell); Unit } }
    RoundFade(state, round, modifier) { shown ->
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).drawBehind { drawRect(UltimateColors.back) }) {
            CellGrid(3, 3, Modifier.fillMaxSize()) { row, column, boardModifier ->
                val board = row * 3 + column
                SmallBoard(
                    board,
                    shown.cells(board),
                    shown.winner(board)?.let { it == shown.first },
                    shown.isClosed(board),
                    shown.isPlayable(board),
                    shown.lastMove?.takeIf { it / 9 == board }?.rem(9),
                    shown.first,
                    ready,
                    tap,
                    boardModifier.fillMaxHeight().padding(3.dp),
                )
            }
            if (shown.winningLines.isNotEmpty()) WinLines(shown.winningLines, ready)
        }
    }
}

/** One of the nine boards. [wonByX] is null unless somebody has won it. */
@Composable
private fun SmallBoard(
    board: Int,
    cells: List<Player?>,
    wonByX: Boolean?,
    closed: Boolean,
    playable: Boolean,
    last: Int?,
    first: Player,
    ready: () -> Boolean,
    onTap: (Int) -> Unit,
    modifier: Modifier,
) {
    val name = stringArrayResource(R.array.ultimate_boards)[board]
    val status = stringResource(
        when {
            wonByX == true -> R.string.ultimate_won_x
            wonByX == false -> R.string.ultimate_won_o
            closed -> R.string.ultimate_drawn
            playable -> R.string.ultimate_playable
            else -> R.string.ultimate_waiting
        },
    )
    val glow = animateFloatAsState(if (playable) 1f else 0f, tween(MARK_MILLIS), label = "glow")
    // Marks fade back where nobody can play, and further under a big X or O.
    val strength = animateFloatAsState(
        when {
            wonByX != null -> 0.25f
            closed -> 0.35f
            playable -> 1f
            else -> 0.55f
        },
        tween(MARK_MILLIS),
        label = "strength",
    )
    Box(
        modifier
            .testTag("board-$board")
            .semantics {
                contentDescription = name
                stateDescription = status
            }
            .drawBehind { drawSmallBoard(glow.value) },
    ) {
        CellGrid(3, 3, Modifier.fillMaxSize().padding(3.dp)) { row, column, cellModifier ->
            val cell = row * 3 + column
            Cell(
                board * 9 + cell,
                name,
                cells[cell]?.let { it == first },
                cell == last,
                playable,
                strength,
                ready,
                onTap,
                cellModifier.fillMaxHeight(),
            )
        }
        if (wonByX != null) BigMark(wonByX, ready)
        if (closed && wonByX == null) {
            // Hatched over: a drawn board is spent and belongs to nobody.
            Canvas(Modifier.fillMaxSize()) {
                val width = size.width * 0.03f
                for (i in 1..5) {
                    val d = size.width * i / 3
                    drawLine(
                        UltimateColors.grid,
                        Offset(minOf(d, size.width), maxOf(d - size.width, 0f)),
                        Offset(maxOf(d - size.width, 0f), minOf(d, size.width)),
                        width,
                        StrokeCap.Round,
                    )
                }
            }
        }
    }
}

@Composable
private fun Cell(
    move: Int,
    boardName: String,
    x: Boolean?,
    last: Boolean,
    playable: Boolean,
    strength: State<Float>,
    ready: () -> Boolean,
    onTap: (Int) -> Unit,
    modifier: Modifier,
) {
    val description = stringResource(R.string.ultimate_cell, boardName, move % 9 / 3 + 1, move % 3 + 1)
    val contents = stringResource(
        when (x) {
            null -> R.string.ultimate_empty
            true -> R.string.ultimate_x
            false -> R.string.ultimate_o
        },
    )
    val place = stringResource(R.string.ultimate_place)
    Box(
        modifier
            .testTag("cell-$move")
            .clickable(playable && x == null, place) { onTap(move) }
            .semantics {
                contentDescription = description
                stateDescription = contents
            }
            .drawBehind {
                if (last) {
                    drawRoundRect(
                        UltimateColors.highlight,
                        alpha = 0.4f,
                        cornerRadius = CornerRadius(size.width * 0.2f),
                    )
                }
            },
    ) {
        // The last move stays bright even on a board that has faded back.
        if (x != null) Mark(x, ready, Modifier.graphicsLayer { alpha = if (last) 1f else strength.value })
    }
}

@Composable
private fun Mark(x: Boolean, ready: () -> Boolean, modifier: Modifier) {
    val drawn = remember { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(Unit) { drawn.animateTo(1f, tween(MARK_MILLIS, easing = FastOutSlowInEasing)) }
    Canvas(modifier.fillMaxSize()) { drawMark(x, size.minDimension * 0.42f, progress = drawn.value) }
}

@Composable
private fun BigMark(x: Boolean, ready: () -> Boolean) {
    val drawn = remember { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(Unit) { drawn.animateTo(1f, tween(MARK_MILLIS, BIG_DELAY, FastOutSlowInEasing)) }
    Canvas(Modifier.fillMaxSize()) { drawMark(x, size.minDimension * 0.44f, progress = drawn.value) }
}

/** The background and grid of a small board; [glow] is how strongly it invites a move. */
private fun DrawScope.drawSmallBoard(glow: Float) {
    val corner = CornerRadius(size.width * 0.08f)
    drawRoundRect(UltimateColors.closed, cornerRadius = corner)
    drawRoundRect(UltimateColors.open, cornerRadius = corner, alpha = glow)
    val inset = 3.dp.toPx()
    val third = (size.width - 2 * inset) / 3
    val width = size.width * 0.015f
    for (i in 1..2) {
        val at = inset + i * third
        drawLine(UltimateColors.grid, Offset(at, inset * 2), Offset(at, size.height - inset * 2), width)
        drawLine(UltimateColors.grid, Offset(inset * 2, at), Offset(size.width - inset * 2, at), width)
    }
    drawRoundRect(
        UltimateColors.highlight,
        cornerRadius = corner,
        style = Stroke(size.width * 0.03f),
        alpha = glow,
    )
}

/** Sweeps a line through each winning row of boards, after the last big mark is drawn. */
@Composable
private fun WinLines(lines: List<List<Int>>, ready: () -> Boolean) {
    val sweep = remember { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(Unit) { sweep.animateTo(1f, tween(SWEEP_MILLIS, SWEEP_DELAY, FastOutSlowInEasing)) }
    Canvas(Modifier.fillMaxSize().testTag("win-line")) {
        if (sweep.value == 0f) return@Canvas
        val cell = size.width / 3
        fun center(board: Int) = Offset((board % 3 + 0.5f) * cell, (board / 3 + 0.5f) * cell)
        for (line in lines) {
            val start = center(line.first())
            val end = start + (center(line.last()) - start) * sweep.value
            drawLine(UltimateColors.back, start, end, cell * 0.16f, StrokeCap.Round)
            drawLine(UltimateColors.highlight, start, end, cell * 0.09f, StrokeCap.Round)
        }
    }
}
