package io.github.nathanbland.passandplay.phones

import io.github.nathanbland.passandplay.GAMES
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.Match
import io.github.nathanbland.passandplay.MatchStore
import io.github.nathanbland.passandplay.Player.ONE
import io.github.nathanbland.passandplay.Player.TWO
import io.github.nathanbland.passandplay.isOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SessionTest {
    private class MapStore : MatchStore {
        val map = mutableMapOf<String, String>()
        override fun get(id: String) = map[id]
        override fun set(id: String, value: String) { map[id] = value }
    }

    /** Two phones and the lines travelling between them, delivered in order but whenever asked. */
    private class Pair(games: List<GameInfo<*>> = GAMES, hostIsOne: Boolean = true) {
        var time = 0L
        val host = Session(true, if (hostIsOne) ONE else TWO, games, MapStore()) { time }
        val guest = Session(false, if (hostIsOne) TWO else ONE, games, MapStore()) { time }
        val toGuest = ArrayDeque<String>()
        val toHost = ArrayDeque<String>()

        fun connect() {
            host.connect { toGuest += it }
            guest.connect { toHost += it }
        }

        fun drop() {
            toGuest.clear()
            toHost.clear()
            host.disconnect()
            guest.disconnect()
        }

        fun deliverOne(random: Random): Boolean {
            val queue = listOf(toGuest, toHost).filter { it.isNotEmpty() }.randomOrNull(random) ?: return false
            (if (queue === toGuest) guest else host).receive(queue.removeFirst())
            return true
        }

        fun settle() {
            var lines = 0
            while (deliverOne(Random)) check(++lines < 10_000) { "the phones never stop talking" }
        }

        fun session(isHost: Boolean) = if (isHost) host else guest
        fun match(isHost: Boolean, id: String) = session(isHost).matches.first { it.info.id == id }

        fun assertSame(why: String) {
            for ((a, b) in host.matches zip guest.matches) {
                assertEquals("$why ${a.info.id}", a.saved, b.saved)
                assertEquals("$why ${a.info.id} round", a.round, b.round)
            }
        }
    }

    private fun Pair.play(isHost: Boolean, id: String, move: Int): Boolean {
        time += 10_000
        return session(isHost).play(match(isHost, id), move).also { settle() }
    }

    private fun connected(hostIsOne: Boolean = true) = Pair(hostIsOne = hostIsOne).apply { connect(); settle() }

    @Test fun `moves reach the other phone`() {
        val phones = connected()
        assertTrue(phones.play(true, "four", 3))
        assertTrue(phones.play(false, "four", 4))
        assertEquals(listOf(3, 4), phones.match(true, "four").moves)
        phones.assertSame("after two moves")
    }

    @Test fun `each phone only plays its own side`() {
        val phones = connected()
        assertFalse(phones.play(false, "four", 3))
        phones.play(true, "four", 3)
        assertFalse(phones.play(true, "four", 3))
        assertEquals(1, phones.match(false, "four").moves.size)
        val swapped = connected(hostIsOne = false)
        assertFalse(swapped.play(true, "four", 3))
        assertTrue(swapped.play(false, "four", 3))
    }

    @Test fun `a phone cannot move for the other player by message`() {
        val phones = connected()
        val match = phones.match(true, "four")
        val position = "0.0.0.1"
        phones.host.receive("move four $position 3")
        assertTrue(match.moves.isEmpty())
        phones.host.receive("new four $position")
        phones.host.receive("yes four $position NEW")
        phones.play(true, "four", 3)
        phones.host.receive("save four 5 0;9,9;")
        phones.settle()
        assertEquals(listOf(3), match.moves)
        assertEquals(0, match.wins(TWO))
        phones.assertSame("after cheating")
    }

    @Test fun `illegal and garbled lines change nothing`() {
        val phones = connected()
        phones.play(true, "four", 3)
        val lines = listOf(
            "", " ", "move", "move four", "move four x", "move four x y", "move nosuch 0.0.0.1 3", "save four",
            "save four 0", "save four 0 junk", "save four 0 0;0,0;9,9", "open", "open nosuch", "at", "at four",
            "yes four", "no four", "ask four 0 WAT", "sync", "hello 1 x four", "\u0000\uFFFF", "move four 0.0.0.1 99999999999",
        )
        for (line in lines) {
            phones.host.receive(line)
            phones.guest.receive(line)
            phones.settle()
        }
        assertEquals(listOf(3), phones.match(true, "four").moves)
        phones.assertSame("after garbage")
    }

    @Test fun `opening a game opens it on both phones, and the host settles a tie`() {
        val phones = connected()
        phones.guest.choose(phones.match(false, "chess"))
        phones.settle()
        assertEquals("chess", phones.host.open?.info?.id)
        assertEquals("chess", phones.guest.open?.info?.id)
        phones.host.choose(phones.match(true, "four"))
        phones.guest.choose(phones.match(false, "dots"))
        phones.settle()
        assertEquals("dots", phones.host.open?.info?.id)
        assertEquals("dots", phones.guest.open?.info?.id)
        phones.guest.closeMatch()
        phones.settle()
        assertNull(phones.guest.open)
        assertEquals("dots", phones.host.open?.info?.id)
    }

    @Test fun `undo needs the other player to agree`() {
        for (hostAsks in listOf(true, false)) {
            val phones = connected(hostIsOne = hostAsks)
            val mine = phones.match(hostAsks, "four")
            val asker = phones.session(hostAsks)
            val other = phones.session(!hostAsks)
            phones.play(hostAsks, "four", 3)
            assertFalse(other.canUndo(phones.match(!hostAsks, "four")))
            asker.undo(mine)
            phones.settle()
            assertTrue(asker.isAsking(mine))
            assertFalse(asker.canUndo(mine))
            assertEquals(Favor.UNDO, other.favorAsked?.second)

            other.answer(false)
            phones.settle()
            assertTrue(asker.wasRefused(mine))
            assertEquals(1, mine.moves.size)

            asker.undo(mine)
            phones.settle()
            other.answer(true)
            phones.settle()
            assertTrue(mine.moves.isEmpty())
            assertFalse(asker.isAsking(mine) || asker.wasRefused(mine))
            phones.assertSame("after undo")
        }
    }

    @Test fun `a request lapses when the board changes first`() {
        val phones = connected()
        phones.play(true, "four", 3)
        phones.host.undo(phones.match(true, "four"))
        // The guest moves before the request arrives.
        phones.time += 10_000
        assertTrue(phones.guest.play(phones.match(false, "four"), 4))
        phones.settle()
        assertNull(phones.guest.favorAsked)
        assertFalse(phones.host.isAsking(phones.match(true, "four")))
        phones.guest.answer(true)
        phones.settle()
        assertEquals(listOf(3, 4), phones.match(true, "four").moves)
        phones.assertSame("after lapse")
    }

    @Test fun `new game asks mid-game but not after the end`() {
        val phones = connected()
        phones.play(true, "four", 0)
        phones.guest.newGame(phones.match(false, "four"))
        phones.settle()
        assertEquals(1, phones.match(true, "four").moves.size)
        assertEquals(Favor.NEW, phones.host.favorAsked?.second)
        phones.host.answer(true)
        phones.settle()
        assertTrue(phones.match(false, "four").moves.isEmpty())

        for (move in listOf(0, 1, 0, 1, 0, 1, 0)) phones.play(phones.match(true, "four").state.turn == ONE, "four", move)
        assertTrue(phones.match(true, "four").state.isOver)
        // Both press it at once.
        phones.host.newGame(phones.match(true, "four"))
        phones.guest.newGame(phones.match(false, "four"))
        phones.settle()
        phones.assertSame("after new game")
        assertEquals(1, phones.match(false, "four").wins(ONE))
        assertEquals(TWO, phones.match(false, "four").state.first)
        assertEquals(2, phones.match(false, "four").round)
    }

    @Test fun `quick moves in a row survive arriving together`() {
        // Mancala's third pit earns another turn: both moves are made before either is delivered.
        val phones = connected(hostIsOne = false)
        val match = phones.match(false, "mancala")
        phones.time += 10_000
        assertTrue(phones.guest.play(match, 2))
        phones.time += 10_000
        assertTrue(phones.guest.play(match, 5))
        val shown = match.state
        phones.settle()
        assertEquals(listOf(2, 5), phones.match(true, "mancala").moves)
        assertTrue("confirming a move must not redraw the board", shown === match.state)
    }

    @Test fun `nothing can be done while disconnected, and reconnecting catches up`() {
        val phones = connected()
        phones.host.choose(phones.match(true, "four"))
        phones.settle()
        phones.play(true, "four", 3)
        phones.time += 10_000
        phones.guest.play(phones.match(false, "four"), 4)
        phones.drop()
        assertFalse(phones.host.play(phones.match(true, "four"), 1))
        assertFalse(phones.guest.canUndo(phones.match(false, "four")))
        phones.guest.closeMatch()
        phones.connect()
        phones.settle()
        phones.assertSame("after reconnecting")
        assertEquals("four", phones.guest.open?.info?.id)
        assertTrue(phones.play(false, "four", 4))
    }

    @Test fun `only games both phones have are offered`() {
        val phones = Pair(GAMES.take(2))
        phones.connect()
        phones.settle()
        phones.host.receive("open chess")
        assertNull(phones.host.open)
        assertEquals(2, phones.guest.matches.size)
    }

    /** Every legal move, found by trying: slow, but it needs no knowledge of the game. */
    private fun Match<*>.someMove(random: Random): Int? {
        val limit = when (info.id) { "chess" -> 5 * 4096; "checkers" -> 4096; "gomoku" -> 225; "morris" -> 625; "walls" -> 209; else -> 128 }
        val from = random.nextInt(limit)
        return (0 until limit).asSequence().map { (it + from) % limit }.firstOrNull { state.play(it) != null }
    }

    @Test fun `phones always end up the same, whatever order things happen in`() {
        val counts = sortedMapOf<String, Int>()
        fun count(what: String) = counts.merge(what, 1, Int::plus)
        repeat(2_000) { seed ->
            val random = Random(seed)
            val phones = Pair(hostIsOne = random.nextBoolean())
            phones.connect()
            // A few games at a time, so that they get far enough to end.
            val ids = GAMES.map { it.id }.shuffled(random).take(1 + random.nextInt(2))
            repeat(400) {
                phones.time += random.nextLong(1_200)
                val isHost = random.nextBoolean()
                val session = phones.session(isHost)
                val match = phones.match(isHost, ids.random(random))
                when (random.nextInt(100)) {
                    in 0..44 -> phones.deliverOne(random)
                    in 45..84 -> if (session.myTurn(match)) {
                        if (session.play(match, match.someMove(random)!!)) count("move")
                    }
                    in 85..87 -> if (session.canUndo(match)) { session.undo(match); count("ask undo") }
                    88 -> if (random.nextInt(4) == 0) { session.newGame(match); count("new game") }
                    in 89..94 -> session.favorAsked?.let {
                        val yes = random.nextBoolean()
                        session.answer(yes)
                        count(if (yes) "granted" else "refused")
                    }
                    95 -> session.choose(match)
                    96 -> session.closeMatch()
                    97 -> if (random.nextInt(4) == 0) {
                        phones.drop()
                        if (random.nextBoolean()) phones.connect() else count("stayed apart")
                        count("dropped")
                    }
                    else -> if (!phones.host.connected) phones.connect()
                }
                if (match.state.isOver) count("over")
            }
            if (!phones.host.connected) phones.connect()
            phones.settle()
            phones.assertSame("seed $seed")
            for (id in ids) assertTrue(phones.host.myTurn(phones.match(true, id)) != phones.guest.myTurn(phones.match(false, id)) || phones.match(true, id).state.isOver)
        }
        println("SESSION $counts")
        for (what in listOf("ask undo", "granted", "refused", "new game", "dropped", "stayed apart", "over")) {
            assertTrue("$counts", counts.getOrDefault(what, 0) > 50)
        }
    }
}
