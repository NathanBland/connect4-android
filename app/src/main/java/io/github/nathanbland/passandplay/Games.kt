package io.github.nathanbland.passandplay

import io.github.nathanbland.passandplay.alike.Alike
import io.github.nathanbland.passandplay.checkers.Checkers
import io.github.nathanbland.passandplay.chess.Chess
import io.github.nathanbland.passandplay.dots.DotsAndBoxes
import io.github.nathanbland.passandplay.fourinarow.FourInARow
import io.github.nathanbland.passandplay.fourinarow.PopOut
import io.github.nathanbland.passandplay.gomoku.Gomoku
import io.github.nathanbland.passandplay.hex.Hex
import io.github.nathanbland.passandplay.mancala.Mancala
import io.github.nathanbland.passandplay.morris.Morris
import io.github.nathanbland.passandplay.reversi.Reversi
import io.github.nathanbland.passandplay.ultimate.Ultimate
import io.github.nathanbland.passandplay.walls.WallRace

/** Every game, in home-screen order. */
val GAMES: List<GameInfo<*>> = listOf(
    FourInARow,
    PopOut,
    Gomoku,
    Reversi,
    Checkers,
    Chess,
    DotsAndBoxes,
    Ultimate,
    Mancala,
    Morris,
    Hex,
    WallRace,
    Alike,
)
