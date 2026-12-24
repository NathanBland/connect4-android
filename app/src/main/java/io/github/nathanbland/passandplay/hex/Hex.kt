package io.github.nathanbland.passandplay.hex

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.Side

private val RED = Side(R.string.hex_red) { radius -> drawStone(Stone.RED, radius) }
private val BLUE = Side(R.string.hex_blue) { radius -> drawStone(Stone.BLUE, radius) }

val Hex = GameInfo(
    id = "hex",
    title = R.string.hex_title,
    summary = R.string.hex_summary,
    rules = R.array.hex_rules,
    icon = {
        // A board of nine cells with its four sides colored.
        val cell = size.width / 4.3f
        drawRect(HexColors.board)
        drawSides(center, 3, cell)
        for (row in 0 until 3) {
            for (column in 0 until 3) {
                val at = center + lattice(column - 1f, row - 1f) * cell
                drawCell(at, cell, HexColors.cell)
                val stone = when (row * 3 + column) {
                    1, 4, 7 -> Stone.RED
                    3, 5 -> Stone.BLUE
                    else -> null
                }
                if (stone != null) drawStone(stone, cell * STONE_RADIUS, at)
            }
        }
    },
    start = ::HexState,
    side = { state, player -> if (state.colorOf(player) == Stone.RED) RED else BLUE },
    note = { state ->
        when {
            state.canSwap -> stringResource(R.string.hex_can_swap)
            state.swapped && state.moveCount == 2 -> stringResource(R.string.hex_swapped)
            else -> null
        }
    },
    board = { state, round, onMove, modifier -> HexBoard(state, round, onMove, modifier) },
)
