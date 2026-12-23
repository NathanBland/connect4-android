package io.github.nathanbland.passandplay

import io.github.nathanbland.passandplay.fourinarow.FourInARow
import io.github.nathanbland.passandplay.fourinarow.PopOut
import io.github.nathanbland.passandplay.gomoku.Gomoku
import io.github.nathanbland.passandplay.ultimate.Ultimate

/** Every game, in home-screen order. */
val GAMES: List<GameInfo<*>> = listOf(
    FourInARow,
    PopOut,
    Gomoku,
    Ultimate,
)
