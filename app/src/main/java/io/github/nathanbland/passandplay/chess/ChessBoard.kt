package io.github.nathanbland.passandplay.chess

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.nathanbland.passandplay.CellGrid
import io.github.nathanbland.passandplay.LocalTurned
import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.rememberBoardReady

private const val SLIDE_MILLIS = 220
private const val FADE_MILLIS = 160
private const val PIECE_SIZE = 0.92f // of a square

private val Kind.title: Int
    @StringRes get() = when (this) {
        Kind.PAWN -> R.string.chess_pawn
        Kind.KNIGHT -> R.string.chess_knight
        Kind.BISHOP -> R.string.chess_bishop
        Kind.ROOK -> R.string.chess_rook
        Kind.QUEEN -> R.string.chess_queen
        Kind.KING -> R.string.chess_king
    }

@Composable
internal fun ChessBoard(state: ChessState, onMove: (Int) -> Boolean) {
    // Both are forgotten as soon as the position changes, so neither can offer a stale move.
    var selected by remember(state) { mutableStateOf<Int?>(null) }
    var promoting by remember(state) { mutableStateOf<Int?>(null) }
    val ready = rememberBoardReady()
    // Highlights of what the last move did wait for the piece to arrive.
    val reveal = remember(state) { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(reveal) { reveal.animateTo(1f, tween(FADE_MILLIS, SLIDE_MILLIS)) }

    val movable = remember(state) { state.legalMoves.map { it.from }.toSet() }
    val targets = state.legalMoves.filter { it.from == selected }.map { it.to }.toSet()
    fun isCapture(to: Int): Boolean {
        val from = selected ?: return false
        // En passant takes a pawn from an empty square.
        return state[to] != null || state[from]?.kind == Kind.PAWN && from % SIZE != to % SIZE
    }

    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).drawBehind { drawSquares(state, selected, reveal) }) {
        Pieces(state, ready, reveal)
        Canvas(Modifier.fillMaxSize()) {
            val cell = size.width / SIZE
            for (square in targets) {
                if (isCapture(square)) {
                    drawCircle(ChessColors.hint, cell * 0.45f, center(square), style = Stroke(cell * 0.09f))
                } else {
                    drawCircle(ChessColors.hint, cell * 0.16f, center(square))
                }
            }
        }

        val names = Kind.entries.associateWith { stringResource(it.title) }
        val white = stringResource(R.string.chess_white)
        val black = stringResource(R.string.chess_black)
        val pieceName = stringResource(R.string.chess_piece)
        val empty = stringResource(R.string.chess_empty)
        val isSelected = stringResource(R.string.chess_selected)
        val canMove = stringResource(R.string.chess_target)
        val canCapture = stringResource(R.string.chess_capture)
        val inCheck = stringResource(R.string.chess_in_check)
        val last = stringResource(R.string.chess_last)
        val select = stringResource(R.string.chess_select)
        val moveHere = stringResource(R.string.chess_move)
        val clear = stringResource(R.string.chess_clear)
        val checked = if (state.inCheck) state.kingSquare(state.turn == state.first) else null
        CellGrid(SIZE, SIZE, Modifier.fillMaxSize()) { row, column, cell ->
            val square = row * SIZE + column
            val piece = state[square]
            val name = stringResource(R.string.chess_square, row + 1, column + 1)
            val contents = listOfNotNull(
                piece?.let { pieceName.format(if (it.white) white else black, names.getValue(it.kind)) } ?: empty,
                isSelected.takeIf { square == selected },
                (if (isCapture(square)) canCapture else canMove).takeIf { square in targets },
                inCheck.takeIf { square == checked },
                last.takeIf { state.lastMove?.let { square == it.from || square == it.to } == true },
            ).joinToString()
            val label = when {
                square in targets -> moveHere
                square != selected && square in movable -> select
                else -> clear
            }
            Box(
                cell
                    .fillMaxHeight()
                    .testTag("cell-$square")
                    // With a piece selected, every square does something: move, reselect or clear.
                    .clickable(promoting == null && (square in movable || selected != null), label) {
                        val from = selected
                        if (from != null && square in targets) {
                            if (chessMove(from, square, 1) in state.legalMoves) {
                                promoting = square
                            } else {
                                onMove(chessMove(from, square))
                            }
                        } else {
                            selected = square.takeIf { it != from && it in movable }
                        }
                    }
                    .semantics {
                        contentDescription = name
                        stateDescription = contents
                    },
            )
        }

        val from = selected
        val to = promoting
        if (from != null && to != null) {
            val cancel = {
                promoting = null
                selected = null
            }
            BackHandler(onBack = cancel)
            PromotionChooser(state[from]!!.white, cancel) { onMove(chessMove(from, to, it)) }
        }
    }
}

private fun DrawScope.center(square: Int): Offset {
    val cell = size.width / SIZE
    return Offset((square % SIZE + 0.5f) * cell, (square / SIZE + 0.5f) * cell)
}

private fun DrawScope.drawSquares(state: ChessState, selected: Int?, reveal: Animatable<Float, AnimationVector1D>) {
    val cell = size.width / SIZE
    val square = Size(cell, cell)
    fun corner(at: Int) = Offset(at % SIZE * cell, at / SIZE * cell)
    for (at in 0 until SQUARES) {
        val light = (at / SIZE + at % SIZE) % 2 == 0
        drawRect(if (light) ChessColors.light else ChessColors.dark, corner(at), square)
    }
    state.lastMove?.let {
        drawRect(ChessColors.last, corner(it.from), square)
        drawRect(ChessColors.last, corner(it.to), square)
    }
    selected?.let { drawRect(ChessColors.selected, corner(it), square) }
    fun glow(at: Int, color: Color) {
        val colors = listOf(color, color.copy(alpha = 0.8f), color.copy(alpha = 0f))
        drawCircle(Brush.radialGradient(colors, center(at), cell * 0.7f), cell * 0.7f, center(at), reveal.value)
    }
    // A red glow under a king in check or mated, and a blue one under both kings after a draw.
    if (state.inCheck) glow(state.kingSquare(state.turn == state.first), ChessColors.check)
    if (state.outcome == Outcome.Draw) {
        state.pieces.filter { it.piece.kind == Kind.KING }.forEach { glow(it.square, ChessColors.draw) }
    }
}

/** Every piece, plus those the last change removed, which fade out. */
@Composable
private fun Pieces(state: ChessState, ready: () -> Boolean, reveal: Animatable<Float, AnimationVector1D>) {
    val shown = remember { arrayOf(state.pieces) }
    val pieces = remember(state) { state.pieces }
    val gone = remember(state) {
        val ids = pieces.map { it.id }.toSet()
        shown[0].filter { it.id !in ids }.also { shown[0] = pieces }
    }
    val all = gone.map { it to true } + pieces.map { it to false }
    // After a win the losing side dims, all but the king that was mated.
    val winnerIsWhite = (state.outcome as? Outcome.Win)?.let { it.player == state.first }
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            for ((placed, leaving) in all) {
                key(placed.id) {
                    val lost = winnerIsWhite != null && placed.piece.white != winnerIsWhite &&
                        placed.piece.kind != Kind.KING
                    PieceView(
                        placed, leaving, ready,
                        Modifier.zIndex(if (!leaving && state.lastMove?.to == placed.square) 1f else 0f),
                    ) { if (lost) 1f - 0.55f * reveal.value else 1f }
                }
            }
        },
    ) { measurables, constraints ->
        val cell = constraints.maxWidth / SIZE.toFloat()
        val placeables = measurables.map { it.measure(Constraints.fixed(cell.toInt(), cell.toInt())) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { i, placeable ->
                val square = all[i].first.square
                placeable.place((square % SIZE * cell).toInt(), (square / SIZE * cell).toInt())
            }
        }
    }
}

/** A slide between two squares, in columns and rows. */
private class Glide(val from: Offset, val to: Offset, val kindBefore: Kind) {
    val progress = Animatable(if (from == to) 1f else 0f)
    val position: Offset get() = lerp(from, to, progress.value)
}

@Composable
private fun PieceView(
    placed: PlacedPiece,
    leaving: Boolean,
    ready: () -> Boolean,
    modifier: Modifier,
    dim: () -> Float,
) {
    val kind = placed.piece.kind
    val previous = remember { arrayOfNulls<Glide>(1) }
    val kindShown = remember { arrayOf(kind) }
    // Built during composition, so the piece is never drawn at its new square before sliding there.
    val glide = remember(placed.square) {
        val to = Offset((placed.square % SIZE).toFloat(), (placed.square / SIZE).toFloat())
        Glide(previous[0]?.position ?: to, to, kindShown[0]).also { previous[0] = it }
    }
    kindShown[0] = kind
    LaunchedEffect(glide) { glide.progress.animateTo(1f, tween(SLIDE_MILLIS, easing = FastOutSlowInEasing)) }

    // A piece brought back by undo fades in; a captured one fades out as the other arrives.
    val alpha = remember { Animatable(if (ready()) 0f else 1f) }
    LaunchedEffect(leaving) {
        alpha.animateTo(if (leaving) 0f else 1f, tween(FADE_MILLIS, if (leaving) SLIDE_MILLIS / 2 else 0))
    }

    val turned = LocalTurned.current
    Canvas(
        modifier.graphicsLayer {
            rotationZ = if (turned) 180f else 0f
            val at = glide.position
            translationX = (at.x - glide.to.x) * size.width
            translationY = (at.y - glide.to.y) * size.height
            this.alpha = alpha.value * dim()
        },
    ) {
        // A pawn turns into its new piece when it arrives, not as it sets off.
        val drawn = if (glide.kindBefore == Kind.PAWN && glide.progress.value < 1f) Kind.PAWN else kind
        drawChessPiece(drawn, placed.piece.white, size.minDimension * PIECE_SIZE)
    }
}

/** Four pieces to choose from, over a shade that cancels the move when tapped. */
@Composable
private fun PromotionChooser(white: Boolean, onCancel: () -> Unit, onChoose: (promotion: Int) -> Unit) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(FADE_MILLIS)) }
    val cancel = stringResource(R.string.chess_cancel)
    val turned = LocalTurned.current
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = appear.value
                rotationZ = if (turned) 180f else 0f
            }
            .background(Color.Black.copy(alpha = 0.55f))
            .testTag("promote-cancel")
            .clickable(onClickLabel = cancel, onClick = onCancel)
            .semantics { contentDescription = cancel },
        Alignment.Center,
    ) {
        Row(
            Modifier
                .fillMaxWidth(0.92f)
                .aspectRatio(PROMOTIONS.size.toFloat())
                .clip(RoundedCornerShape(12.dp))
                .background(ChessColors.light),
        ) {
            PROMOTIONS.forEachIndexed { index, kind ->
                val label = stringResource(R.string.chess_promote, stringResource(kind.title))
                Canvas(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("promote-${"qrbn"[index]}")
                        .clickable(onClickLabel = label) { onChoose(index + 1) }
                        .semantics { contentDescription = label },
                ) { drawChessPiece(kind, white, size.minDimension * PIECE_SIZE) }
            }
        }
    }
}
