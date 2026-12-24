package io.github.nathanbland.passandplay.morris

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.res.stringResource
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.RoundFade
import io.github.nathanbland.passandplay.Side

private val WHITE = Side(R.string.morris_white) { radius -> drawMan(true, radius) }
private val BLACK = Side(R.string.morris_black) { radius -> drawMan(false, radius) }

val Morris = GameInfo(
    id = "morris",
    title = R.string.morris_title,
    summary = R.string.morris_summary,
    rules = R.array.morris_rules,
    icon = {
        drawRect(MorrisColors.board)
        // Inset, so that the men in the corners are not clipped.
        inset(size.width * 0.07f) {
            val cell = size.width / GRID
            drawLines(cell, width = cell * 0.16f)
            fun at(row: Int, column: Int) = Offset((column + 0.5f) * cell, (row + 0.5f) * cell)
            drawMan(true, cell * 0.65f, at(0, 0))
            drawMan(true, cell * 0.65f, at(0, 3))
            drawMan(true, cell * 0.65f, at(0, 6))
            drawMan(false, cell * 0.65f, at(3, 1))
            drawMan(false, cell * 0.65f, at(6, 3))
            drawMan(false, cell * 0.65f, at(4, 4))
        }
    },
    start = ::MorrisState,
    side = { state, player -> if (player == state.first) WHITE else BLACK },
    points = { state, player -> state.count(player) },
    lockMillis = { state -> maxOf(GameInfo.MIN_LOCK_MILLIS, moveMillis(state)) },
    note = { state ->
        val white = stringResource(R.string.morris_white)
        val black = stringResource(R.string.morris_black)
        fun name(first: Boolean) = if (first) white else black
        val mover = state.turn == state.first
        when {
            state.drawReason == DrawReason.REPETITION -> stringResource(R.string.morris_repetition)
            state.drawReason == DrawReason.FIFTY_MOVES -> stringResource(R.string.morris_fifty)
            state.legalMoves.isEmpty() -> ""
            state.removing -> stringResource(R.string.morris_remove, name(!mover))
            state.inHand(state.turn) > 0 -> stringResource(R.string.morris_place, state.inHand(state.turn))
            state.canFly(state.turn) -> stringResource(R.string.morris_fly, name(mover))
            else -> ""
        }
    },
    board = { state, round, onMove, modifier ->
        RoundFade(state, round, modifier) { MorrisBoard(it, onMove) }
    },
)
