package io.github.nathanbland.passandplay.gomoku

import androidx.compose.ui.geometry.Offset
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.Side

private val BLACK = Side(R.string.gomoku_black) { radius -> drawStone(true, radius) }
private val WHITE = Side(R.string.gomoku_white) { radius -> drawStone(false, radius) }

val Gomoku = GameInfo(
    id = "gomoku",
    title = R.string.gomoku_title,
    summary = R.string.gomoku_summary,
    rules = R.array.gomoku_rules,
    icon = {
        drawRect(GomokuColors.wood)
        val cell = size.width / 4
        for (i in 0 until 4) {
            val at = (i + 0.5f) * cell
            drawLine(GomokuColors.line, Offset(cell / 2, at), Offset(size.width - cell / 2, at), cell * 0.06f)
            drawLine(GomokuColors.line, Offset(at, cell / 2), Offset(at, size.height - cell / 2), cell * 0.06f)
        }
        fun stone(black: Boolean, column: Int, row: Int) =
            drawStone(black, cell * 0.42f, Offset((column + 0.5f) * cell, (row + 0.5f) * cell))
        for (i in 0 until 4) stone(true, i, 3 - i)
        stone(false, 1, 1)
        stone(false, 2, 2)
        stone(false, 3, 2)
    },
    start = ::GomokuState,
    // Black always moves first, so whoever starts the game plays black.
    side = { state, player: Player -> if (player == state.first) BLACK else WHITE },
    board = { state, round, onMove, modifier -> GomokuBoard(state, round, onMove, modifier) },
)
