package io.github.nathanbland.passandplay.alike

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.RoundFade
import io.github.nathanbland.passandplay.rememberBoardReady

private const val DROP_MILLIS = 200

/** Fixed colors, so that light and dark pieces stand out in any theme. */
internal object AlikeColors {
    val table = Color(0xFF4F747A)
    val board = Color(0xFF36575E)
    val cell = Color(0xFF6E959A)
    val light = Color(0xFFFFF4D6)
    val ink = Color(0xFF17131F)
    val highlight = Color(0xFFFFC928)
}

/**
 * A piece filling a cell [cell] pixels across. The traits differ in outline and lightness, never in
 * hue: large or small, cream or near black, circle or square, and with or without a hole.
 */
internal fun DrawScope.drawPiece(piece: Int, cell: Float, at: Offset = center, scale: Float = 1f) {
    val radius = cell * scale * if (Trait.SMALL.of(piece)) 0.27f else 0.43f
    val square = Trait.SQUARE.of(piece)
    fun Path.outline(r: Float) {
        // A square a little narrower than the circle looks the same size.
        val half = if (square) r * 0.9f else r
        val bounds = Rect(at.x - half, at.y - half, at.x + half, at.y + half)
        if (square) addRect(bounds) else addOval(bounds)
    }
    val shape = Path().apply {
        fillType = PathFillType.EvenOdd
        outline(radius)
        if (Trait.HOLLOW.of(piece)) outline(radius * 0.48f)
    }
    val dark = Trait.DARK.of(piece)
    drawPath(shape, if (dark) AlikeColors.ink else AlikeColors.light)
    drawPath(shape, if (dark) AlikeColors.light else AlikeColors.ink, style = Stroke(cell * 0.025f))
}

/** Where a piece waits, as a column and row of the 6 by 6 table around the board. */
private fun trayPlace(piece: Int): Pair<Int, Int> {
    // Each side holds one mix of color and shape, in the order large to small, solid to hollow.
    val along = 1 + (if (Trait.SMALL.of(piece)) 2 else 0) + if (Trait.HOLLOW.of(piece)) 1 else 0
    return when {
        !Trait.SQUARE.of(piece) -> along to if (Trait.DARK.of(piece)) SIZE + 1 else 0
        else -> (if (Trait.DARK.of(piece)) SIZE + 1 else 0) to along
    }
}

@Composable
internal fun AlikeBoard(state: AlikeState, round: Int, onMove: (Int) -> Boolean, modifier: Modifier) {
    val ready = rememberBoardReady()
    RoundFade(state, round, modifier) { shown ->
        BoxWithConstraints(
            Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).drawBehind { drawTable() },
        ) {
            val unit = maxWidth / (SIZE + 2)
            for (piece in 0 until PIECES) {
                val (column, row) = trayPlace(piece)
                Waiting(shown, piece, onMove, Modifier.at(column, row, unit))
            }
            for (cell in 0 until CELLS) {
                Square(shown, cell, ready, onMove, Modifier.at(cell % SIZE + 1, cell / SIZE + 1, unit))
            }
            if (shown.winningLines.isNotEmpty()) {
                WinLines(shown.winningLines, ready, Modifier.offset(unit, unit).size(unit * SIZE))
            }
        }
    }
}

private fun Modifier.at(column: Int, row: Int, unit: Dp) = offset(unit * column, unit * row).size(unit)

private fun DrawScope.drawTable() {
    drawRect(AlikeColors.table)
    val unit = size.width / (SIZE + 2)
    drawRoundRect(
        AlikeColors.board, Offset(unit, unit) * 0.96f, Size(unit, unit) * (SIZE + 0.08f), CornerRadius(unit * 0.2f),
    )
}

/** A piece beside the board: still to be used, in hand, or already gone. */
@Composable
private fun Waiting(state: AlikeState, piece: Int, onMove: (Int) -> Boolean, modifier: Modifier) {
    val used = piece in state.board
    val inHand = state.hand == piece
    val name = describe(piece)
    val status = stringResource(
        when {
            used -> R.string.alike_used
            inHand -> R.string.alike_in_hand
            else -> R.string.alike_waiting
        },
    )
    val label = stringResource(R.string.alike_give, stringResource(state.turn.other.alikeName))
    val choosable = state.canGive(piece)
    Box(
        modifier
            .testTag("piece-$piece")
            .clickable(choosable, label) { onMove(give(piece)) }
            .semantics {
                contentDescription = name
                stateDescription = status
            }
            .drawBehind {
                val inset = size.width * 0.04f
                val corner = CornerRadius(size.width * 0.2f)
                val box = Size(size.width - 2 * inset, size.height - 2 * inset)
                // A lit tile behind every piece that can be chosen, and a bright one for the piece in hand.
                if (choosable) drawRoundRect(AlikeColors.cell, Offset(inset, inset), box, corner)
                if (inHand) drawRoundRect(AlikeColors.highlight, Offset(inset, inset), box, corner)
                if (used) {
                    drawCircle(AlikeColors.board, size.width * 0.08f)
                } else {
                    drawPiece(piece, size.width, scale = 0.92f)
                }
            },
    )
}

@Composable
private fun Square(
    state: AlikeState,
    cell: Int,
    ready: () -> Boolean,
    onMove: (Int) -> Boolean,
    modifier: Modifier,
) {
    val piece = state.board[cell]
    val name = stringResource(R.string.alike_cell, cell / SIZE + 1, cell % SIZE + 1)
    val contents = if (piece == null) stringResource(R.string.alike_empty) else describe(piece)
    val label = state.hand?.let { stringResource(R.string.alike_put, describe(it)) }
    val open = state.canPlace(cell)
    val won = state.winningLines.any { cell in it }
    val last = state.lastCell == cell
    Box(
        modifier
            .testTag("cell-$cell")
            .clickable(open, label) { onMove(place(cell)) }
            .semantics {
                contentDescription = name
                stateDescription = contents
            }
            .drawBehind {
                drawCircle(if (won) AlikeColors.highlight else AlikeColors.cell, size.width * 0.47f)
                if (open) drawCircle(AlikeColors.highlight, size.width * 0.08f)
                if (last && !won) {
                    drawCircle(AlikeColors.highlight, size.width * 0.47f, style = Stroke(size.width * 0.06f))
                }
            },
    ) {
        if (piece != null) Placed(piece, ready)
    }
}

@Composable
private fun Placed(piece: Int, ready: () -> Boolean) {
    val drop = remember { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(Unit) { drop.animateTo(1f, tween(DROP_MILLIS, easing = FastOutSlowInEasing)) }
    Canvas(Modifier.fillMaxSize()) {
        drawPiece(piece, size.width, scale = 0.85f * (1.3f - 0.3f * drop.value))
    }
}

/** A thin line through each winning row, column or diagonal, thin enough to leave the holes readable. */
@Composable
private fun WinLines(lines: List<List<Int>>, ready: () -> Boolean, modifier: Modifier) {
    val sweep = remember { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(Unit) { sweep.animateTo(1f, tween(DROP_MILLIS, DROP_MILLIS, FastOutSlowInEasing)) }
    Canvas(modifier.testTag("win-line")) {
        if (sweep.value == 0f) return@Canvas
        val cell = size.width / SIZE
        fun middle(at: Int) = Offset((at % SIZE + 0.5f) * cell, (at / SIZE + 0.5f) * cell)
        for (line in lines) {
            val start = middle(line.first())
            val end = start + (middle(line.last()) - start) * sweep.value
            drawLine(AlikeColors.ink, start, end, cell * 0.1f, StrokeCap.Round)
            drawLine(AlikeColors.highlight, start, end, cell * 0.055f, StrokeCap.Round)
        }
    }
}
