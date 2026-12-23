package io.github.nathanbland.passandplay.dots

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.RoundFade
import io.github.nathanbland.passandplay.rememberBoardReady
import kotlin.math.roundToInt

private const val LINE_MILLIS = 200
private const val POP_DELAY = 140
private const val POP_MILLIS = 260

/** A line and then the box it closes. */
internal const val CLAIM_MILLIS = POP_DELAY + POP_MILLIS

/** The distance between dots, as a fraction of the board; half of it is left as a margin. */
private const val STEP = 1f / DOTS
private const val MARGIN = STEP / 2

/** Fixed colors, so the paper and the two sides look the same in any theme. */
internal object DotsColors {
    val paper = Color(0xFFFBF6E9)
    val guide = Color(0xFFE6DCC3)
    val dot = Color(0xFF2B2A33)
    val last = Color(0x66FFD21F)

    fun of(player: Player) = if (player == Player.ONE) Color(0xFF1D4FBF) else Color(0xFFFF9A1F)
    fun mark(player: Player) = if (player == Player.ONE) Color.White else Color(0xFF4A2300)
}

@Composable
internal fun DotsBoard(state: DotsAndBoxesState, round: Int, onMove: (Int) -> Boolean, modifier: Modifier) {
    val ready = rememberBoardReady()
    RoundFade(state, round, modifier) { shown ->
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(DotsColors.paper)) {
            Guides()
            shown.boxes.forEachIndexed { box, owner ->
                if (owner != null) key(box) { ClaimedBox(box, owner, shown.outcome, ready) }
            }
            shown.lines.forEachIndexed { move, owner ->
                if (owner != null) key(move) { DrawnLine(Line(move), owner, move == shown.last?.move, ready) }
            }
            Dots()
            for (move in 0 until LINES) LineTarget(shown, Line(move), onMove)
        }
    }
}

/** Places a child using fractions of the board's size. */
private fun Modifier.area(left: Float, top: Float, width: Float, height: Float) = layout { measurable, constraints ->
    val w = constraints.maxWidth
    val h = constraints.maxHeight
    val placeable = measurable.measure(Constraints.fixed((width * w).roundToInt(), (height * h).roundToInt()))
    layout(w, h) { placeable.place((left * w).roundToInt(), (top * h).roundToInt()) }
}

/** Faint tracks showing where lines can go. */
@Composable
private fun Guides() {
    Canvas(Modifier.fillMaxSize()) {
        val step = size.width * STEP
        for (i in 0 until DOTS) {
            val at = step / 2 + i * step
            val end = size.width - step / 2
            drawLine(DotsColors.guide, Offset(step / 2, at), Offset(end, at), step * 0.035f)
            drawLine(DotsColors.guide, Offset(at, step / 2), Offset(at, end), step * 0.035f)
        }
    }
}

@Composable
private fun Dots() {
    Canvas(Modifier.fillMaxSize()) {
        val step = size.width * STEP
        for (row in 0 until DOTS) {
            for (column in 0 until DOTS) {
                drawCircle(DotsColors.dot, step * 0.11f, Offset((column + 0.5f) * step, (row + 0.5f) * step))
            }
        }
    }
}

/** Grows from one dot to the other when it is first drawn. */
@Composable
private fun DrawnLine(line: Line, owner: Player, last: Boolean, ready: () -> Boolean) {
    val progress = remember { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(LINE_MILLIS, easing = FastOutSlowInEasing)) }
    Canvas(Modifier.fillMaxSize()) {
        val step = size.width * STEP
        val start = Offset((line.column + 0.5f) * step, (line.row + 0.5f) * step)
        val along = if (line.horizontal) Offset(step, 0f) else Offset(0f, step)
        val end = start + along * progress.value
        if (progress.value == 0f) return@Canvas
        if (last) drawLine(DotsColors.last, start, end, step * 0.32f, StrokeCap.Round)
        drawLine(DotsColors.of(owner), start, end, step * 0.13f, StrokeCap.Round)
    }
}

/** Pops in once its last side arrives. When the game ends, the loser's boxes fade back. */
@Composable
private fun ClaimedBox(box: Int, owner: Player, outcome: Outcome, ready: () -> Boolean) {
    val pop = remember { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, tween(POP_MILLIS, POP_DELAY, CubicBezierEasing(0.3f, 1.6f, 0.6f, 1f)))
    }
    val lost = outcome is Outcome.Win && outcome.player != owner
    val alpha by animateFloatAsState(if (lost) 0.3f else 1f, tween(POP_MILLIS), label = "result")
    val row = box / SIZE
    val column = box % SIZE
    val name = stringResource(R.string.dots_box, row + 1, column + 1)
    val claimedBy = stringResource(R.string.dots_claimed, stringResource(owner.dotsName))
    Canvas(
        Modifier
            .area(MARGIN + column * STEP, MARGIN + row * STEP, STEP, STEP)
            .testTag("box-$box")
            .semantics {
                contentDescription = name
                stateDescription = claimedBy
            }
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
                this.alpha = if (pop.value == 0f) 0f else alpha
            },
    ) { drawPiece(owner, size.minDimension * 0.42f) }
}

/**
 * The part of the board closer to this line than to any other: a diamond, squared off on the outside
 * for lines on the edge. Together they cover the board without overlapping.
 */
private fun targetShape(line: Line): Shape = GenericShape { size, _ ->
    val (w, h) = size
    val across = if (line.horizontal) line.row else line.column
    val before = across == 0
    val after = across == SIZE
    moveTo(0f, if (before && !line.horizontal) 0f else h / 2)
    if (line.horizontal) {
        if (before) { lineTo(0f, 0f); lineTo(w, 0f) } else lineTo(w / 2, 0f)
        lineTo(w, h / 2)
        if (after) { lineTo(w, h); lineTo(0f, h) } else lineTo(w / 2, h)
    } else {
        lineTo(w / 2, 0f)
        if (after) { lineTo(w, 0f); lineTo(w, h) } else lineTo(w, h / 2)
        lineTo(w / 2, h)
        if (before) lineTo(0f, h)
    }
    close()
}

@Composable
private fun LineTarget(state: DotsAndBoxesState, line: Line, onMove: (Int) -> Boolean) {
    val name = stringResource(
        if (line.horizontal) R.string.dots_horizontal else R.string.dots_vertical, line.row + 1, line.column + 1,
    )
    val owner = state.lines[line.move]
    val contents = if (owner == null) {
        stringResource(R.string.dots_open)
    } else {
        stringResource(R.string.dots_drawn, stringResource(owner.dotsName))
    }
    val shape = remember(line.move) { targetShape(line) }
    val x = MARGIN + line.column * STEP - if (line.horizontal) 0f else STEP / 2
    val y = MARGIN + line.row * STEP - if (line.horizontal) STEP / 2 else 0f
    Box(
        Modifier
            .area(x, y, STEP, STEP)
            .testTag("line-${line.move}")
            .clip(shape)
            .clickable(state.canDraw(line.move), stringResource(R.string.dots_draw)) { onMove(line.move) }
            .semantics {
                contentDescription = name
                stateDescription = contents
            },
    )
}
