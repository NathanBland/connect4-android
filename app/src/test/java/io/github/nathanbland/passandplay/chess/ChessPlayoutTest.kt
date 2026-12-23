package io.github.nathanbland.passandplay.chess

import io.github.nathanbland.passandplay.Match
import io.github.nathanbland.passandplay.MatchStore
import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.isOver
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

private const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

/** Which moves a playout prefers. */
private enum class Style { UNIFORM, LIVELY, SHUFFLE, FRESH }

private class Plan(val fen: String, val style: Style, val games: Int, val plies: Int = 200)

class ChessPlayoutTest {
    private val plans = listOf(
        Plan(START, Style.UNIFORM, 20),
        Plan(START, Style.LIVELY, 25),
        Plan(START, Style.SHUFFLE, 15),
        Plan("r3k2r/pppppppp/8/8/8/8/PPPPPPPP/R3K2R w KQkq - 0 1", Style.UNIFORM, 25, 60),
        Plan("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1", Style.LIVELY, 40, 30),
        Plan("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", Style.LIVELY, 25, 80),
        // Pawns about to promote, with and without something to take.
        Plan("4k3/1P4P1/8/8/8/8/1p4p1/4K3 w - - 0 1", Style.LIVELY, 40, 40),
        Plan("r1b1k1nr/1P4P1/8/8/8/8/1p4p1/R1B1K1NR w KQkq - 0 1", Style.LIVELY, 40, 40),
        // Pawns that can pass each other, for en passant.
        Plan("4k3/pppppppp/8/1P1P1P2/1p1p1p2/8/PPPPPPPP/4K3 w - - 0 1", Style.LIVELY, 50, 60),
        Plan("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", Style.LIVELY, 50, 60),
        Plan("8/5p2/8/r2Pk3/R2p4/5K2/2P5/8 w - - 0 1", Style.LIVELY, 60, 30),
        // Endgames: mates, stalemates, bare material, repetition and the 50-move rule.
        Plan("8/8/4k3/8/8/2QK4/8/8 w - - 0 1", Style.LIVELY, 30),
        Plan("8/8/4k3/8/8/2QK4/8/8 b - - 0 1", Style.UNIFORM, 30),
        Plan("8/2q5/3k4/8/8/4K3/8/8 w - - 0 1", Style.UNIFORM, 30),
        Plan("7k/8/5KQ1/8/8/8/8/8 w - - 0 1", Style.UNIFORM, 40, 20),
        Plan("8/8/8/8/8/5kq1/8/7K b - - 0 1", Style.UNIFORM, 40, 20),
        Plan("8/8/4k3/3r4/8/3RK3/8/8 w - - 60 1", Style.FRESH, 20),
        Plan("8/8/4k3/8/8/2RK4/8/8 b - - 0 1", Style.SHUFFLE, 20),
        Plan("8/2b5/4k3/8/8/3KB3/5B2/8 w - - 0 1", Style.FRESH, 10),
        Plan("4k3/2n5/8/8/8/8/5N2/4K3 w - - 0 1", Style.UNIFORM, 20),
        Plan("4k3/8/8/8/8/8/3P4/4K3 w - - 0 1", Style.UNIFORM, 20),
        Plan("2b1k3/8/8/8/8/8/8/1N2KB2 w - - 70 1", Style.FRESH, 20),
    )

    private fun letter(piece: Piece?): Char? = piece?.let {
        val letter = "pnbrqk"[it.kind.ordinal]
        if (it.white) letter.uppercaseChar() else letter
    }

    private fun compare(referee: Referee, state: ChessState, context: () -> String) {
        for (square in 0 until SQUARES) assertEquals(context(), referee[square], letter(state[square]))
        assertEquals(context(), referee.end, state.end)
        assertEquals(context(), referee.moves, state.legalMoves.toSet())
        assertEquals(context(), state.legalMoves.size, referee.moves.size)
        assertEquals(context(), referee.inCheck, state.inCheck)
        assertEquals(context(), if (referee.whiteToMove) state.first else state.first.other, state.turn)
        val outcome = when (referee.end) {
            null -> Outcome.InProgress
            End.CHECKMATE -> Outcome.Win(if (referee.whiteToMove) state.first.other else state.first)
            else -> Outcome.Draw
        }
        assertEquals(context(), outcome, state.outcome)
    }

    /** Every number a move could be, and some that could not, is refused unless it is legal. */
    private fun sweep(referee: Referee, state: ChessState) {
        for (number in -5000 until 6 * 4096) {
            assertEquals("$number in ${referee.fen()}", number in referee.moves, state.play(number) != null)
        }
        for (number in listOf(Int.MIN_VALUE, Int.MAX_VALUE, 1 shl 30)) assertEquals(null, state.play(number))
    }

    private fun checkMirror(referee: Referee) {
        val text = referee.fen()
        val plain = fen(text)
        val mirrored = fen(mirrorFen(text))
        val expected = plain.legalMoves.map { chessMove(it.from xor 56, it.to xor 56, it.promotion) }.toSet()
        assertEquals(text, expected, mirrored.legalMoves.toSet())
        assertEquals(text, plain.inCheck, mirrored.inCheck)
        assertEquals(text, plain.end, mirrored.end)
    }

    private fun choose(random: Random, style: Style, referee: Referee, moves: List<Int>): Int {
        val options = referee.legal.filter { it.number in referee.moves }.sortedBy { it.number }
        val preferred = when (style) {
            Style.UNIFORM -> emptyList()
            // Captures, promotions, castling, long pawn steps and checks.
            Style.LIVELY -> if (random.nextInt(3) == 0) {
                emptyList()
            } else {
                options.filter { step ->
                    referee[step.number.to] != null || step.promotion != null ||
                        kotlin.math.abs(step.number.to - step.number.from) == 16 ||
                        (referee[step.number.from]?.lowercaseChar() == 'k' &&
                            kotlin.math.abs(step.to.file - step.from.file) == 2) ||
                        (referee[step.number.from]?.lowercaseChar() == 'p' && step.from.file != step.to.file)
                }.ifEmpty { options.filter { referee.play(it.number).inCheck } }
            }
            // Take back your own last move, which soon repeats the position.
            Style.SHUFFLE -> {
                val last = moves.getOrNull(moves.size - 2)
                if (last == null || random.nextInt(5) == 0) {
                    emptyList()
                } else {
                    options.filter { it.number.from == last.to && it.number.to == last.from }
                }
            }
            // Keep going: nothing that captures, moves a pawn or repeats.
            Style.FRESH -> options.filter { step ->
                referee[step.number.to] == null && referee[step.number.from]?.lowercaseChar() != 'p' &&
                    referee.play(step.number).let { !it.repeated && it.moves.isNotEmpty() }
            }
        }
        return preferred.ifEmpty { options }.random(random).number
    }

    @Test fun `random games agree with the referee move for move, mirrored too`() {
        val random = Random(1234)
        val tally = mutableMapOf<String, Int>()
        fun count(what: String, white: Boolean) {
            val key = "$what ${if (white) "white" else "black"}"
            tally[key] = (tally[key] ?: 0) + 1
        }
        var positions = 0
        for (plan in plans) repeat(plan.games) {
            var referee = Referee.from(plan.fen, tally)
            var state = fen(plan.fen)
            val moves = mutableListOf<Int>()
            while (true) {
                compare(referee, state) { "${plan.fen} $moves" }
                if (positions % 331 == 0) sweep(referee, state)
                if (positions % 9 == 0) checkMirror(referee)
                positions++
                val white = referee.whiteToMove
                if (referee.inCheck) count("check", white)
                referee.end?.let { count(it.name, white) }
                if (referee.end != null || moves.size >= plan.plies) break

                val number = choose(random, plan.style, referee, moves)
                val from = number.from
                val to = number.to
                val kind = referee[from]!!.lowercaseChar()
                if (kind == 'k' && to - from == 2) count("castle short", white)
                if (kind == 'k' && from - to == 2) count("castle long", white)
                if (kind == 'p' && (to - from) % 8 != 0 && referee[to] == null) count("en passant", white)
                if (number.promotion != 0) count("promotion ${"qrbn"[number.promotion - 1]}", white)
                referee = referee.play(number)
                state = requireNotNull(state.play(number)) { "${plan.fen} $moves refused $number" }
                moves += number
                assertEquals(number, state.lastMove)
            }
        }
        println("positions=$positions ${tally.toSortedMap()}")
        val rare = listOf(
            "check", "castle short", "castle long", "castle out of check", "castle through check",
            "castle into check", "en passant", "en passant exposes king", "promotion q", "promotion r",
            "promotion b", "promotion n", "CHECKMATE", "STALEMATE", "REPETITION", "FIFTY_MOVES", "MATERIAL",
        )
        for (what in rare) for (color in listOf("white", "black")) {
            val seen = tally["$what $color"] ?: 0
            assertTrue("$what $color seen $seen times", seen >= 3)
        }
    }

    @Test fun `a saved game replays to the same state and undo gives the earlier one`() {
        val random = Random(99)
        fun replay(moves: List<Int>) = moves.fold(ChessState(Player.TWO)) { state, move -> state.play(move)!! }
        fun same(expected: ChessState, actual: ChessState) {
            assertEquals(expected.pieces, actual.pieces)
            assertArrayEquals(expected.legalMoves.toIntArray(), actual.legalMoves.toIntArray())
            assertEquals(expected.turn, actual.turn)
            assertEquals(expected.outcome, actual.outcome)
            assertEquals(expected.end, actual.end)
            assertEquals(expected.inCheck, actual.inCheck)
            assertEquals(expected.lastMove, actual.lastMove)
        }
        repeat(6) {
            val saved = mutableMapOf<String, String>()
            val store = object : MatchStore {
                override fun get(id: String) = saved[id]
                override fun set(id: String, value: String) { saved[id] = value }
            }
            var time = 0L
            val match = Match(Chess, store) { time += 10_000; time }
            val states = mutableListOf(match.state)
            while (!match.state.isOver && match.moves.size < 120) {
                assertTrue(match.play(match.state.legalMoves.random(random)))
                states += match.state
                same(match.state, match.moves.fold(ChessState(Player.ONE)) { state, move -> state.play(move)!! })
                same(match.state, Match(Chess, store) { time }.state)
            }
            while (match.canUndo) {
                match.undo()
                same(states[match.moves.size], match.state)
            }
        }
        // The other player moving first changes only who is who.
        val moves = listOf(move("e2e4"), move("e7e5"))
        assertEquals(replay(moves).legalMoves, moves.fold(ChessState(Player.ONE)) { s, m -> s.play(m)!! }.legalMoves)
    }

    @Test fun `replaying three hundred moves is quick`() {
        val random = Random(5)
        var moves: List<Int> = emptyList()
        while (moves.size < 300) {
            var state = ChessState(Player.ONE)
            val played = mutableListOf<Int>()
            while (played.size < 300) {
                // Any move that does not end the game.
                val next = state.legalMoves.shuffled(random).firstNotNullOfOrNull { move ->
                    state.play(move)?.takeIf { !it.isOver }?.let { move to it }
                } ?: break
                played += next.first
                state = next.second
            }
            moves = played
        }
        fun replay() = moves.fold(ChessState(Player.ONE)) { state, move -> state.play(move)!! }
        repeat(5) { replay() }
        val best = (1..5).minOf {
            val start = System.nanoTime()
            replay()
            (System.nanoTime() - start) / 1_000_000.0
        }
        println("replay of ${moves.size} moves took $best ms")
        assertTrue("$best ms", best < 100)
    }
}
