package io.github.nathanbland.passandplay.mancala

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.Side

internal val Player.mancalaName: Int get() = if (this == Player.ONE) R.string.mancala_red else R.string.mancala_blue

private val MANCALA_SIDES = Player.entries.associateWith { player ->
    Side(player.mancalaName) { radius -> drawSideStone(player, radius) }
}

val Mancala = GameInfo(
    id = "mancala",
    title = R.string.mancala_title,
    summary = R.string.mancala_summary,
    rules = R.array.mancala_rules,
    icon = { drawIcon() },
    start = ::MancalaState,
    side = { _, player -> MANCALA_SIDES.getValue(player) },
    aspectRatio = 1.5f,
    points = { state, player -> state.holes[store(player)] },
    lockMillis = { state ->
        maxOf(GameInfo.MIN_LOCK_MILLIS, state.last?.let { Timeline(it).totalMillis } ?: 0)
    },
    note = { state ->
        val last = state.last
        when {
            last != null && last.captured.isNotEmpty() -> {
                val count = last.capturedSeeds
                pluralStringResource(
                    R.plurals.mancala_captured, count, stringResource(last.player.mancalaName), count,
                )
            }
            state.goesAgain -> stringResource(R.string.mancala_again, stringResource(state.turn.mancalaName))
            else -> null
        }
    },
    board = { state, round, onMove, modifier -> MancalaBoard(state, round, onMove, modifier) },
)

/** A round stone for red and a diamond for blue, so the sides differ by shape as well as color. */
internal fun DrawScope.drawSideStone(player: Player, radius: Float, at: Offset = center) {
    if (player == Player.ONE) {
        drawCircle(MancalaColors.of(player), radius, at)
        drawCircle(MancalaColors.mark, radius * 0.45f, at)
    } else {
        drawDiamond(MancalaColors.of(player), radius * 1.1f, at)
        drawDiamond(MancalaColors.mark, radius * 0.5f, at)
    }
}

private fun DrawScope.drawDiamond(color: Color, radius: Float, at: Offset) {
    val path = Path().apply {
        moveTo(at.x, at.y - radius)
        lineTo(at.x + radius, at.y)
        lineTo(at.x, at.y + radius)
        lineTo(at.x - radius, at.y)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawIcon() {
    drawRect(MancalaColors.wood)
    val pit = size.width * 0.17f
    for (row in 0..1) {
        for (column in 0..2) {
            val at = center + Offset((column - 1) * size.width * 0.3f, (row - 0.5f) * size.width * 0.38f)
            drawRoundRect(MancalaColors.pit, at - Offset(pit * 0.75f, pit), Size(pit * 1.5f, pit * 2), CornerRadius(pit))
            for (seed in 0..2) {
                val spot = at + Offset((seed - 1) * pit * 0.3f, if (seed == 1) -pit * 0.25f else pit * 0.25f)
                drawCircle(MancalaColors.seeds[(row * 3 + column + seed) % MancalaColors.seeds.size], pit * 0.3f, spot)
            }
        }
    }
}
