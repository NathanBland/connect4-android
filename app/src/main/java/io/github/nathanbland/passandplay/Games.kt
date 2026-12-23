package io.github.nathanbland.passandplay

import io.github.nathanbland.passandplay.fourinarow.FourInARow
import io.github.nathanbland.passandplay.fourinarow.PopOut

/** Every game, in home-screen order. */
val GAMES: List<GameInfo<*>> = listOf(
    FourInARow,
    PopOut,
)
