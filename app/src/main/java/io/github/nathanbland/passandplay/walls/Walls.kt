package io.github.nathanbland.passandplay.walls

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.Side
import io.github.nathanbland.passandplay.isOver

internal val Player.wallsName: Int get() = if (this == Player.ONE) R.string.walls_red else R.string.walls_blue

private val WALLS_SIDES = Player.entries.associateWith { player ->
    Side(player.wallsName) { radius -> drawPawn(player, radius) }
}

/** The squares and, below them, a row of buttons for placing walls. */
private const val ASPECT = 0.8f

val WallRace = GameInfo(
    id = "walls",
    title = R.string.walls_title,
    summary = R.string.walls_summary,
    rules = R.array.walls_rules,
    icon = { drawIcon() },
    start = ::WallsState,
    side = { _, player -> WALLS_SIDES.getValue(player) },
    aspectRatio = ASPECT,
    points = { state, player -> state.wallsLeft(player) },
    note = { state ->
        if (state.repeats == 2 && !state.isOver) stringResource(R.string.walls_repeated) else null
    },
    board = { state, round, onMove, modifier -> WallsBoard(state, round, onMove, modifier) },
)

/** A round pawn with a dot for red, a diamond with a square hole for blue. */
internal fun DrawScope.drawPawn(player: Player, radius: Float, at: Offset = center) {
    val color = WallsColors.of(player)
    if (player == Player.ONE) {
        drawCircle(color, radius, at)
        drawCircle(WallsColors.rim, radius * 0.92f, at, style = Stroke(radius * 0.16f))
        drawCircle(WallsColors.rim, radius * 0.3f, at)
    } else {
        val diamond = Path().apply {
            moveTo(at.x, at.y - radius * 1.1f)
            lineTo(at.x + radius * 1.1f, at.y)
            lineTo(at.x, at.y + radius * 1.1f)
            lineTo(at.x - radius * 1.1f, at.y)
            close()
        }
        drawPath(diamond, color)
        drawPath(diamond, WallsColors.rim, style = Stroke(radius * 0.16f))
        val half = radius * 0.25f
        drawRect(WallsColors.rim, at - Offset(half, half), Size(2 * half, 2 * half))
    }
}

/** A 3 by 3 corner of the board with both pawns and two walls. */
private fun DrawScope.drawIcon() {
    drawRect(WallsColors.groove)
    val gap = size.width * 0.07f
    val cell = (size.width - 4 * gap) / 3
    fun corner(row: Int, column: Int) = Offset(gap + column * (cell + gap), gap + row * (cell + gap))
    for (row in 0..2) {
        for (column in 0..2) {
            drawRoundRect(WallsColors.square, corner(row, column), Size(cell, cell), CornerRadius(cell * 0.18f))
        }
    }
    val middle = Offset(cell / 2, cell / 2)
    drawPawn(Player.ONE, cell * 0.36f, corner(2, 1) + middle)
    drawPawn(Player.TWO, cell * 0.36f, corner(0, 1) + middle)
    val length = 2 * cell + gap
    val corner = CornerRadius(gap / 2)
    drawRoundRect(WallsColors.wall, corner(1, 1) - Offset(0f, gap), Size(length, gap), corner)
    drawRoundRect(WallsColors.wall, corner(0, 1) - Offset(gap, 0f), Size(gap, length), corner)
}
