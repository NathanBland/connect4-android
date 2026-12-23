package io.github.nathanbland.passandplay.reversi

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.nathanbland.passandplay.CellGrid
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.isOver
import io.github.nathanbland.passandplay.rememberBoardReady
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private const val FLIP_MILLIS = 300
private const val STAGGER_MILLIS = 30
private const val DISC_RADIUS = 0.41f // of a cell

/** Fixed colors, so the board and discs look the same whatever the theme is. */
internal object ReversiColors {
    val board = Color(0xFF1F8A5B)
    val line = Color(0xFF0E5134)
    val last = Color(0xFFFF7043)
}

/** Discs turn over in a ripple: the further from the placed disc, the later. */
private fun flipDelay(state: ReversiState, square: Int): Int {
    val from = state.last ?: return 0
    if (!state.wasFlipped(square)) return 0
    val distance = max(abs(square / SIZE - from / SIZE), abs(square % SIZE - from % SIZE))
    return (distance - 1) * STAGGER_MILLIS
}

/** How long the last move takes to finish turning discs over. */
internal fun flipMillis(state: ReversiState): Int =
    (0 until SQUARES).filter(state::wasFlipped).maxOfOrNull { flipDelay(state, it) + FLIP_MILLIS } ?: 0

/** A black disc with a pale rim, or a white one with a dark rim, so both stand out anywhere. */
internal fun DrawScope.drawReversiDisc(black: Boolean, radius: Float, at: Offset = center) {
    drawCircle(Color.Black.copy(alpha = 0.25f), radius, at + Offset(0f, radius * 0.1f))
    val colors = if (black) {
        listOf(Color(0xFF50565E), Color(0xFF0B0D10))
    } else {
        listOf(Color.White, Color(0xFFD3D8DC))
    }
    val light = at - Offset(radius * 0.35f, radius * 0.35f)
    drawCircle(Brush.radialGradient(colors, light, radius * 1.7f), radius, at)
    val rim = if (black) Color(0xFFAEB4BA) else Color(0xFF3C4043)
    drawCircle(rim, radius * 0.97f, at, style = Stroke(radius * 0.07f))
}

@Composable
internal fun ReversiBoard(state: ReversiState, onMove: (Int) -> Boolean) {
    val ready = rememberBoardReady()
    val settle = flipMillis(state)
    // Legal move hints and the final result wait for the discs to finish turning.
    val reveal = remember(state) { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(reveal) { reveal.animateTo(1f, tween(150, settle)) }
    val winner = remember(state) {
        if (state.isOver) state.count(state.first).compareTo(state.count(state.first.other)) else 0
    }

    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(ReversiColors.board)
            .drawBehind { drawLines() },
        Alignment.Center,
    ) {
        val black = stringResource(R.string.reversi_black)
        val white = stringResource(R.string.reversi_white)
        val blackDisc = stringResource(R.string.reversi_disc, black)
        val whiteDisc = stringResource(R.string.reversi_disc, white)
        val empty = stringResource(R.string.reversi_empty)
        val open = stringResource(R.string.reversi_open)
        val lastMove = stringResource(R.string.reversi_last)
        val place = stringResource(R.string.reversi_place, if (state.turn == state.first) black else white)
        CellGrid(SIZE, SIZE, Modifier.fillMaxSize()) { row, column, cell ->
            val square = row * SIZE + column
            val owner = state[square]
            val legal = state.isLegal(square)
            val name = stringResource(R.string.reversi_square, row + 1, column + 1)
            val contents = when {
                owner == null -> if (legal) open else empty
                else -> (if (owner == state.first) blackDisc else whiteDisc) +
                    if (state.last == square) ", $lastMove" else ""
            }
            Box(
                cell
                    .fillMaxSize()
                    .testTag("cell-$square")
                    .clickable(legal, place) { onMove(square) }
                    .semantics {
                        contentDescription = name
                        stateDescription = contents
                    },
            ) {
                if (owner != null) {
                    val isBlack = owner == state.first
                    val lost = winner != 0 && isBlack != (winner > 0)
                    Disc(isBlack, state.last == square, flipDelay(state, square), ready) {
                        if (lost) 1f - 0.6f * reveal.value else 1f
                    }
                } else if (legal) {
                    val color = if (state.turn == state.first) Color.Black else Color.White
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(color.copy(alpha = 0.45f * reveal.value), size.minDimension * 0.13f)
                    }
                }
            }
        }
        if (state.isOver) Score(state, Modifier.graphicsLayer { alpha = reveal.value })
    }
}

/**
 * One disc. It pops in when placed, and turns over when its color changes: squashed edge on at the
 * half way point, which is where the color swaps.
 */
@Composable
private fun Disc(black: Boolean, last: Boolean, delay: Int, ready: () -> Boolean, alpha: () -> Float) {
    val pop = remember { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 900f)) }

    val shown = remember { booleanArrayOf(black) }
    val turn = remember(black) {
        Animatable(if (shown[0] == black) 1f else 0f).also { shown[0] = black }
    }
    LaunchedEffect(turn) { turn.animateTo(1f, tween(FLIP_MILLIS, delay, FastOutSlowInEasing)) }

    Canvas(
        Modifier.fillMaxSize().graphicsLayer {
            val angle = turn.value * PI.toFloat()
            val lift = 1f + 0.14f * sin(angle)
            scaleX = pop.value * lift * abs(cos(angle)).coerceAtLeast(0.08f)
            scaleY = pop.value * lift
            this.alpha = alpha()
        },
    ) {
        val radius = size.minDimension * DISC_RADIUS
        drawReversiDisc(if (turn.value < 0.5f) !black else black, radius)
        if (last) drawCircle(ReversiColors.last, radius * 0.22f)
    }
}

private fun DrawScope.drawLines() {
    val width = size.width / SIZE
    val height = size.height / SIZE
    val stroke = size.minDimension / 300
    for (i in 1 until SIZE) {
        drawLine(ReversiColors.line, Offset(i * width, 0f), Offset(i * width, size.height), stroke)
        drawLine(ReversiColors.line, Offset(0f, i * height), Offset(size.width, i * height), stroke)
    }
    for (row in listOf(2, 6)) for (column in listOf(2, 6)) {
        drawCircle(ReversiColors.line, stroke * 3.5f, Offset(column * width, row * height))
    }
}

/** The final count of each color, over the middle of the board. */
@Composable
private fun Score(state: ReversiState, modifier: Modifier) {
    val black = state.count(state.first)
    val white = state.count(state.first.other)
    val description = stringResource(R.string.reversi_score, black, white)
    Row(
        modifier
            .testTag("reversi-score")
            .clearAndSetSemantics { contentDescription = description }
            .background(Color(0xE6101418), CircleShape)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val style = MaterialTheme.typography.headlineSmall
        Canvas(Modifier.size(24.dp)) { drawReversiDisc(true, size.minDimension / 2) }
        Text("$black", color = Color.White, style = style)
        Text("–", color = Color.White, style = style)
        Text("$white", color = Color.White, style = style)
        Canvas(Modifier.size(24.dp)) { drawReversiDisc(false, size.minDimension / 2) }
    }
}
