package io.github.nathanbland.passandplay.morris

import io.github.nathanbland.passandplay.Match
import io.github.nathanbland.passandplay.MatchStore
import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Player.ONE
import io.github.nathanbland.passandplay.Player.TWO
import io.github.nathanbland.passandplay.isOver
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Points are named in the usual way: columns a to g from the left, rows 1 to 7 from the bottom. */
class MorrisStateTest {
    private fun point(name: String): Int {
        val row = 7 - (name[1] - '0')
        val column = name[0] - 'a'
        return (0 until POINTS).single { rowOf(it) == row && columnOf(it) == column }
    }

    private fun place(name: String) = moveOf(HAND, point(name))
    private fun slide(from: String, to: String) = moveOf(point(from), point(to))
    private fun take(name: String) = moveOf(point(name), HAND)

    private fun board(white: String, black: String): String {
        val cells = CharArray(POINTS) { '.' }
        for (name in white.split(" ").filter { it.isNotEmpty() }) cells[point(name)] = 'w'
        for (name in black.split(" ").filter { it.isNotEmpty() }) cells[point(name)] = 'b'
        return String(cells)
    }

    private fun position(
        white: String, black: String, turn: Player = ONE, whiteHand: Int = 0, blackHand: Int = 0, quiet: Int = 0,
    ) = MorrisState.at(ONE, turn, board(white, black), whiteHand, blackHand, quiet)

    private fun MorrisState.playAll(vararg moves: Int) = moves.fold(this) { state, move ->
        checkNotNull(state.play(move)) { "illegal ${fromOf(move)} ${toOf(move)}" }
    }

    @Test fun `the board has 24 points and 16 lines, each point on two of them`() {
        assertEquals(POINTS, (0 until POINTS).map { rowOf(it) to columnOf(it) }.toSet().size)
        assertEquals(16, LINES.size)
        assertEquals(16, LINES.map { it.toSet() }.toSet().size)
        for (p in 0 until POINTS) assertEquals(2, LINES.count { p in it })
    }

    @Test fun `a new game starts with nine men each in hand`() {
        val state = MorrisState(TWO)
        assertEquals(TWO, state.turn)
        assertEquals(9, state.inHand(ONE))
        assertEquals(9, state.count(TWO))
        assertEquals((0 until POINTS).map { moveOf(HAND, it) }, state.legalMoves)
    }

    @Test fun `men are placed in turn on empty points only`() {
        val state = MorrisState(ONE).playAll(place("a1"))
        assertEquals(TWO, state.turn)
        assertEquals(8, state.inHand(ONE))
        assertNull(state.play(place("a1")))
        assertNull(state.play(slide("a1", "a4")))
        assertNull(state.play(take("a1")))
    }

    @Test fun `no man moves until all of that player's are placed`() {
        val state = position("a1", "g7", whiteHand = 1, blackHand = 1)
        assertTrue(state.legalMoves.all { fromOf(it) == HAND })
    }

    @Test fun `closing a mill keeps the turn until a man is removed`() {
        val mill = MorrisState(ONE).playAll(place("a1"), place("b2"), place("a4"), place("b4"), place("a7"))
        assertTrue(mill.removing)
        assertEquals(ONE, mill.turn)
        assertEquals(listOf(take("b4"), take("b2")).sorted(), mill.legalMoves.sorted())
        assertNull(mill.play(place("g7")))
        val after = mill.playAll(take("b4"))
        assertEquals(TWO, after.turn)
        assertEquals(8, after.count(TWO))
        assertNull(after[point("b4")])
        assertEquals(point("b4"), after.removed!!.point)
    }

    @Test fun `a man in a mill is safe while another is not`() {
        val state = position("a1 a4 d3", "b2 b4 b6 g7", quiet = 4).playAll(slide("d3", "c3"))
        assertTrue(!state.removing) // c3 closes nothing
        val mill = position("a1 a4 d7", "b2 b4 b6 g7").playAll(slide("d7", "a7"))
        assertEquals(listOf(take("g7")), mill.legalMoves)
        assertNull(mill.play(take("b4")))
    }

    @Test fun `any man may be removed when all are in mills`() {
        val mill = position("a1 a4 d7 g1", "b2 b4 b6").playAll(slide("d7", "a7"))
        assertEquals(setOf(take("b2"), take("b4"), take("b6")), mill.legalMoves.toSet())
    }

    @Test fun `two mills at once remove only one man`() {
        // d1 finishes both a1-d1-g1 and d1-d2-d3.
        val mill = position("a1 g1 d2 d3", "a4 g4 b4 f4", whiteHand = 1, blackHand = 0)
            .playAll(place("d1"))
        assertEquals(2, mill.mills.size)
        val after = mill.playAll(take("a4"))
        assertTrue(!after.removing)
        assertEquals(TWO, after.turn)
    }

    @Test fun `a mill can be opened and closed again`() {
        val state = position("a1 a4 a7 g1", "c3 c4 c5 e3 e5")
            .playAll(slide("a7", "d7"), slide("e3", "d3"), slide("d7", "a7"))
        assertTrue(state.removing)
    }

    @Test fun `men move one step along a line`() {
        val state = position("d2 a1 g7 a7", "g1 f4 e3 c5")
        assertEquals(
            setOf(slide("d2", "b2"), slide("d2", "f2"), slide("d2", "d1"), slide("d2", "d3")),
            state.legalMoves.filter { fromOf(it) == point("d2") }.toSet(),
        )
        assertNull(state.play(slide("a1", "g1")))
        assertNull(state.play(slide("a1", "b2")))
    }

    @Test fun `a player with three men flies, and one with four does not`() {
        val state = position("a1 d2 g7", "a4 b4 c4 e4")
        assertTrue(state.canFly(ONE))
        assertEquals(3 * (POINTS - 7), state.legalMoves.size)
        val black = state.playAll(slide("a1", "f6"))
        assertTrue(!black.canFly(TWO))
        assertNull(black.play(slide("a4", "g4")))
    }

    @Test fun `three men with some still in hand do not fly`() {
        val state = position("a1 d2", "a4 b4 c4", whiteHand = 1)
        assertTrue(!state.canFly(ONE))
    }

    @Test fun `being left with two men loses`() {
        val state = position("a1 a4 d7", "b2 g1 g4").playAll(slide("d7", "a7"), take("g4"))
        assertEquals(Outcome.Win(ONE), state.outcome)
        assertTrue(state.legalMoves.isEmpty())
        assertNull(state.play(slide("b2", "b4")))
    }

    @Test fun `men still in hand count toward the total`() {
        val state = position("a1 a4", "b2 g1", whiteHand = 1, blackHand = 2).playAll(place("a7"), take("g1"))
        assertEquals(Outcome.InProgress, state.outcome)
        assertEquals(3, state.count(TWO))
    }

    @Test fun `having no move loses`() {
        // Black's four men in the corner points of the outer square are all shut in.
        val state = position("d7 a4 g4 b2", "a7 g7 a1 g1", turn = ONE).playAll(slide("b2", "d2"))
        assertEquals(Outcome.InProgress, state.outcome)
        val stuck = position("d7 a4 g4 c4 d1", "a7 g7 a1 g1").playAll(slide("c4", "b4"))
        assertEquals(Outcome.Win(ONE), stuck.outcome)
    }

    @Test fun `the third time a position comes up is a draw`() {
        var state = position("a1 d2 b4 e5", "g7 d6 f4 c3")
        val round = intArrayOf(slide("a1", "a4"), slide("g7", "g4"), slide("a4", "a1"), slide("g4", "g7"))
        state = state.playAll(*round)
        assertEquals(Outcome.InProgress, state.outcome)
        state = state.playAll(*round)
        assertEquals(Outcome.Draw, state.outcome)
        assertEquals(DrawReason.REPETITION, state.drawReason)
    }

    @Test fun `fifty moves each without a mill is a draw`() {
        val before = position("a1 d2 b4 e5", "g7 d6 f4 c3", quiet = QUIET_LIMIT - 1)
        val state = before.playAll(slide("a1", "a4"))
        assertEquals(Outcome.Draw, state.outcome)
        assertEquals(DrawReason.FIFTY_MOVES, state.drawReason)
    }

    @Test fun `a mill resets the fifty move count, and placing does not add to it`() {
        val mill = position("a1 a4 d7 e5", "b2 b4 f4 c3", quiet = QUIET_LIMIT - 1).playAll(slide("d7", "a7"))
        assertEquals(Outcome.InProgress, mill.outcome)
        assertEquals(0, mill.playAll(take("b2")).quietTurns)
        assertEquals(0, MorrisState(ONE).playAll(place("a1"), place("g7")).quietTurns)
    }

    // Saving and undo, part way through a mill

    private class MapStore : MatchStore {
        val map = mutableMapOf<String, String>()
        override fun get(id: String) = map[id]
        override fun set(id: String, value: String) { map[id] = value }
    }

    @Test fun `a mill waiting for its capture survives saving, loading and undo`() {
        var time = 0L
        val store = MapStore()
        val match = Match(Morris, store) { time += 10_000; time }
        for (name in listOf("a1", "b2", "a4", "b4", "a7")) assertTrue(match.play(place(name)))
        val again = Match(Morris, store) { 0 }
        assertTrue(again.state.removing)
        val phone = Match(Morris, MapStore()) { 0 }
        assertTrue(phone.load(match.saved, 0))
        assertTrue(phone.state.removing)
        assertTrue(match.play(take("b4")))
        match.undo()
        assertTrue(match.state.removing)
        assertNotNull(match.state[point("b4")])
        match.undo()
        assertTrue(!match.state.removing)
        assertNull(match.state[point("a7")])
        assertEquals(7, match.state.inHand(ONE))
    }

    // Random games, compared with a referee that works from the board's geometry alone

    private class Referee {
        private val places = (0 until POINTS).map { rowOf(it) to columnOf(it) }
        val board = arrayOfNulls<Player>(POINTS)
        val hand = mutableMapOf(ONE to MEN, TWO to MEN)
        var turn = ONE
        var removing = false
        private var quiet = 0
        private val seen = mutableListOf<String>()

        /** Two points share a line if they are level and the middle of the board is not between them. */
        private fun inLine(a: Int, b: Int): Boolean {
            val (ar, ac) = places[a]
            val (br, bc) = places[b]
            return (ar == br && !(ar == 3 && (ac - 3) * (bc - 3) < 0)) ||
                (ac == bc && !(ac == 3 && (ar - 3) * (br - 3) < 0))
        }

        private fun adjacent(a: Int, b: Int) = a != b && inLine(a, b) && places.indices.none { c ->
            c != a && c != b && inLine(a, c) && inLine(c, b) &&
                abs(places[c].first - places[a].first) + abs(places[c].second - places[a].second) <
                abs(places[b].first - places[a].first) + abs(places[b].second - places[a].second)
        }

        private fun inMill(point: Int): Boolean {
            val owner = board[point] ?: return false
            return listOf<(Int) -> Int>({ places[it].first }, { places[it].second }).any { axis ->
                places.indices.count { board[it] == owner && inLine(point, it) && axis(it) == axis(point) } == 3
            }
        }

        private fun total(player: Player) = board.count { it == player } + hand.getValue(player)

        fun moves(): Set<Int> {
            val empty = board.indices.filter { board[it] == null }
            val own = board.indices.filter { board[it] == turn }
            if (removing) {
                val theirs = board.indices.filter { board[it] == turn.other }
                return theirs.filterNot(::inMill).ifEmpty { theirs }.map { moveOf(it, HAND) }.toSet()
            }
            if (total(turn) < 3) return emptySet()
            if (hand.getValue(turn) > 0) return empty.map { moveOf(HAND, it) }.toSet()
            return own.flatMap { from ->
                empty.filter { total(turn) == 3 || adjacent(from, it) }.map { moveOf(from, it) }
            }.toSet()
        }

        private fun key() = board.joinToString { it?.name ?: "-" } + turn + hand

        val outcome: Outcome get() = when {
            removing -> Outcome.InProgress
            moves().isEmpty() -> Outcome.Win(turn.other)
            seen.count { it == key() } >= 3 || quiet >= 100 -> Outcome.Draw
            else -> Outcome.InProgress
        }

        fun play(move: Int) {
            val from = fromOf(move)
            val to = toOf(move)
            val moving = hand.values.all { it == 0 }
            if (to == HAND) {
                board[from] = null
                removing = false
                seen.clear()
                quiet = 0
            } else {
                if (from == HAND) hand[turn] = hand.getValue(turn) - 1 else board[from] = null
                board[to] = turn
                if (inMill(to)) {
                    removing = true
                    return
                }
                if (moving) quiet++
            }
            turn = turn.other
            seen += key()
        }
    }

    @Test fun `thousands of random games agree with the referee`() {
        val results = mutableMapOf<Any, Int>()
        for (seed in 0 until 3000) {
            val random = Random(seed)
            var state = MorrisState(ONE)
            val referee = Referee()
            var length = 0
            while (!state.isOver) {
                assertEquals("seed $seed", referee.moves(), state.legalMoves.toSet())
                assertEquals("seed $seed", state.legalMoves.size, state.legalMoves.toSet().size)
                val move = state.legalMoves.random(random)
                state = state.play(move)!!
                referee.play(move)
                assertEquals("seed $seed", referee.turn.takeUnless { state.isOver }, state.turn.takeUnless { state.isOver })
                assertEquals("seed $seed", referee.outcome, state.outcome)
                for (p in 0 until POINTS) assertEquals(referee.board[p], state[p]?.player)
                val ids = (0 until POINTS).mapNotNull { state[it]?.id }
                assertEquals(ids.size, ids.toSet().size)
                assertTrue("seed $seed goes on too long", ++length < 2000)
            }
            results.merge(state.drawReason ?: state.outcome, 1, Int::plus)
        }
        // Both players win some, so the playouts reach the end of the game.
        assertTrue("$results", (results[Outcome.Win(ONE)] ?: 0) > 0 && (results[Outcome.Win(TWO)] ?: 0) > 0)
    }
}
