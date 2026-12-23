package io.github.nathanbland.passandplay.reversi

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.RoundFade
import io.github.nathanbland.passandplay.Side

private val BLACK = Side(R.string.reversi_black) { radius -> drawReversiDisc(true, radius) }
private val WHITE = Side(R.string.reversi_white) { radius -> drawReversiDisc(false, radius) }

val Reversi = GameInfo(
    id = "reversi",
    title = R.string.reversi_title,
    summary = R.string.reversi_summary,
    rules = R.array.reversi_rules,
    icon = {
        drawRect(ReversiColors.board)
        val half = size.width / 2
        drawLine(ReversiColors.line, Offset(half, 0f), Offset(half, size.height), size.width / 40)
        drawLine(ReversiColors.line, Offset(0f, half), Offset(size.width, half), size.width / 40)
        for (row in 0..1) for (column in 0..1) {
            val at = Offset((column + 0.5f) * half, (row + 0.5f) * half)
            drawReversiDisc(row != column, half * 0.38f, at)
        }
    },
    start = ::ReversiState,
    side = { state, player -> if (player == state.first) BLACK else WHITE },
    points = { state, player -> state.count(player) },
    lockMillis = { state -> maxOf(GameInfo.MIN_LOCK_MILLIS, flipMillis(state)) },
    note = { state ->
        if (state.passed) {
            val black = stringResource(R.string.reversi_black)
            val white = stringResource(R.string.reversi_white)
            val (skipped, again) = if (state.turn == state.first) white to black else black to white
            stringResource(R.string.reversi_passed, skipped, again)
        } else {
            null
        }
    },
    board = { state, round, onMove, modifier ->
        RoundFade(state, round, modifier) { ReversiBoard(it, onMove) }
    },
)
