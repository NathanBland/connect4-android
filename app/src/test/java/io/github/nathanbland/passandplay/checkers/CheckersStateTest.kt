package io.github.nathanbland.passandplay.checkers

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Player.ONE
import io.github.nathanbland.passandplay.Player.TWO
import io.github.nathanbland.passandplay.isOver
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout

/**
 * Squares are named as on a chessboard, a1 being red's lower left. Positions list pieces such as
 * "rc3 Wd4": r and w are red and white men, R and W kings.
 *
 * Most rules run through [both], which plays each scenario as written and again with the colors
 * swapped and the board turned half way round, so it is checked for each color.
 */
class CheckersStateTest {
    private fun square(name: String) = (8 - (name[1] - '0')) * 8 + (name[0] - 'a')

    private fun name(square: Int) = "${'a' + square % 8}${8 - square / 8}"

    private fun move(text: String) = square(text.substring(0, 2)) * 64 + square(text.substring(3))

    private fun diagram(pieces: String): Array<String> {
        val cells = CharArray(64) { '.' }
        for (piece in pieces.split(" ")) cells[square(piece.drop(1))] = piece[0]
        return Array(8) { String(cells, it * 8, 8) }
    }

    private fun position(pieces: String, turn: Char = 'r', quiet: Int = 0, first: Player = ONE) =
        CheckersState.at(first, if (turn == 'r') first else first.other, *diagram(pieces), quietTurns = quiet)

    /** A scenario seen from one color: every square and color is given as if it were written for red. */
    private inner class Scenario(val swapped: Boolean, var state: CheckersState) {
        fun at(name: String) = if (swapped) 63 - square(name) else square(name)
        private fun back(square: Int) = name(if (swapped) 63 - square else square)
        private fun encode(text: String) = at(text.substring(0, 2)) * 64 + at(text.substring(3))

        val mover: Player get() = if (swapped) state.first.other else state.first
        val other: Player get() = mover.other

        fun legal() = state.legalMoves.map { back(it / 64) + "-" + back(it % 64) }.toSet()

        fun allows(text: String) = state.play(encode(text)) != null

        fun play(vararg moves: String) = apply {
            for (text in moves) state = requireNotNull(state.play(encode(text))) { "illegal $text, swapped=$swapped" }
        }

        /** The piece on a square, lettered as in the scenario, or a dot. */
        fun piece(name: String): Char {
            val piece = state[at(name)] ?: return '.'
            val letter = if (piece.player == mover) 'r' else 'w'
            return if (piece.king) letter.uppercaseChar() else letter
        }
    }

    private fun both(pieces: String, turn: Char = 'r', quiet: Int = 0, test: Scenario.() -> Unit) {
        Scenario(false, position(pieces, turn, quiet)).test()
        val turned = pieces.split(" ").joinToString(" ") { piece ->
            val color = if (piece[0].lowercaseChar() == 'r') 'w' else 'r'
            (if (piece[0].isUpperCase()) color.uppercaseChar() else color) + name(63 - square(piece.drop(1)))
        }
        Scenario(true, position(turned, if (turn == 'r') 'w' else 'r', quiet)).test()
    }

    private fun moves(vararg moves: String) = setOf(*moves)

    // Setting up

    @Test fun `each side starts with twelve men on the dark squares of its three rows`() {
        for (first in Player.entries) {
            val state = CheckersState(first)
            val red = "a1 c1 e1 g1 b2 d2 f2 h2 a3 c3 e3 g3".split(" ").map(::square).toSet()
            val white = "b8 d8 f8 h8 a7 c7 e7 g7 b6 d6 f6 h6".split(" ").map(::square).toSet()
            assertEquals(red, (0 until 64).filter { state[it]?.player == first }.toSet())
            assertEquals(white, (0 until 64).filter { state[it]?.player == first.other }.toSet())
            assertTrue((0 until 64).none { state[it]?.king == true })
            assertEquals(12, state.count(ONE))
            assertEquals(12, state.count(TWO))
            assertEquals((0 until 24).toList(), (0 until 64).mapNotNull { state[it]?.id })
        }
    }

    @Test fun `red moves first and belongs to whoever starts`() {
        for (first in Player.entries) {
            val state = CheckersState(first)
            assertEquals(first, state.turn)
            val expected = "a3-b4 c3-b4 c3-d4 e3-d4 e3-f4 g3-f4 g3-h4".split(" ").map(::move).toSet()
            assertEquals(expected, state.legalMoves.toSet())
            assertNull(state.play(move("b6-a5")))
            val next = state.play(move("c3-d4"))!!
            assertEquals(first.other, next.turn)
            assertNull(next.play(move("e3-f4")))
            assertNotNull(next.play(move("b6-a5")))
        }
    }

    // Plain moves

    @Test fun `a man steps one square diagonally forward`() = both("rc3 wh8") {
        assertEquals(moves("c3-b4", "c3-d4"), legal())
        for (bad in listOf("c3-b2", "c3-d2", "c3-c4", "c3-c5", "c3-b3", "c3-e5", "c3-a5", "c3-c3")) {
            assertTrue(bad, !allows(bad))
        }
        play("c3-d4")
        assertEquals('r', piece("d4"))
        assertEquals('.', piece("c3"))
        assertEquals(other, state.turn)
    }

    @Test fun `a man cannot step onto a piece`() = both("rc3 rb4 rd4 wh8") {
        assertEquals(moves("b4-a5", "b4-c5", "d4-c5", "d4-e5"), legal())
    }

    @Test fun `a king steps one square in any diagonal direction, and no further`() = both("Rd4 wh8") {
        assertEquals(moves("d4-c3", "d4-e3", "d4-c5", "d4-e5"), legal())
        for (bad in listOf("d4-b2", "d4-f6", "d4-b6", "d4-d5", "d4-e4", "d4-d6")) assertTrue(bad, !allows(bad))
    }

    @Test fun `a piece cannot move an opponent's piece`() = both("rc3 we5") {
        assertTrue(!allows("e5-d4"))
    }

    // Jumping

    @Test fun `a man jumps forward over an enemy to the empty square beyond`() = both("rc3 wd4 wh8") {
        assertEquals(moves("c3-e5"), legal())
        play("c3-e5")
        assertEquals('.', piece("d4"))
        assertEquals('r', piece("e5"))
        assertEquals(1, state.count(other))
        assertEquals(at("d4"), state.captured!!.square)
        assertEquals(other, state.captured!!.piece.player)
        assertEquals(other, state.turn)
    }

    @Test fun `a man can jump a king`() = both("rc3 Wd4 wh8") {
        assertEquals(moves("c3-e5"), legal())
    }

    @Test fun `no piece jumps its own color`() = both("rc3 rd4 wh8") {
        assertTrue(!allows("c3-e5"))
        assertEquals(moves("c3-b4", "d4-c5", "d4-e5"), legal())
    }

    @Test fun `a jump needs an empty square beyond`() = both("rc3 wd4 we5") {
        assertTrue(!allows("c3-e5"))
        assertEquals(moves("c3-b4"), legal())
    }

    @Test fun `a jump is only over the neighboring square`() = both("rc3 we5 Rb2 wh8") {
        assertTrue(!allows("c3-f6"))
        assertEquals(moves("c3-b4", "c3-d4", "b2-a1", "b2-c1", "b2-a3"), legal())
    }

    @Test fun `a man does not jump backward and is not forced to`() = both("re5 wd4 wh8") {
        assertTrue(!allows("e5-c3"))
        assertEquals(moves("e5-d6", "e5-f6"), legal())
    }

    @Test fun `a king jumps backward`() = both("Re5 wd4 wh8") {
        assertEquals(moves("e5-c3"), legal())
        play("e5-c3")
        assertEquals('R', piece("c3"))
        assertEquals('.', piece("d4"))
    }

    @Test fun `a jump must be taken`() = both("rc3 rg1 Ra1 wd4 wh8") {
        assertEquals(moves("c3-e5"), legal())
        for (step in listOf("c3-b4", "g1-f2", "g1-h2", "a1-b2")) assertTrue(step, !allows(step))
    }

    @Test fun `any jump may be chosen, not only the longest`() = both("rc3 wb4 wd4 wf6 wh8") {
        assertEquals(moves("c3-a5", "c3-e5"), legal())
        play("c3-a5")
        assertEquals(other, state.turn)
        assertNull(state.jumping)
    }

    @Test fun `any piece that can jump may be chosen`() = both("rc3 rg3 wd4 wf4 wh8") {
        assertEquals(moves("c3-e5", "g3-e5"), legal())
    }

    // Multiple jumps

    @Test fun `a multiple jump is finished by the same piece before the turn passes`() =
        both("rc3 rg1 wd4 wf6 wa7") {
            play("c3-e5")
            assertEquals(mover, state.turn)
            assertEquals(at("e5"), state.jumping)
            assertEquals('.', piece("d4"))
            assertEquals(moves("e5-g7"), legal())
            for (bad in listOf("e5-d6", "g1-f2", "g1-h2")) assertTrue(bad, !allows(bad))
            play("e5-g7")
            assertEquals(other, state.turn)
            assertNull(state.jumping)
            assertEquals(1, state.count(other))
        }

    @Test fun `no other piece can jump during a multiple jump`() = both("rc3 ra5 wb6 wd4 wf6 wh8") {
        assertEquals(moves("c3-e5", "a5-c7"), legal())
        play("c3-e5")
        assertEquals(moves("e5-g7"), legal())
        assertTrue(!allows("a5-c7"))
    }

    @Test fun `a multiple jump may branch either way`() = both("rc3 wd4 wd6 wf6 wa7") {
        play("c3-e5")
        assertEquals(moves("e5-c7", "e5-g7"), legal())
        play("e5-c7")
        assertEquals(other, state.turn)
        assertEquals('w', piece("f6"))
    }

    @Test fun `a man does not continue a jump backward`() = both("rc3 wd4 wf4 wa7") {
        play("c3-e5")
        assertEquals(other, state.turn)
        assertEquals('w', piece("f4"))
    }

    @Test fun `a king continues a jump in any direction`() = both("Rc3 wd4 wf4 wa7") {
        play("c3-e5")
        assertEquals(moves("e5-g3"), legal())
    }

    @Test fun `a king can jump in a circle back to where it started`() = both("Rc3 wd4 wd6 wb6 wb4") {
        assertEquals(moves("c3-e5", "c3-a5"), legal())
        play("c3-e5")
        // The piece already jumped is gone, so there is no going back over it.
        assertTrue(!allows("e5-c3"))
        play("e5-c7", "c7-a5", "a5-c3")
        assertEquals('R', piece("c3"))
        assertEquals(0, state.count(other))
        assertEquals(Outcome.Win(mover), state.outcome)
    }

    // Kings

    @Test fun `a man is crowned by stepping onto the far row`() = both("rc7 wh2") {
        play("c7-b8")
        assertEquals('R', piece("b8"))
        assertTrue(state.crowned)
        assertEquals(other, state.turn)
    }

    @Test fun `a man short of the far row is not crowned`() = both("rc5 wh2") {
        play("c5-b6")
        assertEquals('r', piece("b6"))
        assertTrue(!state.crowned)
    }

    @Test fun `a man is crowned by jumping onto the far row`() = both("rb6 wc7 wh2") {
        play("b6-d8")
        assertEquals('R', piece("d8"))
        assertTrue(state.crowned)
    }

    @Test fun `crowning ends the turn even if the new king could jump`() = both("rb6 wc7 we7 wh2") {
        play("b6-d8")
        assertEquals(other, state.turn)
        assertNull(state.jumping)
        assertEquals('w', piece("e7"))
        assertTrue(!allows("d8-f6"))
        play("h2-g1")
        assertEquals(moves("d8-f6"), legal())
    }

    @Test fun `crowning at the end of a multiple jump`() = both("ra4 wb5 wb7 wd7 wh2") {
        play("a4-c6")
        assertEquals(moves("c6-a8", "c6-e8"), legal())
        play("c6-e8")
        assertEquals('R', piece("e8"))
        assertEquals(other, state.turn)
    }

    @Test fun `a king passing the far row carries on jumping`() = both("Rb6 wc7 we7 wh2") {
        play("b6-d8")
        assertTrue(!state.crowned)
        assertEquals(mover, state.turn)
        assertEquals(moves("d8-f6"), legal())
    }

    @Test fun `a king stays a king back on its own side`() = both("Rb2 wh8") {
        play("b2-a1")
        assertEquals('R', piece("a1"))
        assertTrue(!state.crowned)
    }

    // The edges of the board

    @Test fun `steps do not wrap round the sides`() {
        both("ra3 wd8") {
            assertEquals(moves("a3-b4"), legal())
            assertTrue(!allows("a3-h5"))
        }
        both("rh4 wd8") {
            assertEquals(moves("h4-g5"), legal())
            assertTrue(!allows("h4-a4"))
        }
        both("Ra5 wd8") { assertEquals(moves("a5-b4", "a5-b6"), legal()) }
        both("Rh4 wd8") { assertEquals(moves("h4-g3", "h4-g5"), legal()) }
    }

    @Test fun `steps do not leave the top or bottom`() {
        both("Rb8 wh2") { assertEquals(moves("b8-a7", "b8-c7"), legal()) }
        both("Re1 wh8") { assertEquals(moves("e1-d2", "e1-f2"), legal()) }
    }

    @Test fun `jumps do not wrap round the sides or leave the board`() {
        both("rg3 wh4 wd8") {
            assertEquals(moves("g3-f4"), legal())
            assertTrue(!allows("g3-a4"))
        }
        both("rb3 wa4 wd8") {
            assertEquals(moves("b3-c4"), legal())
            assertTrue(!allows("b3-h6"))
        }
        both("Rc7 wd8 wh2") { assertEquals(moves("c7-b8", "c7-b6", "c7-d6"), legal()) }
        both("Rc2 wd1 wh8") { assertEquals(moves("c2-b1", "c2-b3", "c2-d3"), legal()) }
    }

    // Winning

    @Test fun `taking the last piece wins`() = both("rc3 wd4") {
        play("c3-e5")
        assertEquals(Outcome.Win(mover), state.outcome)
        assertEquals(0, state.count(other))
        assertNothingPlays(state)
    }

    @Test fun `a player whose pieces are all blocked loses`() = both("rb6 rc5 rg1 wa7") {
        play("g1-h2")
        assertEquals(Outcome.Win(mover), state.outcome)
        assertEquals(1, state.count(other))
        assertNothingPlays(state)
    }

    @Test fun `a player who can only jump is not blocked`() = both("rb6 rg1 wa7") {
        play("g1-h2")
        assertEquals(Outcome.InProgress, state.outcome)
        assertEquals(moves("a7-c5"), legal())
    }

    @Test fun `a blocked player loses even as a draw falls due`() = both("rb6 rc5 Rg1 wa7", quiet = 79) {
        play("g1-h2")
        assertEquals(Outcome.Win(mover), state.outcome)
        assertNull(state.drawReason)
    }

    @Test fun `a player with no move at the start of a turn has lost`() = both("rb6 rc5 wa7", turn = 'w') {
        assertEquals(Outcome.Win(mover), state.outcome)
        assertNothingPlays(state)
    }

    // Repetition

    @Test fun `the third time a position comes up is a draw`() = both("Ra1 Wh8") {
        val cycle = arrayOf("a1-b2", "h8-g7", "b2-a1", "g7-h8")
        play(*cycle)
        assertEquals("second time", Outcome.InProgress, state.outcome)
        play(*cycle.copyOf(3).requireNoNulls())
        assertEquals(Outcome.InProgress, state.outcome)
        play("g7-h8")
        assertEquals(Outcome.Draw, state.outcome)
        assertEquals(DrawReason.REPETITION, state.drawReason)
        assertNothingPlays(state)
    }

    @Test fun `it is the same position whichever of two like pieces is where`() = both("Rc1 Re1 Wh8") {
        // The two red kings change places, and on the second round change back.
        val red = listOf("c1-b2", "e1-d2", "d2-c1", "b2-c3", "c3-d2", "d2-e1")
        val round = red.flatMapIndexed { i, text -> listOf(text, if (i % 2 == 0) "h8-g7" else "g7-h8") }
        for (text in round) play(text)
        assertEquals(Outcome.InProgress, state.outcome)
        for (text in round.dropLast(1)) play(text)
        assertEquals(Outcome.InProgress, state.outcome)
        play(round.last())
        assertEquals(DrawReason.REPETITION, state.drawReason)
    }

    // In a real game only kings stepping can repeat, and each step changes the color of rows the
    // pieces stand on in total, so the same board always has the same player to move. What can be
    // tested is that the thing compared tells the two apart.
    @Test fun `a position is only the same with the same player to move and the same kinds of piece`() {
        val position = position("Ra1 Wh8")
        assertEquals(position.positionKey, position("Ra1 Wh8").positionKey)
        assertNotEquals(position.positionKey, position("Ra1 Wh8", turn = 'w').positionKey)
        assertNotEquals(position.positionKey, position("ra1 Wh8").positionKey)
        assertNotEquals(position.positionKey, position("Wa1 Rh8").positionKey)
    }

    // Forty moves each

    @Test fun `the eightieth turn without progress is a draw`() = both("Ra1 Wh8", quiet = 78) {
        play("a1-b2")
        assertEquals("79 turns", Outcome.InProgress, state.outcome)
        play("h8-g7")
        assertEquals(Outcome.Draw, state.outcome)
        assertEquals(DrawReason.FORTY_MOVES, state.drawReason)
        assertNothingPlays(state)
    }

    @Test fun `a man's move starts the count again`() = both("ra3 Wh8", quiet = 79) {
        play("a3-b4")
        assertEquals(Outcome.InProgress, state.outcome)
        assertEquals(0, state.quietTurns)
    }

    @Test fun `crowning starts the count again`() = both("rc7 Wh2", quiet = 79) {
        play("c7-b8")
        assertEquals(Outcome.InProgress, state.outcome)
        assertEquals(0, state.quietTurns)
    }

    @Test fun `a capture by a king starts the count again`() = both("Rc3 Wd4 Wh8", quiet = 79) {
        play("c3-e5")
        assertEquals(Outcome.InProgress, state.outcome)
        assertEquals(0, state.quietTurns)
    }

    @Test fun `a multiple jump is one turn and starts the count again`() = both("Rc3 wd4 wf6 Wa7", quiet = 79) {
        play("c3-e5")
        assertEquals(Outcome.InProgress, state.outcome)
        assertEquals("a jump is not yet a turn", 79, state.quietTurns)
        play("e5-g7")
        assertEquals(Outcome.InProgress, state.outcome)
        assertEquals(0, state.quietTurns)
    }

    @Test fun `eighty turns of kings wandering end in a draw, not seventy nine`() {
        var state = position("Ra1 Rc1 Wf8 Wh8")
        val random = Random(3)
        val seen = mutableSetOf(state.positionKey)
        var turns = 0
        while (!state.isOver) {
            // Never repeat a position and never offer a jump.
            state = state.legalMoves.shuffled(random).firstNotNullOf { move ->
                state.play(move)!!.takeIf { next ->
                    next.positionKey !in seen && (next.isOver || next.legalMoves.none(::isJump))
                }
            }
            seen += state.positionKey
            turns++
            assertEquals(turns, state.quietTurns)
        }
        assertEquals(80, turns)
        assertEquals(DrawReason.FORTY_MOVES, state.drawReason)
    }

    // Moves as numbers

    @Test fun `numbers that are not moves are refused`() {
        val state = CheckersState(ONE)
        for (move in listOf(Int.MIN_VALUE, -4096, -65, -1, 0, 4095, 4096, 4096 + move("c3-d4"), Int.MAX_VALUE)) {
            assertNull("$move", state.play(move))
        }
        assertEquals(7, (-5000..10_000).count { state.play(it) != null })
        assertNull(state[-1])
        assertNull(state[64])
    }

    @Test fun `play leaves the position it was called on alone`() {
        val state = position("rc3 wd4 wh8")
        state.play(move("c3-e5"))
        assertEquals(1, state.legalMoves.size)
        assertNotNull(state[square("d4")])
        assertNull(state[square("e5")])
        assertEquals(ONE, state.turn)
    }

    @Test fun `a piece keeps its id as it moves, jumps and is crowned`() {
        val start = position("rb6 wc7 wh2")
        val id = start[square("b6")]!!.id
        val jumped = start[square("c7")]!!
        val next = start.play(move("b6-d8"))!!
        assertEquals(id, next[square("d8")]!!.id)
        assertEquals(Captured(jumped, square("c7")), next.captured)
        assertEquals(move("b6-d8"), next.last)
    }

    private fun assertNothingPlays(state: CheckersState) {
        assertEquals(emptyList<Int>(), state.legalMoves)
        for (move in -1..4096) assertNull(state.play(move))
    }
}

/** Whole games: published move counts, and many played against a second implementation. */
class CheckersPlayoutTest {
    // A broken rule can make a turn or a game go on for ever; fail instead of hanging.
    @get:Rule val timeout: Timeout = Timeout.seconds(60)

    /** Sequences of whole turns: the jumps of a multiple jump count as one. */
    private fun perft(state: CheckersState, depth: Int): Long = state.legalMoves.sumOf { move ->
        val next = state.play(move)!!
        when {
            next.jumping != null -> perft(next, depth)
            depth == 1 -> 1L
            else -> perft(next, depth - 1)
        }
    }

    // Depth 9 is what fits comfortably in the time for one test class. Figures from
    // https://aartbik.com/strategy.php
    @Test fun `turn sequence counts match the published perft values`() {
        val counts = (1..9).map { perft(CheckersState(ONE), it) }
        assertEquals(listOf(7L, 49L, 302L, 1469L, 7361L, 36768L, 179740L, 845931L, 3963680L), counts)
    }

    @Test fun `games from the start agree with the referee`() {
        val reached = Reached()
        val random = Random(1)
        repeat(1_200) { playOut(START, redToMove = true, quiet = 0, Player.entries[it % 2], random, reached) }
        reached.atLeast(
            "double jump" to 500, "triple jump" to 40, "crowned" to 1000, "crowned with a jump waiting" to 20,
            "king jumps backward" to 500, "choice of jumps" to 500, "blocked" to 5, "no pieces" to 200,
            "red wins" to 200, "white wins" to 200,
        )
    }

    @Test fun `endgames that drag on agree with the referee on both draws`() {
        val reached = Reached()
        val random = Random(2)
        val endgames = listOf("Ra1 Wh8", "Ra1 Rc1 Wf8 Wh8", "Ra1 Rc1 Re1 Wd8 Wf8", "Ra1 ra3 Wh8 wh6", "Ra1 Rc1 Re1 Wh8",
            "Ra1 Wd8 Wf8 Wh8",)
        repeat(1_500) { game ->
            val pieces = endgames[game % endgames.size]
            val quiet = if (game % 3 == 0) 60 + random.nextInt(20) else 0
            playOut(rows(pieces), game % 2 == 0, quiet, Player.entries[game / 4 % 2], random, reached, dawdle = true)
        }
        reached.atLeast("repetition" to 200, "forty moves" to 100, "red wins" to 8, "white wins" to 8)
    }

    @Test fun `long jump chains and men about to be crowned agree with the referee`() {
        val reached = Reached()
        val random = Random(3)
        val setUps = listOf(
            "Ra1 wb2 wd4 wf6 wd2 wf4 wb4 wd6", // a king in a thicket
            "ra1 ra3 wb2 wd4 wf6 wb4 wd6 wg7", // men with long ways forward
            "ra6 rc6 re6 rg6 wb3 wd3 wf3 wh3", // everyone about to be crowned
            "Rd4 rb2 wc5 we5 wc3 we3 wg7 wa7",
            "Rc1 wd2 wf4 wf6 wd6 wb6 wb4 wd4", // rings to jump round
            "Wd8 rc7 re5 re3 rc5 rg5 rc3 wa7", // and the same for white
            "rb6 wc7 we7 wg7 rb2 rd2 rf2 wg3", // crowned with another jump in sight
        )
        repeat(2_400) { game ->
            val pieces = setUps[game % setUps.size]
            playOut(rows(pieces), game % 2 == 0, 0, Player.entries[game / 4 % 2], random, reached)
        }
        reached.atLeast(
            "double jump" to 300, "triple jump" to 100, "four or more jumps" to 30, "crowned" to 500,
            "crowned with a jump waiting" to 30, "king jumps backward" to 300,
        )
    }

    @Test fun `games from scattered positions agree with the referee`() {
        val reached = Reached()
        val random = Random(4)
        repeat(3_000) { game ->
            playOut(scatter(random), game % 2 == 0, 0, Player.entries[game / 2 % 2], random, reached)
        }
        reached.atLeast(
            "double jump" to 100, "triple jump" to 5, "crowned" to 500, "blocked" to 10, "choice of jumps" to 300,
            "lost before moving" to 5,
        )
    }

    @Test fun `turning or flipping the board and swapping colors gives the mirrored moves`() {
        val random = Random(5)
        var checked = 0
        var jumps = 0
        repeat(300) { game ->
            var state = CheckersState.at(ONE, if (game % 2 == 0) ONE else TWO, *scatter(random))
            while (!state.isOver) {
                if (state.jumping == null) {
                    val key = state.positionKey
                    // Half way round keeps to the dark squares; top to bottom does not, but the
                    // rules only care about diagonals.
                    for (mirror in listOf<(Int) -> Int>({ 63 - it }, { (7 - it / 8) * 8 + it % 8 })) {
                        val cells = CharArray(64)
                        for (square in 0 until 64) {
                            val piece = key[mirror(square)]
                            cells[square] = if (piece.isUpperCase()) swap(piece).uppercaseChar() else swap(piece)
                        }
                        val turn = if (state.turn == ONE) TWO else ONE
                        val mirrored = CheckersState.at(ONE, turn, *Array(8) { String(cells, it * 8, 8) })
                        assertEquals(
                            state.legalMoves.map { mirror(it / 64) * 64 + mirror(it % 64) }.toSet(),
                            mirrored.legalMoves.toSet(),
                        )
                        checked++
                        if (state.legalMoves.any(::isJump)) jumps++
                    }
                }
                state = state.play(state.legalMoves.random(random))!!
            }
        }
        assertTrue("$checked $jumps", checked > 5_000 && jumps > 1_000)
    }

    @Test fun `replaying saved moves gives the same positions, and undo the earlier one`() {
        fun picture(state: CheckersState) = listOf(
            (0 until 64).map { state[it] }, state.turn, state.jumping, state.quietTurns, state.outcome,
            state.drawReason, state.legalMoves, state.last, state.captured, state.crowned, state.positionKey,
        )
        val random = Random(6)
        var midJumpUndos = 0
        repeat(100) { game ->
            val start = CheckersState(Player.entries[game % 2])
            val moves = mutableListOf<Int>()
            val pictures = mutableListOf(picture(start))
            var state = start
            while (!state.isOver) {
                val move = state.legalMoves.random(random)
                moves += move
                state = state.play(move)!!
                pictures += picture(state)
            }
            var replay = CheckersState(start.first)
            moves.forEachIndexed { i, move ->
                replay = replay.play(move)!!
                assertEquals(pictures[i + 1], picture(replay))
            }
            // Undo is a replay of one move fewer.
            val at = random.nextInt(moves.size)
            val earlier = moves.take(at).fold(CheckersState(start.first)) { s, move -> s.play(move)!! }
            assertEquals(pictures[at], picture(earlier))
            if (earlier.jumping != null) midJumpUndos++
        }
        assertTrue(midJumpUndos > 0)
    }

    private fun swap(piece: Char) = when (piece.lowercaseChar()) {
        'r' -> 'w'
        'w' -> 'r'
        else -> piece
    }

    private fun rows(pieces: String): Array<String> {
        val cells = CharArray(64) { '.' }
        for (piece in pieces.split(" ")) cells[(8 - (piece[2] - '0')) * 8 + (piece[1] - 'a')] = piece[0]
        return Array(8) { String(cells, it * 8, 8) }
    }

    /** Up to eight pieces a side anywhere on the dark squares, men never on their far row. */
    private fun scatter(random: Random): Array<String> {
        val cells = CharArray(64) { '.' }
        val dark = (0 until 64).filter { (it / 8 + it % 8) % 2 == 1 }.shuffled(random)
        val red = 1 + random.nextInt(8)
        val white = 1 + random.nextInt(8)
        dark.take(red + white).forEachIndexed { i, square ->
            val isRed = i < red
            val king = square / 8 == (if (isRed) 0 else 7) || random.nextInt(4) == 0
            val letter = if (isRed) 'r' else 'w'
            cells[square] = if (king) letter.uppercaseChar() else letter
        }
        return Array(8) { String(cells, it * 8, 8) }
    }

    private class Reached {
        private val counts = mutableMapOf<String, Int>()
        fun add(case: String) {
            counts.merge(case, 1, Int::plus)
        }

        fun atLeast(vararg wanted: Pair<String, Int>) {
            for ((case, times) in wanted) {
                assertTrue("$case: ${counts[case] ?: 0} of $times in $counts", (counts[case] ?: 0) >= times)
            }
        }
    }

    /**
     * Plays one game to its end, comparing everything with the [Referee] at every step. With
     * [dawdle], players tend to take their last move back, which draws games out and repeats them.
     */
    private fun playOut(
        rows: Array<out String>, redToMove: Boolean, quiet: Int, first: Player, random: Random, reached: Reached,
        dawdle: Boolean = false,
    ) {
        fun player(red: Boolean) = if (red) first else first.other
        var state = CheckersState.at(first, player(redToMove), *rows, quietTurns = quiet)
        val referee = Referee(rows, redToMove, quiet)
        val previous = arrayOf<Int?>(null, null)
        var hops = 0
        var plies = 0
        // Only a habit of going back and forth gets eighty quiet turns without repeating.
        val habit = if (dawdle) random.nextInt(40, 100) else 0
        while (true) {
            assertTrue("the game goes on for ever", plies < 3_000)
            val verdict = referee.verdict()
            val legal = if (verdict == null) referee.legal() else emptySet()
            assertEquals(legal, state.legalMoves.toSet())
            assertEquals(legal.size, state.legalMoves.size)
            assertEquals(
                when (verdict) {
                    null -> Outcome.InProgress
                    "red" -> Outcome.Win(first)
                    "white" -> Outcome.Win(first.other)
                    else -> Outcome.Draw
                },
                state.outcome,
            )
            assertEquals(DrawReason.entries.find { it.name == verdict }, state.drawReason)
            assertEquals(referee.locked, state.jumping)
            for (square in 0 until 64) {
                val piece = state[square]
                val shown = when {
                    piece == null -> '.'
                    piece.player == first -> if (piece.king) 'R' else 'r'
                    else -> if (piece.king) 'W' else 'w'
                }
                assertEquals(referee.at(square), shown)
            }
            if (verdict == null) assertEquals(player(referee.redToMove), state.turn)
            if (plies % 23 == 0 || verdict != null) {
                for (move in -2..4097) {
                    if ((state.play(move) != null) != (move in legal)) throw AssertionError("move $move")
                }
            }

            if (verdict != null) {
                when (verdict) {
                    "REPETITION" -> reached.add("repetition")
                    "FORTY_MOVES" -> reached.add("forty moves")
                    else -> {
                        reached.add("$verdict wins")
                        val loser = player(verdict != "red")
                        reached.add(if (state.count(loser) == 0) "no pieces" else "blocked")
                        if (plies == 0) reached.add("lost before moving")
                    }
                }
                return
            }

            val jumps = legal.filter { abs(it % 64 / 8 - it / 64 / 8) == 2 }
            if (jumps.map { it / 64 }.distinct().size > 1) reached.add("choice of jumps")
            val side = if (referee.redToMove) 0 else 1
            val back = previous[side]?.let { it % 64 * 64 + it / 64 }
            val move = if (back != null && back in legal && random.nextInt(100) < habit) {
                back
            } else {
                legal.random(random)
            }
            val red = referee.redToMove
            val before = referee.at(move / 64)
            val isJump = move in jumps
            referee.play(move)
            state = state.play(move)!!
            previous[side] = move
            plies++

            if (isJump) {
                hops++
                if (before.isUpperCase() && (move % 64 > move / 64) == red) reached.add("king jumps backward")
            }
            if (before.isLowerCase() && referee.at(move % 64).isUpperCase()) {
                reached.add("crowned")
                assertEquals(!red, referee.redToMove)
                if (isJump && referee.couldJump(move % 64)) reached.add("crowned with a jump waiting")
            }
            if (referee.locked == null) {
                if (hops == 2) reached.add("double jump")
                if (hops == 3) reached.add("triple jump")
                if (hops >= 4) reached.add("four or more jumps")
                hops = 0
            }
        }
    }

    /**
     * The rules again, sharing nothing with the real ones: a bit set for each kind of piece, all
     * moves found at once by shifting the sets, every position of the game kept for repetitions, and
     * a log of which turns made no progress.
     */
    private class Referee(rows: Array<out String>, var redToMove: Boolean, quiet: Int) {
        private val sets = LongArray(4) // red men, red kings, white men, white kings
        private val quietLog = MutableList(quiet) { true }
        private val seen = mutableListOf<List<Long>>()

        /** The square of the piece part way through a multiple jump. */
        var locked: Int? = null
            private set

        init {
            rows.joinToString("").forEachIndexed { square, char ->
                val kind = "rRwW".indexOf(char)
                if (kind >= 0) sets[kind] = sets[kind] or (1L shl square)
            }
            record()
        }

        private fun record() {
            seen += sets.toList() + if (redToMove) 1L else 0L
        }

        fun at(square: Int): Char {
            val kind = sets.indexOfFirst { it ushr square and 1L == 1L }
            return if (kind < 0) '.' else "rRwW"[kind]
        }

        private class Way(val by: Int, val up: Boolean, val landsOn: Long) {
            fun shift(set: Long) = (if (by > 0) set shl by else set ushr -by) and landsOn
        }

        private fun pieces(red: Boolean) = if (red) sets[0] or sets[1] else sets[2] or sets[3]

        private fun moves(jumping: Boolean, only: Long): Set<Int> {
            val empty = (pieces(true) or pieces(false)).inv()
            val kings = sets[if (redToMove) 1 else 3]
            val found = mutableSetOf<Int>()
            for (way in WAYS) {
                val movers = only and if (way.up == redToMove) pieces(redToMove) else kings
                val targets = if (jumping) {
                    way.shift(way.shift(movers) and pieces(!redToMove)) and empty
                } else {
                    way.shift(movers) and empty
                }
                val distance = if (jumping) 2 * way.by else way.by
                for (to in 0 until 64) if (targets ushr to and 1L == 1L) found += (to - distance) * 64 + to
            }
            return found
        }

        fun legal(): Set<Int> {
            val only = locked?.let { 1L shl it } ?: -1L
            return moves(true, only).ifEmpty { if (locked == null) moves(false, only) else emptySet() }
        }

        /** Whether the piece on [square] could jump if it were its color's turn now. */
        fun couldJump(square: Int): Boolean {
            val turn = redToMove
            redToMove = at(square).lowercaseChar() == 'r'
            val could = moves(true, 1L shl square).isNotEmpty()
            redToMove = turn
            return could
        }

        /** Who has won or why it is drawn, or null while the game is on. */
        fun verdict(): String? = when {
            locked != null -> null
            legal().isEmpty() -> if (redToMove) "white" else "red"
            seen.count { it == seen.last() } >= 3 -> "REPETITION"
            quietLog.size >= 80 && quietLog.takeLast(80).all { it } -> "FORTY_MOVES"
            else -> null
        }

        fun play(move: Int) {
            val from = move / 64
            val to = move % 64
            var kind = sets.indexOfFirst { it ushr from and 1L == 1L }
            val wasKing = kind % 2 == 1
            val jump = abs(from - to) == 14 || abs(from - to) == 18
            sets[kind] = sets[kind] and (1L shl from).inv()
            if (jump) {
                val over = (1L shl (from + to) / 2).inv()
                for (i in 0 until 4) sets[i] = sets[i] and over
            }
            val crown = !wasKing && to / 8 == if (redToMove) 0 else 7
            if (crown) kind++
            sets[kind] = sets[kind] or (1L shl to)
            if (jump && !crown && moves(true, 1L shl to).isNotEmpty()) {
                locked = to
                return
            }
            locked = null
            quietLog += wasKing && !jump
            redToMove = !redToMove
            record()
        }

        private companion object {
            const val NOT_A = -0x0101010101010102L // every column but the leftmost
            const val NOT_H = 0x7F7F7F7F7F7F7F7FL // every column but the rightmost
            val WAYS = listOf(
                Way(-9, true, NOT_H), Way(-7, true, NOT_A), Way(7, false, NOT_H), Way(9, false, NOT_A),
            )
        }
    }

    private companion object {
        val START = arrayOf(
            ".w.w.w.w", "w.w.w.w.", ".w.w.w.w", "........", "........", "r.r.r.r.", ".r.r.r.r", "r.r.r.r.",
        )
    }
}
