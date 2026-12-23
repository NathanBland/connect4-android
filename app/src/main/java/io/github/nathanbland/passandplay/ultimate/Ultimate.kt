package io.github.nathanbland.passandplay.ultimate

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.Side
import io.github.nathanbland.passandplay.isOver

private val X = Side(R.string.ultimate_x) { radius -> drawMark(true, radius) }
private val O = Side(R.string.ultimate_o) { radius -> drawMark(false, radius) }

val Ultimate = GameInfo(
    id = "ultimate",
    title = R.string.ultimate_title,
    summary = R.string.ultimate_summary,
    rules = R.array.ultimate_rules,
    icon = {
        drawRect(UltimateColors.back)
        val cell = size.width / 3
        for (i in 0 until 9) {
            val corner = Offset(i % 3 * cell, i / 3 * cell) + Offset(cell, cell) * 0.08f
            drawRect(UltimateColors.open, corner, Size(cell, cell) * 0.84f)
        }
        fun mark(x: Boolean, column: Int, row: Int) =
            drawMark(x, cell * 0.32f, Offset((column + 0.5f) * cell, (row + 0.5f) * cell))
        for (i in 0 until 3) mark(true, i, i)
        mark(false, 2, 0)
        mark(false, 0, 1)
    },
    start = ::UltimateState,
    // X always moves first, so whoever starts the game plays X.
    side = { state, player -> if (player == state.first) X else O },
    // An empty note, rather than none, keeps the board from shifting when the text appears.
    note = { state ->
        val target = state.target
        when {
            state.isOver || state.lastMove == null -> ""
            target == null -> stringResource(R.string.ultimate_anywhere)
            else -> stringResource(R.string.ultimate_here, stringArrayResource(R.array.ultimate_places)[target])
        }
    },
    board = { state, round, onMove, modifier -> UltimateBoard(state, round, onMove, modifier) },
)
