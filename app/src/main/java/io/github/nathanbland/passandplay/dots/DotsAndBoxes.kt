package io.github.nathanbland.passandplay.dots

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.Side
import io.github.nathanbland.passandplay.isOver

internal val Player.dotsName: Int get() = if (this == Player.ONE) R.string.dots_blue else R.string.dots_orange

private val DOTS_SIDES = Player.entries.associateWith { player ->
    Side(player.dotsName) { radius -> drawPiece(player, radius) }
}

val DotsAndBoxes = GameInfo(
    id = "dots",
    title = R.string.dots_title,
    summary = R.string.dots_summary,
    rules = R.array.dots_rules,
    icon = { drawIcon() },
    start = ::DotsAndBoxesState,
    side = { _, player -> DOTS_SIDES.getValue(player) },
    points = { state, player -> state.count(player) },
    lockMillis = { state -> if (state.claimed > 0) CLAIM_MILLIS else GameInfo.MIN_LOCK_MILLIS },
    note = { state ->
        if (state.claimed > 0 && !state.isOver) {
            stringResource(R.string.dots_again, stringResource(state.turn.dotsName))
        } else {
            null
        }
    },
    board = { state, round, onMove, modifier -> DotsBoard(state, round, onMove, modifier) },
)

/** A rounded square in the player's color carrying their mark: a ring for blue, a cross for orange. */
internal fun DrawScope.drawPiece(player: Player, radius: Float, at: Offset = center) {
    drawRoundRect(
        DotsColors.of(player),
        at - Offset(radius, radius),
        Size(2 * radius, 2 * radius),
        CornerRadius(radius * 0.35f),
    )
    drawMark(player, radius * 0.5f, at)
}

private fun DrawScope.drawMark(player: Player, r: Float, at: Offset) {
    val color = DotsColors.mark(player)
    if (player == Player.ONE) {
        drawCircle(color, r, at, style = Stroke(r * 0.4f))
    } else {
        for (slope in listOf(1f, -1f)) {
            val arm = Offset(r, r * slope)
            drawLine(color, at - arm, at + arm, r * 0.4f, StrokeCap.Round)
        }
    }
}

/** A 2 by 2 corner of the paper, with one box claimed by each side. */
private fun DrawScope.drawIcon() {
    drawRect(DotsColors.paper)
    val step = size.width * 0.34f
    fun dot(row: Int, column: Int) = center + Offset((column - 1) * step, (row - 1) * step)
    drawPiece(Player.ONE, step * 0.4f, dot(0, 0) + Offset(step / 2, step / 2))
    drawPiece(Player.TWO, step * 0.4f, dot(1, 1) + Offset(step / 2, step / 2))
    listOf(Player.ONE to (dot(0, 2) to dot(1, 2)), Player.TWO to (dot(2, 0) to dot(2, 1))).forEach { (player, ends) ->
        drawLine(DotsColors.of(player), ends.first, ends.second, step * 0.14f, StrokeCap.Round)
    }
    for (row in 0..2) for (column in 0..2) drawCircle(DotsColors.dot, step * 0.13f, dot(row, column))
}
