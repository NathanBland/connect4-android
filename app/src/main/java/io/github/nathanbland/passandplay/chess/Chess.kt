package io.github.nathanbland.passandplay.chess

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import io.github.nathanbland.passandplay.Facing
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.RoundFade
import io.github.nathanbland.passandplay.Side

/** Fixed colors, so the board and pieces look the same whatever the theme is. */
internal object ChessColors {
    val light = Color(0xFFF0D9B5)
    val dark = Color(0xFFB58863)
    val white = Color(0xFFFCFAF4)
    val black = Color(0xFF2E3238)
    val whiteEdge = Color(0xFF23262B)
    val blackEdge = Color(0xFFE9E4D8)
    val last = Color(0x80F4E04D)
    val selected = Color(0xB34A9C5D)
    val hint = Color(0x80145A32)
    val check = Color(0xFFE5202B)
    val draw = Color(0xFF2F6BD8)
}

private val WHITE = Side(R.string.chess_white) { radius -> drawChessPiece(Kind.KING, true, radius * 2) }
private val BLACK = Side(R.string.chess_black) { radius -> drawChessPiece(Kind.KING, false, radius * 2) }

val Chess = GameInfo(
    id = "chess",
    title = R.string.chess_title,
    summary = R.string.chess_summary,
    rules = R.array.chess_rules,
    icon = {
        val half = size.width / 2
        for (i in 0..3) {
            val at = Offset(i % 2 * half, i / 2 * half)
            drawRect(if (i == 0 || i == 3) ChessColors.light else ChessColors.dark, at, Size(half, half))
        }
        drawChessPiece(Kind.KNIGHT, true, size.width * 0.72f, Offset(size.width * 0.37f, size.width * 0.39f))
        drawChessPiece(Kind.KING, false, size.width * 0.66f, Offset(size.width * 0.68f, size.width * 0.65f))
    },
    start = ::ChessState,
    side = { state, player -> if (player == state.first) WHITE else BLACK },
    note = { state -> state.noteText()?.let { stringResource(it) } ?: "" },
    board = { state, round, onMove, modifier ->
        RoundFade(state, round, modifier) { Facing(it.first) { ChessBoard(it, onMove) } }
    },
)

@StringRes
private fun ChessState.noteText(): Int? = when (end) {
    End.CHECKMATE -> R.string.chess_checkmate
    End.STALEMATE -> R.string.chess_stalemate
    End.REPETITION -> R.string.chess_repetition
    End.FIFTY_MOVES -> R.string.chess_fifty
    End.MATERIAL -> R.string.chess_material
    null -> if (inCheck) R.string.chess_check else null
}

/**
 * One piece's drawing, as SVG path data in a square 100 units across. The parts make up the
 * silhouette and may overlap; the lines are detail drawn over it.
 */
private class Art(parts: List<String>, lines: List<String> = emptyList()) {
    val parts by lazy { parts.map(::unitPath) }
    val lines by lazy { lines.map(::unitPath) }

    /** The path scaled into the unit square. */
    private fun unitPath(data: String): Path =
        PathParser().parsePathString(data).toPath().apply { transform(Matrix().apply { scale(0.01f, 0.01f) }) }
}

private const val BASE = "M21 93 V88 Q21 82 28 81 H72 Q79 82 79 88 V93 Z"

private val ART = mapOf(
    Kind.PAWN to Art(
        listOf(
            "M36 33 a14 14 0 1 0 28 0 a14 14 0 1 0 -28 0 Z",
            "M36 45 H64 Q68 49 64 53 H58 Q60 70 73 83 H27 Q40 70 42 53 H36 Q32 49 36 45 Z",
            BASE,
        ),
    ),
    Kind.ROOK to Art(
        listOf("M24 17 H36 V26 H44 V17 H56 V26 H64 V17 H76 V37 L66 45 L69 74 L75 83 H25 L31 74 L34 45 L24 37 Z", BASE),
        listOf("M35 45 H65", "M31 74 H69"),
    ),
    Kind.KNIGHT to Art(
        listOf(
            "M29 83 C29 70 38 63 46 56 C50 52 51 49 51 46 C45 51 37 51 31 53 C27 60 20 62 15 58 " +
                "C10 54 11 49 14 45 C20 39 24 31 29 26 C31 23 34 21 37 20 L37 6 L48 16 L57 7 L60 19 " +
                "C74 25 83 41 82 57 C81 69 75 74 74 83 Z",
            BASE,
        ),
        listOf(
            "M36 33 a2.5 2.5 0 1 0 5 0 a2.5 2.5 0 1 0 -5 0 Z",
            "M17 49 a1 1 0 1 0 2 0 a1 1 0 1 0 -2 0 Z",
            "M57 24 C68 31 73 44 70 59 C69 67 65 71 64 76",
        ),
    ),
    Kind.BISHOP to Art(
        listOf(
            "M43 13 a7 7 0 1 0 14 0 a7 7 0 1 0 -14 0 Z",
            "M50 19 C62 27 72 40 70 52 C69 60 63 64 61 67 L64 74 H36 L39 67 C37 64 31 60 30 52 C28 40 38 27 50 19 Z",
            "M40 72 H60 Q61 79 72 83 H28 Q39 79 40 72 Z",
            BASE,
        ),
        listOf("M61 33 L47 50", "M38 67 H62"),
    ),
    Kind.QUEEN to Art(
        listOf(
            "M19 31 L33 53 L34 21 L45 50 L50 15 L55 50 L66 21 L67 53 L81 31 L71 68 L74 83 H26 L29 68 Z",
            "M12 29 a6.5 6.5 0 1 0 13 0 a6.5 6.5 0 1 0 -13 0 Z",
            "M27 18 a6.5 6.5 0 1 0 13 0 a6.5 6.5 0 1 0 -13 0 Z",
            "M43.5 12 a6.5 6.5 0 1 0 13 0 a6.5 6.5 0 1 0 -13 0 Z",
            "M60 18 a6.5 6.5 0 1 0 13 0 a6.5 6.5 0 1 0 -13 0 Z",
            "M75 29 a6.5 6.5 0 1 0 13 0 a6.5 6.5 0 1 0 -13 0 Z",
            BASE,
        ),
        listOf("M30 68 Q50 61 70 68"),
    ),
    Kind.KING to Art(
        listOf(
            "M45 5 H55 V13 H64 V23 H55 V36 H45 V23 H36 V13 H45 Z",
            "M50 32 C58 32 62 39 59 45 C68 35 87 39 85 54 C84 63 73 68 70 74 L73 83 H27 L30 74 " +
                "C27 68 16 63 15 54 C13 39 32 35 41 45 C38 39 42 32 50 32 Z",
            BASE,
        ),
        listOf("M30 73 Q50 66 70 73", "M50 48 V68"),
    ),
)

/** Draws a piece [side] pixels across, centered on [at]. */
internal fun DrawScope.drawChessPiece(kind: Kind, white: Boolean, side: Float, at: Offset = center) {
    val art = ART.getValue(kind)
    val fill = if (white) ChessColors.white else ChessColors.black
    val edge = if (white) ChessColors.whiteEdge else ChessColors.blackEdge
    withTransform({
        translate(at.x - side / 2, at.y - side / 2)
        scale(side, side, Offset.Zero)
    }) {
        // Outlines first and fills after, so overlapping parts have one outline around them all.
        val outline = Stroke(0.075f, join = StrokeJoin.Round)
        art.parts.forEach { drawPath(it, edge, style = outline) }
        art.parts.forEach { drawPath(it, fill) }
        val detail = Stroke(0.035f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        art.lines.forEach { drawPath(it, edge, style = detail) }
    }
}
