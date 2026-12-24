package io.github.nathanbland.passandplay.alike

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.Side

internal val Player.alikeName: Int get() = if (this == Player.ONE) R.string.alike_one else R.string.alike_two

// Nobody owns the pieces, so a player is shown by their number instead.
private val ALIKE_SIDES = Player.entries.associateWith { player ->
    Side(player.alikeName) { radius -> drawNumber(player, radius) }
}

val Alike = GameInfo(
    id = "alike",
    title = R.string.alike_title,
    summary = R.string.alike_summary,
    rules = R.array.alike_rules,
    icon = { drawIcon() },
    start = ::AlikeState,
    side = { _, player -> ALIKE_SIDES.getValue(player) },
    note = { state -> note(state) },
    board = { state, round, onMove, modifier -> AlikeBoard(state, round, onMove, modifier) },
)

/** What to do now, or how the game ended. */
@Composable
private fun note(state: AlikeState): String {
    val hand = state.hand
    return when {
        state.outcome == Outcome.Draw -> stringResource(R.string.alike_full)
        state.outcome is Outcome.Win -> {
            val lines = mutableListOf<String>()
            for (line in state.winningLines) {
                val words = mutableListOf<String>()
                for (quality in shared(line.map { state.board[it]!! })) words += stringResource(quality.word)
                lines += words.joinToString(", ")
            }
            stringResource(R.string.alike_line, lines.distinct().joinToString("; "))
        }
        hand != null -> stringResource(R.string.alike_place)
        else -> stringResource(R.string.alike_choose, stringResource(state.turn.other.alikeName))
    }
}

internal val Quality.word: Int
    get() = when (trait) {
        Trait.DARK -> if (set) R.string.alike_dark else R.string.alike_light
        Trait.SQUARE -> if (set) R.string.alike_square else R.string.alike_round
        Trait.SMALL -> if (set) R.string.alike_small else R.string.alike_large
        Trait.HOLLOW -> if (set) R.string.alike_hollow else R.string.alike_solid
    }

/** All four traits of a piece, such as "large, light, round, solid". */
@Composable
internal fun describe(piece: Int): String {
    fun quality(trait: Trait) = Quality(trait, trait.of(piece)).word
    return stringResource(
        R.string.alike_piece,
        stringResource(quality(Trait.SMALL)),
        stringResource(quality(Trait.DARK)),
        stringResource(quality(Trait.SQUARE)),
        stringResource(quality(Trait.HOLLOW)),
    )
}

/** A one or a two on a round badge. */
private fun DrawScope.drawNumber(player: Player, radius: Float) {
    drawCircle(AlikeColors.highlight, radius)
    fun at(x: Float, y: Float) = center + Offset(x * radius, y * radius)
    val digit = Path().apply {
        fun from(x: Float, y: Float) = at(x, y).let { moveTo(it.x, it.y) }
        fun to(x: Float, y: Float) = at(x, y).let { lineTo(it.x, it.y) }
        if (player == Player.ONE) {
            from(-0.22f, -0.28f); to(0.08f, -0.5f); to(0.08f, 0.5f)
        } else {
            from(-0.28f, -0.25f)
            val a = at(-0.2f, -0.6f)
            val b = at(0.56f, -0.52f)
            val c = at(0.22f, -0.04f)
            cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
            to(-0.3f, 0.48f); to(0.32f, 0.48f)
        }
    }
    drawPath(digit, AlikeColors.ink, style = Stroke(radius * 0.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawIcon() {
    drawRect(AlikeColors.table)
    val cell = size.width * 0.42f
    // Four pieces that are all different, around the middle.
    listOf(0, 0b1011, 0b1110, 0b0101).forEachIndexed { i, piece ->
        val at = center + Offset((i % 2 - 0.5f) * cell, (i / 2 - 0.5f) * cell)
        drawCircle(Color(0x33000000), cell * 0.46f, at)
        drawPiece(piece, cell, at)
    }
}
