package io.github.nathanbland.passandplay.checkers

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import io.github.nathanbland.passandplay.Facing
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.RoundFade
import io.github.nathanbland.passandplay.Side

private val RED = Side(R.string.checkers_red) { radius -> drawChecker(true, radius) }
private val WHITE = Side(R.string.checkers_white) { radius -> drawChecker(false, radius) }

val Checkers = GameInfo(
    id = "checkers",
    title = R.string.checkers_title,
    summary = R.string.checkers_summary,
    rules = R.array.checkers_rules,
    icon = {
        drawRect(CheckersColors.light)
        val cell = size.width / 3
        for (row in 0..2) for (column in 0..2) {
            if ((row + column) % 2 == 1) continue
            drawRect(CheckersColors.dark, Offset(column * cell, row * cell), Size(cell, cell))
        }
        fun at(row: Int, column: Int) = Offset((column + 0.5f) * cell, (row + 0.5f) * cell)
        drawChecker(false, cell * 0.4f, at(0, 0))
        drawChecker(false, cell * 0.4f, at(0, 2))
        drawChecker(true, cell * 0.4f, at(2, 0))
        drawChecker(true, cell * 0.4f, at(1, 1))
        drawCrown(cell * 0.4f, at(1, 1))
    },
    start = ::CheckersState,
    side = { state, player -> if (player == state.first) RED else WHITE },
    points = { state, player -> state.count(player) },
    lockMillis = { state -> maxOf(GameInfo.MIN_LOCK_MILLIS, moveMillis(state)) },
    note = { state ->
        val name = stringResource(if (state.turn == state.first) R.string.checkers_red else R.string.checkers_white)
        when {
            state.drawReason == DrawReason.REPETITION -> stringResource(R.string.checkers_repetition)
            state.drawReason == DrawReason.FORTY_MOVES -> stringResource(R.string.checkers_forty)
            state.jumping != null -> stringResource(R.string.checkers_keep_jumping)
            state.legalMoves.any(::isJump) -> stringResource(R.string.checkers_must_jump, name)
            else -> ""
        }
    },
    board = { state, round, onMove, modifier ->
        RoundFade(state, round, modifier) { Facing(it.first) { CheckersBoard(it, onMove) } }
    },
)
