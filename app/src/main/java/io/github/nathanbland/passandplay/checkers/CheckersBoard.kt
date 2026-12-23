package io.github.nathanbland.passandplay.checkers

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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.nathanbland.passandplay.CellGrid
import io.github.nathanbland.passandplay.LocalTurned
import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.rememberBoardReady
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private const val SLIDE_MILLIS = 220
private const val CROWN_MILLIS = 220
private const val FADE_MILLIS = 150
private const val FADE_DELAY_MILLIS = 80 // until the jumping piece is passing over
private const val PIECE_RADIUS = 0.4f // of a cell

/** Fixed colors, so the board and pieces look the same whatever the theme is. */
internal object CheckersColors {
    val light = Color(0xFFF1E3C2)
    val dark = Color(0xFF3F7656)
    val last = Color(0x66FFD54F)
    val selected = Color(0xCCFFC107)
    val mark = Color(0xFFFFE082)
    val crown = Color(0xFFFFCA28)
}

internal fun isJump(move: Int): Boolean = abs(move % SQUARES / SIZE - move / SQUARES / SIZE) == 2

/** How long the last move takes to finish. */
internal fun moveMillis(state: CheckersState): Int = if (state.crowned) SLIDE_MILLIS + CROWN_MILLIS else SLIDE_MILLIS

/** A dark red or a white disc: far apart in lightness, not only in color. */
internal fun DrawScope.drawChecker(red: Boolean, radius: Float, at: Offset = center) {
    drawCircle(Color.Black.copy(alpha = 0.3f), radius, at + Offset(0f, radius * 0.12f))
    val colors = if (red) {
        listOf(Color(0xFFC0303A), Color(0xFF7D0F1C))
    } else {
        listOf(Color.White, Color(0xFFDDD8CC))
    }
    val light = at - Offset(radius * 0.35f, radius * 0.35f)
    drawCircle(Brush.radialGradient(colors, light, radius * 1.7f), radius, at)
    val rim = if (red) Color(0xFFFFB3AD) else Color(0xFF55524A)
    drawCircle(rim, radius * 0.96f, at, style = Stroke(radius * 0.08f))
    drawCircle(rim.copy(alpha = 0.6f), radius * 0.66f, at, style = Stroke(radius * 0.07f))
}

/** The mark of a king: a gold crown with a dark edge, readable on either color. */
internal fun DrawScope.drawCrown(radius: Float, at: Offset = center, scale: Float = 1f) {
    val r = radius * 0.62f * scale
    val crown = Path().apply {
        moveTo(at.x - r, at.y + r * 0.65f)
        lineTo(at.x - r, at.y - r * 0.6f)
        lineTo(at.x - r * 0.45f, at.y - r * 0.05f)
        lineTo(at.x, at.y - r * 0.85f)
        lineTo(at.x + r * 0.45f, at.y - r * 0.05f)
        lineTo(at.x + r, at.y - r * 0.6f)
        lineTo(at.x + r, at.y + r * 0.65f)
        close()
    }
    drawPath(crown, CheckersColors.crown)
    drawPath(crown, Color(0xFF3B2600), style = Stroke(r * 0.16f))
}

@Composable
internal fun CheckersBoard(state: CheckersState, onMove: (Int) -> Boolean) {
    val ready = rememberBoardReady()
    // Selecting is only about what is shown, and any change to the game clears it.
    var picked by remember(state) { mutableStateOf<Int?>(null) }
    val selected = state.jumping ?: picked
    val movable = remember(state) { state.legalMoves.map { it / SQUARES }.toSet() }
    val targets = state.legalMoves.filter { it / SQUARES == selected }.map { it % SQUARES }
    // Hints and the result wait for the piece to arrive.
    val reveal = remember(state) { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(reveal) { reveal.animateTo(1f, tween(FADE_MILLIS, moveMillis(state))) }

    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).drawBehind {
            drawSquares(state.last, selected)
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cell = size.width / SIZE
            for (square in movable) {
                if (square == selected) continue
                drawCircle(
                    CheckersColors.mark.copy(alpha = 0.85f * reveal.value), cell * 0.46f, center(square, cell),
                    style = Stroke(cell * 0.045f),
                )
            }
        }
        Pieces(state, ready) { reveal.value }

        val red = stringResource(R.string.checkers_red)
        val white = stringResource(R.string.checkers_white)
        val empty = stringResource(R.string.checkers_empty)
        val man = stringResource(R.string.checkers_man)
        val king = stringResource(R.string.checkers_king)
        val isSelected = stringResource(R.string.checkers_selected)
        val canMove = stringResource(R.string.checkers_can_move)
        val destination = stringResource(R.string.checkers_destination)
        val select = stringResource(R.string.checkers_select)
        val clear = stringResource(R.string.checkers_clear)
        val move = stringResource(R.string.checkers_move)
        CellGrid(SIZE, SIZE, Modifier.fillMaxSize()) { row, column, cell ->
            val square = row * SIZE + column
            val piece = state[square]
            val target = square in targets
            // A piece part way through a multiple jump can't be put down.
            val clears = state.jumping == null && selected != null && (square == selected || piece == null)
            val choose = square in movable && square != selected && state.jumping == null
            val name = stringResource(R.string.checkers_square, row + 1, column + 1)
            val contents = when {
                piece != null -> listOfNotNull(
                    (if (piece.player == state.first) red else white) + " " + if (piece.king) king else man,
                    if (square == selected) isSelected else if (square in movable) canMove else null,
                ).joinToString()
                target -> destination
                else -> empty
            }
            val label = when {
                target -> move
                choose -> select
                else -> clear
            }
            Box(
                cell
                    .fillMaxSize()
                    .testTag("cell-$square")
                    .clickable(target || choose || clears, label) {
                        when {
                            target -> onMove(selected!! * SQUARES + square)
                            choose -> picked = square
                            else -> picked = null
                        }
                    }
                    .semantics {
                        contentDescription = name
                        stateDescription = contents
                    },
            ) {
                if (target) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(Color.Black.copy(alpha = 0.3f * reveal.value), size.minDimension * 0.19f)
                        drawCircle(CheckersColors.mark.copy(alpha = reveal.value), size.minDimension * 0.15f)
                    }
                }
            }
        }
    }
}

@Composable
private fun Pieces(state: CheckersState, ready: () -> Boolean, reveal: () -> Float) {
    val winner = (state.outcome as? Outcome.Win)?.player
    // The piece just jumped stays for as long as it takes to fade away.
    val shown = (0 until SQUARES).mapNotNull { square -> state[square]?.let { Triple(it, square, true) } } +
        listOfNotNull(state.captured?.let { Triple(it.piece, it.square, false) })
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cell = constraints.maxWidth / SIZE.toFloat()
        val box = Modifier.size(with(LocalDensity.current) { cell.toDp() })
        for ((piece, square, alive) in shown.sortedBy { it.first.id }) {
            key(piece.id) {
                val moved = alive && state.last?.let { it % SQUARES } == square
                PieceView(
                    red = piece.player == state.first,
                    king = piece.king,
                    square = square,
                    cell = cell,
                    alive = alive,
                    won = winner == piece.player,
                    lost = winner != null && winner != piece.player,
                    ready = ready,
                    reveal = reveal,
                    modifier = box.zIndex(if (moved) 1f else 0f),
                )
            }
        }
    }
}

/**
 * One piece. It slides to a new square, shrinks away when jumped (and grows back on undo), and its
 * crown lands with a flourish once it reaches the far row.
 */
@Composable
private fun PieceView(
    red: Boolean,
    king: Boolean,
    square: Int,
    cell: Float,
    alive: Boolean,
    won: Boolean,
    lost: Boolean,
    ready: () -> Boolean,
    reveal: () -> Float,
    modifier: Modifier,
) {
    val goal = Offset((square % SIZE).toFloat(), (square / SIZE).toFloat())
    val at = remember { Animatable(goal, Offset.VectorConverter) }
    LaunchedEffect(goal) { at.animateTo(goal, tween(SLIDE_MILLIS)) }
    val presence = remember { Animatable(if (alive && !ready()) 1f else 0f) }
    LaunchedEffect(alive) {
        presence.animateTo(if (alive) 1f else 0f, tween(FADE_MILLIS, if (alive) 0 else FADE_DELAY_MILLIS))
    }
    val crown = remember { Animatable(if (king) 1f else 0f) }
    LaunchedEffect(king) {
        if (king) crown.animateTo(1f, tween(CROWN_MILLIS, SLIDE_MILLIS)) else crown.snapTo(0f)
    }

    val turned = LocalTurned.current
    Canvas(
        modifier.graphicsLayer {
            rotationZ = if (turned) 180f else 0f
            translationX = at.value.x * cell
            translationY = at.value.y * cell
            scaleX = 0.5f + 0.5f * presence.value
            scaleY = scaleX
            alpha = presence.value * if (lost) 1f - 0.55f * reveal() else 1f
        },
    ) {
        val radius = size.minDimension * PIECE_RADIUS
        drawChecker(red, radius)
        if (king) {
            val t = crown.value
            val flourish = sin(t * PI.toFloat())
            if (t > 0f) drawCrown(radius, scale = t + 0.6f * flourish)
            if (t > 0f && t < 1f) {
                drawCircle(
                    CheckersColors.crown.copy(alpha = flourish), radius * (1f + 0.3f * t),
                    style = Stroke(radius * 0.12f),
                )
            }
        }
        if (won) {
            drawCircle(
                CheckersColors.mark.copy(alpha = reveal()), radius * 1.12f, style = Stroke(radius * 0.14f),
            )
        }
    }
}

private fun center(square: Int, cell: Float) =
    Offset((square % SIZE + 0.5f) * cell, (square / SIZE + 0.5f) * cell)

private fun DrawScope.drawSquares(last: Int?, selected: Int?) {
    val cell = size.width / SIZE
    val box = Size(cell, cell)
    fun corner(square: Int) = Offset(square % SIZE * cell, square / SIZE * cell)
    drawRect(CheckersColors.light)
    for (square in 0 until SQUARES) {
        // The dark squares include the one at each player's lower left.
        if ((square / SIZE + square % SIZE) % 2 == 1) drawRect(CheckersColors.dark, corner(square), box)
    }
    if (last != null) {
        drawRect(CheckersColors.last, corner(last / SQUARES), box)
        drawRect(CheckersColors.last, corner(last % SQUARES), box)
    }
    if (selected != null) drawRect(CheckersColors.selected, corner(selected), box)
}
