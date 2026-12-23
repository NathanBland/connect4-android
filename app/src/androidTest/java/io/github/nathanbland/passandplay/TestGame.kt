package io.github.nathanbland.passandplay

import androidx.compose.ui.test.junit4.ComposeContentTestRule

/** Shows one game's full screen with an in-memory save and no tap lock between moves. */
fun <S : Position<S>> ComposeContentTestRule.showGame(info: GameInfo<S>, vararg moves: Int): Match<S> {
    var time = 0L
    val store = object : MatchStore {
        private val map = mutableMapOf<String, String>()
        override fun get(id: String) = map[id]
        override fun set(id: String, value: String) { map[id] = value }
    }
    val match = Match(info, store) { time += 10_000; time }
    for (move in moves) check(match.play(move)) { "illegal move $move" }
    setContent { AppTheme { GameScreen(match, onBack = {}) } }
    return match
}
