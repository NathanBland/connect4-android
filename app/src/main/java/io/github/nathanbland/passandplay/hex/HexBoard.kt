package io.github.nathanbland.passandplay.hex

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.RoundFade
import io.github.nathanbland.passandplay.isOver
import io.github.nathanbland.passandplay.rememberBoardReady
import kotlin.math.roundToInt

// The board is measured in cell widths, from flat side to flat side of one hexagon. It is a rhombus
// leaning 15 degrees each way, so that rows run nearly across and columns nearly down, and it fills
// a square: the biggest cells a short phone has room for.
private const val LONG = 0.9659258f // cos 15 degrees
private const val SHORT = 0.2588190f // sin 15 degrees
private const val CORNER = 0.5773503f // from a cell's center to its corners
private const val CELL_BOX = 2 * CORNER * LONG // the square around one hexagon
internal const val STONE_RADIUS = 0.38f
internal const val BOARD_WIDTH = SIZE + 2.6f
private const val SIDE_DEPTH = 0.9f // from the outer cells' centers to the edge of the colored sides
private const val PLACE_MILLIS = 160
private const val SWEEP_MILLIS = 450

/** Fixed colors: the sides and stones must stay recognizable whatever the wallpaper is. */
internal object HexColors {
    val board = Color(0xFFE9DCC0)
    val cell = Color(0xFFFBF6EA)
    val line = Color(0xFF8C7A58)
    val red = Color(0xFFC92A2A)
    val redLight = Color(0xFFEF5B50)
    val blue = Color(0xFF1C5DB8)
    val blueLight = Color(0xFF4A8FE0)
    val chain = Color(0xFFFFD43B)
    val ink = Color(0xFF26211A)
}

/** Red is a solid disc and Blue a ring, so they differ by more than color. */
internal fun DrawScope.drawStone(stone: Stone, radius: Float, at: Offset = center) {
    val red = stone == Stone.RED
    val colors = if (red) listOf(HexColors.redLight, HexColors.red) else listOf(HexColors.blueLight, HexColors.blue)
    drawCircle(Brush.radialGradient(colors, at - Offset(radius, radius) * 0.35f, radius * 1.4f), radius, at)
    drawCircle(HexColors.ink, radius * 0.96f, at, style = Stroke(radius * 0.08f))
    if (!red) {
        drawCircle(Color.White, radius * 0.48f, at)
        drawCircle(HexColors.ink, radius * 0.48f, at, style = Stroke(radius * 0.08f))
    }
}

/** Where a point is, in cell widths from the middle, given in columns and rows from the middle. */
internal fun lattice(column: Float, row: Float) = Offset(column * LONG + row * SHORT, column * SHORT + row * LONG)

private fun hexPath(center: Offset, cell: Float) = Path().apply {
    val long = cell * CORNER * LONG
    val short = cell * CORNER * SHORT
    val diagonal = cell * CORNER * 0.7071068f
    moveTo(center.x + diagonal, center.y + diagonal)
    lineTo(center.x - short, center.y + long)
    lineTo(center.x - long, center.y + short)
    lineTo(center.x - diagonal, center.y - diagonal)
    lineTo(center.x + short, center.y - long)
    lineTo(center.x + long, center.y - short)
    close()
}

internal fun DrawScope.drawCell(at: Offset, cell: Float, color: Color) {
    val path = hexPath(at, cell)
    drawPath(path, color)
    drawPath(path, HexColors.line, style = Stroke(cell * 0.05f))
}

/**
 * The four colored sides behind a [size] by [size] board centered at [middle]: the top and bottom
 * are solid Red, the left and right striped Blue.
 */
internal fun DrawScope.drawSides(middle: Offset, size: Int, cell: Float) {
    val outer = (size - 1) / 2f
    // Moving a side out by one row or column moves it by sin 60 degrees.
    val reach = outer + SIDE_DEPTH / 0.8660254f
    fun corner(column: Int, row: Int) = middle + lattice(column * reach, row * reach) * cell
    fun side(from: Offset, to: Offset, red: Boolean) {
        val wedge = Path().apply {
            moveTo(middle.x, middle.y)
            lineTo(from.x, from.y)
            lineTo(to.x, to.y)
            close()
        }
        drawPath(wedge, if (red) HexColors.red else HexColors.blue)
        if (!red) {
            clipPath(wedge) {
                val dashes = PathEffect.dashPathEffect(floatArrayOf(cell * 0.3f, cell * 0.3f))
                drawLine(Color.White, from, to, cell * 0.75f, pathEffect = dashes)
            }
        }
    }
    side(corner(-1, -1), corner(1, -1), true)
    side(corner(1, -1), corner(1, 1), false)
    side(corner(1, 1), corner(-1, 1), true)
    side(corner(-1, 1), corner(-1, -1), false)
}

/** Where a cell's center is, in cell widths from the middle of the board. */
private fun place(cell: Int): Offset =
    lattice(cell % SIZE - (SIZE - 1) / 2f, cell / SIZE - (SIZE - 1) / 2f)

private val HexShape = GenericShape { size, _ ->
    addPath(hexPath(Offset(size.width / 2, size.height / 2), size.width / CELL_BOX))
}

@Composable
internal fun HexBoard(state: HexState, round: Int, onMove: (Int) -> Boolean, modifier: Modifier) {
    val ready = rememberBoardReady()
    val move by rememberUpdatedState(onMove)
    // Stable, so that only the cells that change recompose.
    val tap = remember { { cell: Int -> move(cell); Unit } }
    RoundFade(state, round, modifier) { shown ->
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).drawBehind { drawBoard(shown) }) {
            Cells {
                for (cell in 0 until CELLS) {
                    Cell(cell, shown[cell], cell == shown.lastMove, cell in shown.winningChain, shown.isOver, ready, tap)
                }
            }
            if (shown.winningChain.isNotEmpty()) WinChain(shown.winningChain, ready)
            if (shown.canSwap) SwapButton(Modifier.align(Alignment.BottomStart)) { tap(SWAP) }
        }
    }
}

/** Places each child over its hexagon. */
@Composable
private fun Cells(content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxSize()) { measurables, constraints ->
        val cell = constraints.maxWidth / BOARD_WIDTH
        val box = (cell * CELL_BOX).roundToInt()
        val placeables = measurables.map { it.measure(Constraints.fixed(box, box)) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { index, placeable ->
                val at = place(index) * cell
                placeable.place(
                    (constraints.maxWidth / 2f + at.x - box / 2f).roundToInt(),
                    (constraints.maxHeight / 2f + at.y - box / 2f).roundToInt(),
                )
            }
        }
    }
}

@Composable
private fun Cell(
    cell: Int,
    stone: Stone?,
    last: Boolean,
    winning: Boolean,
    over: Boolean,
    ready: () -> Boolean,
    onTap: (Int) -> Unit,
) {
    val name = stringResource(R.string.hex_cell, cell / SIZE + 1, cell % SIZE + 1)
    val contents = stringResource(
        when (stone) {
            null -> R.string.hex_empty
            Stone.RED -> if (last) R.string.hex_red_last else R.string.hex_red_stone
            Stone.BLUE -> if (last) R.string.hex_blue_last else R.string.hex_blue_stone
        },
    )
    val label = stringResource(R.string.hex_place)
    Box(
        Modifier
            // Clipping to the hexagon also limits taps to it.
            .clip(HexShape)
            .testTag("cell-$cell")
            .clickable(stone == null && !over, label) { onTap(cell) }
            .semantics {
                contentDescription = name
                stateDescription = contents
            },
    ) {
        if (stone != null) StoneOnCell(stone, last, winning, ready)
    }
}

@Composable
private fun StoneOnCell(stone: Stone, last: Boolean, winning: Boolean, ready: () -> Boolean) {
    val placed = remember { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(Unit) { placed.animateTo(1f, tween(PLACE_MILLIS, easing = FastOutSlowInEasing)) }
    Canvas(Modifier.fillMaxSize()) {
        if (winning) drawCell(center, size.width / CELL_BOX, HexColors.chain)
    }
    Canvas(
        Modifier.fillMaxSize().graphicsLayer {
            alpha = placed.value
            scaleX = 1.6f - 0.6f * placed.value
            scaleY = scaleX
        },
    ) {
        val radius = size.width / CELL_BOX * STONE_RADIUS
        drawStone(stone, radius)
        if (last) drawCircle(if (stone == Stone.RED) Color.White else HexColors.ink, radius * 0.24f)
    }
}

private fun DrawScope.drawBoard(state: HexState) {
    drawRect(HexColors.board)
    val cell = size.width / BOARD_WIDTH
    drawSides(center, SIZE, cell)
    for (index in 0 until CELLS) drawCell(center + place(index) * cell, cell, HexColors.cell)
    // A large piece beside the top and right sides says whose they are.
    drawStone(Stone.RED, cell * 0.55f, center + Offset(3.33f, -4.7f) * cell)
    drawStone(Stone.BLUE, cell * 0.55f, center + Offset(4.7f, -3.33f) * cell)
}

/** Sweeps a line along the winning chain, from one side to the other. */
@Composable
private fun WinChain(chain: List<Int>, ready: () -> Boolean) {
    val sweep = remember { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(Unit) { sweep.animateTo(1f, tween(SWEEP_MILLIS, PLACE_MILLIS, FastOutSlowInEasing)) }
    Canvas(Modifier.fillMaxSize().testTag("win-line")) {
        if (sweep.value == 0f) return@Canvas
        val cell = size.width / BOARD_WIDTH
        val points = chain.map { center + place(it) * cell }
        val reach = sweep.value * (points.size - 1)
        val path = Path().apply {
            moveTo(points[0].x, points[0].y)
            for (i in 1 until points.size) {
                if (reach <= i - 1) break
                val to = points[i - 1] + (points[i] - points[i - 1]) * minOf(1f, reach - (i - 1))
                lineTo(to.x, to.y)
            }
        }
        drawPath(path, Color.White, style = Stroke(cell * 0.24f, cap = StrokeCap.Round))
        drawPath(path, HexColors.ink, style = Stroke(cell * 0.11f, cap = StrokeCap.Round))
    }
}

/** Sits in the empty bottom left corner while the second player may still swap. */
@Composable
private fun SwapButton(modifier: Modifier, onClick: () -> Unit) {
    val label = stringResource(R.string.hex_swap_action)
    Layout(
        {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = HexColors.ink,
                modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable(onClickLabel = label, onClick = onClick)
                    .testTag("swap"),
            ) {
                Box(Modifier.padding(4.dp), Alignment.Center) {
                    BasicText(
                        stringResource(R.string.hex_swap),
                        style = MaterialTheme.typography.titleMedium.copy(color = Color.White, textAlign = TextAlign.Center),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 18.sp),
                    )
                }
            }
        },
        modifier,
    ) { measurables, constraints ->
        // Sized with the board, so that it never covers a cell.
        val cell = constraints.maxWidth / BOARD_WIDTH
        val button = measurables.single().measure(
            Constraints.fixed((cell * 2.1f).roundToInt(), (cell * 1.9f).roundToInt()),
        )
        val margin = (cell * 0.2f).roundToInt()
        layout(button.width + margin, button.height + margin) { button.place(margin, 0) }
    }
}
