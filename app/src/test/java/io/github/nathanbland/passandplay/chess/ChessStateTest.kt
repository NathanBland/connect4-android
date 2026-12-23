package io.github.nathanbland.passandplay.chess

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Player.ONE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A position and the square names in it. Every test run through [both] happens twice: as written,
 * and mirrored top to bottom with the colors swapped.
 */
private class Board(val state: ChessState, private val flipped: Boolean) {
    fun at(name: String) = square(name) xor if (flipped) 56 else 0

    fun number(text: String) = move(text).let { chessMove(it.from xor flip, it.to xor flip, it.promotion) }

    private val flip get() = if (flipped) 56 else 0

    /** The color that is White as the test is written. */
    val us get() = !flipped

    fun can(vararg moves: String) = moves.forEach {
        assertNotNull("$it should be legal (mirrored: $flipped)", state.play(number(it)))
    }

    fun cannot(vararg moves: String) = moves.forEach {
        assertNull("$it should be illegal (mirrored: $flipped)", state.play(number(it)))
    }

    /** Exactly these places can be moved to from [from]. */
    fun targets(from: String, vararg to: String) = assertEquals(
        "from $from (mirrored: $flipped)",
        to.map(::at).toSet(),
        state.legalMoves.filter { it.from == at(from) }.map { it.to }.toSet(),
    )

    fun play(vararg moves: String): Board = Board(
        moves.fold(state) { now, text -> requireNotNull(now.play(number(text))) { "$text (mirrored: $flipped)" } },
        flipped,
    )

    fun piece(name: String): Kind? = state[at(name)]?.kind

    fun ends(end: End?) = assertEquals("mirrored: $flipped", end, state.end)
}

private fun both(fen: String, test: Board.() -> Unit) {
    Board(fen(fen), false).test()
    Board(fen(mirrorFen(fen)), true).test()
}

private const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
private const val CASTLES = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"

class ChessStateTest {
    private fun play(vararg moves: String, first: Player = ONE) = moves.fold(ChessState(first)) { state, text ->
        requireNotNull(state.play(move(text))) { "illegal move $text" }
    }

    // Setting up and encoding

    @Test fun `the start position, with White as whoever moves first`() {
        for (first in Player.entries) {
            val state = ChessState(first)
            assertEquals(first, state.turn)
            assertEquals(first.other, state.play(move("e2e4"))!!.turn)
            assertEquals(fen(START, first).pieces, state.pieces)
            assertEquals(fen(START, first).legalMoves, state.legalMoves)
            assertEquals(Piece(Kind.KING, true), state[square("e1")])
            assertEquals(Piece(Kind.QUEEN, false), state[square("d8")])
            assertEquals(Outcome.InProgress, state.outcome)
            assertNull(state.end)
            assertNull(state.lastMove)
            assertFalse(state.inCheck)
        }
        assertEquals(20, ChessState(ONE).legalMoves.size)
    }

    @Test fun `a move is from plus 64 times to plus 4096 times promotion`() {
        assertEquals(52 + 64 * 36, move("e2e4"))
        assertEquals(8 + 64 * 0 + 4096 * 1, move("a7a8q"))
        assertEquals(4096 * 2, move("a7a8r") - move("a7a8"))
        assertEquals(4096 * 3, move("a7a8b") - move("a7a8"))
        assertEquals(4096 * 4, move("a7a8n") - move("a7a8"))
        assertEquals(63, square("h1"))
        assertEquals(0, square("a8"))
    }

    @Test fun `numbers that are not moves are refused`() {
        val state = ChessState(ONE)
        val e4 = move("e2e4")
        for (bad in listOf(-1, -e4, 4096, e4 + 4096, e4 + 5 * 4096, e4 + 8 * 4096, 20480, Int.MIN_VALUE, Int.MAX_VALUE)) {
            assertNull("$bad", state.play(bad))
        }
        assertNull(state[-1])
        assertNull(state[64])
    }

    @Test fun `a move changes only a copy`() {
        val state = ChessState(ONE)
        val next = state.play(move("g1f3"))!!
        assertEquals(Kind.KNIGHT, state[square("g1")]?.kind)
        assertNull(next[square("g1")])
        assertEquals(move("g1f3"), next.lastMove)
    }

    // How the pieces move

    @Test fun `a pawn steps forward one square, or two from its own start`() = both("4k3/8/8/8/8/3P4/4P3/4K3 w - - 0 1") {
        targets("e2", "e3", "e4")
        targets("d3", "d4")
        cannot("d3d5", "d3d2", "d3c3", "d3c4", "d3e4", "e2e5")
    }

    @Test fun `a pawn is blocked by any piece ahead and cannot jump it`() {
        both("4k3/8/8/8/8/4n3/4P3/4K3 w - - 0 1") { targets("e2") }
        both("4k3/8/8/8/4n3/8/4P3/4K3 w - - 0 1") { targets("e2", "e3") }
        both("4k3/8/8/8/8/4B3/4P3/4K3 w - - 0 1") { targets("e2") }
    }

    @Test fun `a pawn captures one square diagonally forward only`() {
        both("4k3/8/8/8/3n1n2/4P3/8/4K3 w - - 0 1") { targets("e3", "e4", "d4", "f4") }
        both("4k3/8/8/8/4n3/4P3/3n1n2/K7 w - - 0 1") { targets("e3") }
        both("4k3/8/8/8/3B1B2/4P3/8/4K3 w - - 0 1") { targets("e3", "e4") }
        // Not around the edge of the board.
        both("4k3/8/8/7n/P7/8/8/4K3 w - - 0 1") { targets("a4", "a5") }
    }

    @Test fun `a knight jumps in an L shape`() {
        both("4k3/8/8/8/3N4/8/7P/4K3 w - - 0 1") {
            targets("d4", "c6", "e6", "b5", "f5", "b3", "f3", "c2", "e2")
        }
        // Over pieces in the way.
        both("4k3/8/8/8/8/8/PPP5/NP2K3 w - - 0 1") { targets("a1", "b3") }
        both("4k3/8/8/8/7N/8/P7/4K3 w - - 0 1") { targets("h4", "g6", "f5", "f3", "g2") }
    }

    @Test fun `a bishop slides diagonally and stops at pieces`() = both("4k3/8/1p6/8/3B4/8/5P2/4K3 w - - 0 1") {
        targets("d4", "c5", "b6", "e5", "f6", "g7", "h8", "c3", "b2", "a1", "e3")
    }

    @Test fun `a rook slides in straight lines and stops at pieces`() = both("4k3/8/3p4/8/1P1R4/8/8/4K3 w - - 0 1") {
        targets("d4", "d5", "d6", "c4", "e4", "f4", "g4", "h4", "d3", "d2", "d1")
    }

    @Test fun `a queen slides like a rook and a bishop`() = both("7k/8/8/8/8/8/PP6/Q3K3 w - - 0 1") {
        targets("a1", "b1", "c1", "d1")
        cannot("a1a3", "a1c3")
    }

    @Test fun `a king moves one square in any direction`() = both("7k/8/8/8/3K4/8/P7/8 w - - 0 1") {
        targets("d4", "c5", "d5", "e5", "c4", "e4", "c3", "d3", "e3")
    }

    @Test fun `no piece captures one of its own side`() = both(START) {
        cannot("a1a2", "a1b1", "e1d1", "e1e2", "g1e2", "c1d2", "d1d2")
    }

    // Check

    @Test fun `a king cannot move to an attacked square`() {
        both("4k3/8/8/8/8/8/r7/4K3 w - - 0 1") { targets("e1", "d1", "f1") }
        // Attacked by a pawn: diagonally, not straight ahead.
        both("4k3/8/8/8/8/3p4/8/3K4 w - - 0 1") { targets("d1", "d2", "c1", "e1") }
        both("4k3/8/8/8/8/5n2/8/4K3 w - - 0 1") { cannot("e1d2") }
        // A piece that is itself pinned still guards squares.
        both("4k3/4r3/8/3K4/8/8/8/4R3 w - - 0 1") { cannot("d5e6")
            can("d5c6") }
    }

    @Test fun `the two kings never stand next to each other`() = both("8/8/8/3k4/8/3K4/P7/8 w - - 0 1") {
        cannot("d3c4", "d3d4", "d3e4")
        can("d3c3", "d3e3", "d3d2")
    }

    @Test fun `a protected piece cannot be taken by the king`() {
        both("4k3/8/8/8/8/2b5/3q4/4K3 w - - 0 1") { cannot("e1d2") }
        both("4k3/8/8/8/8/8/3q4/4K3 w - - 0 1") { can("e1d2") }
    }

    @Test fun `a pinned piece may only move along the pin`() {
        both("4r2k/8/8/8/8/8/4R3/4K3 w - - 0 1") {
            targets("e2", "e3", "e4", "e5", "e6", "e7", "e8")
        }
        both("4r2k/8/8/8/8/8/4N3/4K3 w - - 0 1") { targets("e2") }
        both("7k/8/8/8/1b6/8/3B3P/4K3 w - - 0 1") { targets("d2", "c3", "b4") }
        // Nothing is pinned when a second piece is in the way.
        both("4r2k/8/8/4p3/8/8/4N3/4K3 w - - 0 1") { can("e2c3") }
    }

    @Test fun `check must be answered by moving, blocking or capturing`() = both("4r2k/8/8/8/8/8/3B1PPP/R5K1 w - - 0 1") {
        assertFalse(state.inCheck)
        val checked = play("a1a2", "e8e1")
        assertTrue(checked.state.inCheck)
        checked.can("d2e1")
        checked.cannot("a2a3", "g2g3", "d2c3", "g1h1", "g1f1")
    }

    @Test fun `a check can be blocked`() = both("4r2k/8/8/8/8/3B4/5PPP/6K1 b - - 0 1") {
        val checked = play("e8e1")
        checked.targets("d3", "f1")
        checked.targets("g1")
        checked.ends(null)
    }

    @Test fun `in double check only the king can move`() = both("4r2k/8/8/8/8/3n4/3Q4/R3K3 w - - 0 1") {
        assertTrue(state.inCheck)
        assertTrue(state.legalMoves.all { it.from == at("e1") })
        cannot("d2d3", "d2e2", "a1a8")
        can("e1d1")
    }

    @Test fun `a move may not uncover an attack on your own king`() = both("4k3/8/8/8/8/8/8/r2NK3 w - - 0 1") {
        targets("d1")
    }

    // Castling

    @Test fun `castling moves the king two squares and brings the rook over`() = both(CASTLES) {
        can("e1g1", "e1c1")
        cannot("e1b1", "e1h1", "e1a1")
        val short = play("e1g1")
        assertEquals(Kind.KING, short.piece("g1"))
        assertEquals(Kind.ROOK, short.piece("f1"))
        assertNull(short.piece("h1"))
        assertNull(short.piece("e1"))
        val long = play("e1c1")
        assertEquals(Kind.KING, long.piece("c1"))
        assertEquals(Kind.ROOK, long.piece("d1"))
        assertNull(long.piece("a1"))
        assertNull(long.piece("b1"))
        // The other side can castle too, both ways, unless a rook now guards the way.
        short.can("e8c8")
        short.cannot("e8g8")
        long.can("e8g8")
        long.cannot("e8c8")
    }

    @Test fun `castling keeps the rook's identity`() = both(CASTLES) {
        val rook = state.pieces.single { it.square == at("h1") }.id
        assertEquals(rook, play("e1g1").state.pieces.single { it.square == at("f1") }.id)
    }

    @Test fun `no castling without the right to`() {
        both("r3k2r/8/8/8/8/8/8/R3K2R w - - 0 1") { cannot("e1g1", "e1c1") }
        both("r3k2r/8/8/8/8/8/8/R3K2R w Qkq - 0 1") {
            cannot("e1g1")
            can("e1c1")
        }
        both("r3k2r/8/8/8/8/8/8/R3K2R w Kkq - 0 1") {
            cannot("e1c1")
            can("e1g1")
        }
        // No right can conjure a missing rook.
        both("r3k2r/8/8/8/8/8/8/4K3 w KQkq - 0 1") { cannot("e1g1", "e1c1") }
    }

    @Test fun `a king that has moved and come back cannot castle`() = both(CASTLES) {
        val back = play("e1e2", "a8a7", "e2e1", "a7a8")
        back.cannot("e1g1", "e1c1")
        back.play("a1b1").can("e8g8")
    }

    @Test fun `a rook that has moved and come back cannot castle, the other can`() {
        both(CASTLES) {
            val back = play("h1h2", "e8d8", "h2h1", "d8e8")
            back.cannot("e1g1")
            back.can("e1c1")
        }
        both(CASTLES) {
            val back = play("a1a2", "e8d8", "a2a1", "d8e8")
            back.cannot("e1c1")
            back.can("e1g1")
        }
    }

    @Test fun `a rook captured on its corner and replaced does not count`() = both("4k3/8/8/8/6b1/8/8/R3K2R b KQ - 0 1") {
        val taken = play("g4f3", "a1a2", "f3h1", "a2a1", "h1f3", "a1a2", "e8d8")
        val replaced = taken.play("a2h2", "d8e8", "h2h1", "e8d8")
        assertEquals(Kind.ROOK, replaced.piece("h1"))
        replaced.cannot("e1g1")
    }

    @Test fun `no castling through or past pieces of either side`() {
        for (square in listOf("f1", "g1")) {
            for (piece in listOf("N", "n")) {
                val rank = if (square == "f1") "R3K${piece}1R" else "R3K1${piece}R"
                both("4k3/8/8/8/8/8/8/$rank w KQ - 0 1") {
                    cannot("e1g1")
                    can("e1c1")
                }
            }
        }
        for (rank in listOf("RN2K2R", "R1N1K2R", "R2NK2R", "Rn2K2R", "R1n1K2R", "R2nK2R")) {
            both("4k3/8/8/8/8/8/8/$rank w KQ - 0 1") {
                cannot("e1c1")
                can("e1g1")
            }
        }
    }

    @Test fun `no castling out of check`() = both("4r2k/8/8/8/8/8/8/R3K2R w KQ - 0 1") {
        assertTrue(state.inCheck)
        cannot("e1g1", "e1c1")
    }

    @Test fun `no castling through an attacked square`() {
        both("5r1k/8/8/8/8/8/8/R3K2R w KQ - 0 1") {
            cannot("e1g1")
            can("e1c1")
        }
        both("3r3k/8/8/8/8/8/8/R3K2R w KQ - 0 1") {
            cannot("e1c1")
            can("e1g1")
        }
        // Attacked by a pawn.
        both("7k/8/8/8/8/8/4p3/R3K2R w KQ - 0 1") { cannot("e1g1", "e1c1") }
    }

    @Test fun `no castling into check`() {
        both("6rk/8/8/8/8/8/8/R3K2R w KQ - 0 1") {
            cannot("e1g1")
            can("e1c1")
        }
        both("2r4k/8/8/8/8/8/8/R3K2R w KQ - 0 1") {
            cannot("e1c1")
            can("e1g1")
        }
    }

    @Test fun `an attacked rook, or attacked b-file, does not stop castling`() {
        both("1r5k/8/8/8/8/8/8/R3K2R w KQ - 0 1") { can("e1c1", "e1g1") }
        both("r6k/8/8/8/8/8/8/R3K2R w KQ - 0 1") { can("e1c1") }
        both("7r/1k6/8/8/8/8/8/R3K2R w KQ - 0 1") { can("e1g1") }
    }

    // En passant

    @Test fun `a pawn that steps two squares past yours can be taken as if it stepped one`() =
        both("4k3/3p4/8/4P3/8/8/8/4K3 b - - 0 1") {
            val after = play("d7d5")
            after.targets("e5", "e6", "d6")
            val taken = after.play("e5d6")
            assertNull(taken.piece("d5"))
            assertEquals(Kind.PAWN, taken.piece("d6"))
        }

    @Test fun `en passant is only possible on the very next move`() = both("4k3/3p4/8/4P3/8/8/7P/4K3 b - - 0 1") {
        play("d7d5", "h2h3", "e8f8").cannot("e5d6")
    }

    @Test fun `no en passant after two single steps`() = both("4k3/3p4/8/4P3/8/8/7P/4K3 b - - 0 1") {
        play("d7d6", "h2h3", "d6d5").cannot("e5d6")
    }

    @Test fun `only a pawn right beside can take en passant`() {
        both("4k3/1p6/8/4P3/8/8/8/4K3 b - - 0 1") { play("b7b5").cannot("e5b6", "e5d6") }
        // Only a pawn: a bishop moving to the skipped square takes nothing.
        both("4k3/3p4/8/8/8/8/7B/4K3 b - - 0 1") {
            val moved = play("d7d5", "h2d6")
            assertEquals(Kind.PAWN, moved.piece("d5"))
        }
    }

    @Test fun `no en passant that exposes the king along the rank`() {
        both("7k/3p4/8/K3P2r/8/8/8/8 b - - 0 1") { play("d7d5").targets("e5", "e6") }
        // With another piece still in the way, it is fine.
        both("7k/3p4/8/K3P1Nr/8/8/8/8 b - - 0 1") { play("d7d5").can("e5d6") }
    }

    @Test fun `no en passant that steps off a diagonal pin`() {
        both("k6b/3p4/8/4P3/8/8/1K6/8 b - - 0 1") { play("d7d5").targets("e5") }
        // Taking along the pin keeps the king covered.
        both("1b5k/3p4/8/4P3/8/6K1/8/8 b - - 0 1") { play("d7d5").can("e5d6") }
    }

    @Test fun `en passant can take the pawn that gives check`() = both("7k/3p4/8/4P3/4K3/8/8/8 b - - 0 1") {
        val checked = play("d7d5")
        assertTrue(checked.state.inCheck)
        checked.can("e5d6")
        checked.cannot("e5e6")
    }

    // Promotion

    @Test fun `a pawn reaching the far row becomes a queen, rook, bishop or knight`() = both("7k/P7/8/8/8/8/8/4K3 w - - 0 1") {
        val id = state.pieces.single { it.square == at("a7") }.id
        for ((suffix, kind) in listOf("q" to Kind.QUEEN, "r" to Kind.ROOK, "b" to Kind.BISHOP, "n" to Kind.KNIGHT)) {
            val after = play("a7a8$suffix")
            val piece = after.state.pieces.single { it.square == at("a8") }
            assertEquals(Piece(kind, us), piece.piece)
            assertEquals(id, piece.id)
            assertNull(after.piece("a7"))
        }
        assertEquals(4, state.legalMoves.count { it.from == at("a7") })
    }

    @Test fun `a pawn can promote by capturing`() = both("1r5k/P7/8/8/8/8/8/4K3 w - - 0 1") {
        for (suffix in "qrbn") can("a7b8$suffix", "a7a8$suffix")
        assertEquals(Kind.KNIGHT, play("a7b8n").piece("b8"))
        cannot("a7b8")
    }

    @Test fun `a promotion needs a choice, and nothing else may have one`() = both("7k/P7/8/8/8/8/4P3/R3K3 w - - 0 1") {
        cannot("a7a8")
        for (promotion in listOf(5, 6, 7, 8, 100)) {
            assertNull(state.play(chessMove(at("a7"), at("a8"), promotion)))
        }
        cannot("e2e3q", "e2e4n", "a1b1q", "e1d1r")
    }

    @Test fun `any number of queens is allowed`() = both("7k/P7/8/8/8/8/8/1Q2K3 w - - 0 1") {
        val after = play("a7a8q")
        assertEquals(2, after.state.pieces.count { it.piece == Piece(Kind.QUEEN, us) })
    }

    // Checkmate and stalemate

    @Test fun `fool's mate`() {
        for (first in Player.entries) {
            val state = play("f2f3", "e7e5", "g2g4", "d8h4", first = first)
            assertEquals(Outcome.Win(first.other), state.outcome)
            assertEquals(End.CHECKMATE, state.end)
            assertTrue(state.inCheck)
        }
    }

    @Test fun `checkmate wins for the player who gave it`() = both("6k1/5ppp/8/8/8/8/8/R3K3 w - - 0 1") {
        val mated = play("a1a8")
        assertEquals(Outcome.Win(state.turn), mated.state.outcome)
        mated.ends(End.CHECKMATE)
    }

    @Test fun `smothered mate`() {
        val state = play(
            "e2e4", "c7c6", "d2d4", "d7d5", "b1c3", "d5e4", "c3e4", "b8d7", "d1e2", "g8f6", "e4d6",
        )
        assertEquals(Outcome.Win(ONE), state.outcome)
        assertEquals(End.CHECKMATE, state.end)
        both("6rk/6pp/7N/8/8/8/8/4K3 w - - 0 1") {
            val mated = play("h6f7")
            mated.ends(End.CHECKMATE)
        }
    }

    @Test fun `no legal move without check is stalemate, a draw`() = both("7k/8/5K2/6Q1/8/8/8/8 w - - 0 1") {
        val stale = play("g5g6")
        stale.ends(End.STALEMATE)
        assertEquals(Outcome.Draw, stale.state.outcome)
        assertFalse(stale.state.inCheck)
    }

    @Test fun `it is not stalemate while any piece can move`() {
        both("7k/p7/5K2/6Q1/8/8/8/8 w - - 0 1") { play("g5g6").ends(null) }
        // With the same king trapped but in check, it is mate.
        both("7k/8/5K2/6Q1/8/8/8/8 w - - 0 1") { play("g5g7").ends(End.CHECKMATE) }
    }

    @Test fun `the shortest known stalemate`() {
        val state = play(
            "e2e3", "a7a5", "d1h5", "a8a6", "h5a5", "h7h5", "h2h4", "a6h6", "a5c7", "f7f6", "c7d7", "e8f7",
            "d7b7", "d8d3", "b7b8", "d3h7", "b8c8", "f7g6", "c8e6",
        )
        assertEquals(End.STALEMATE, state.end)
        assertEquals(Outcome.Draw, state.outcome)
    }

    // Threefold repetition

    private val shuffle = arrayOf("g1f3", "g8f6", "f3g1", "f6g8")

    @Test fun `the third time a position comes up is a draw`() {
        assertNull(play(*shuffle).end)
        assertNull(play(*shuffle, *shuffle.copyOfRange(0, 3)).end)
        val state = play(*shuffle, *shuffle)
        assertEquals(End.REPETITION, state.end)
        assertEquals(Outcome.Draw, state.outcome)
    }

    @Test fun `repetition counts for either side to move and need not be in a row`() = both("4k2r/8/8/8/8/8/8/R3K3 w - - 0 1") {
        val there = arrayOf("a1a2", "h8h7", "a2a1", "h7h8")
        val other = arrayOf("e1d1", "e8d8", "d1e1", "d8e8")
        val twice = play(*there)
        twice.ends(null)
        twice.play(*other.copyOfRange(0, 3)).ends(null)
        twice.play(*other).ends(End.REPETITION)
    }

    @Test fun `the same squares with different castling rights are not the same position`() = both(CASTLES) {
        val wander = arrayOf("h1h2", "a8a7", "h2h1", "a7a8")
        // The first time the board looks like this, everyone could still castle.
        val twice = play(*wander, *wander)
        twice.ends(null)
        twice.play("h1h2").ends(null)
        twice.play("h1h2", "a8a7").ends(End.REPETITION)
    }

    @Test fun `the same squares are different while en passant is possible`() = both("4k1n1/3p4/8/4P3/8/8/8/4K1N1 b - - 0 1") {
        val wander = arrayOf("g1f3", "g8f6", "f3g1", "f6g8")
        val twice = play("d7d5", *wander, *wander)
        twice.ends(null)
        twice.play("g1f3").ends(End.REPETITION)
    }

    @Test fun `an en passant capture that is not legal does not make a position different`() {
        // The pawn on e5 is pinned along the rank, so it never could take on d6.
        both("6n1/3p3k/8/K3P2r/8/8/8/6N1 b - - 0 1") {
            val wander = arrayOf("g1f3", "g8f6", "f3g1", "f6g8")
            play("d7d5", *wander, *wander).ends(End.REPETITION)
        }
        // No pawn beside the double step at all.
        both("6n1/3p3k/8/8/8/8/8/K5N1 b - - 0 1") {
            val wander = arrayOf("g1f3", "g8f6", "f3g1", "f6g8")
            play("d7d5", *wander, *wander).ends(End.REPETITION)
        }
    }

    @Test fun `the same squares with the other player to move are not the same position`() = both("4k3/r7/8/8/8/8/R7/4K3 w - - 0 1") {
        // The rook takes three moves to get back where two would do, handing over the turn.
        val lose = arrayOf("a2b2", "a7b7", "b2c2", "b7a7", "c2a2")
        val once = play(*lose)
        once.ends(null)
        once.play("a7b7", "a2b2", "b7a7", "b2a2").ends(null)
    }

    // 50 moves

    @Test fun `fifty moves each with no capture or pawn move is a draw`() {
        both("4k3/r7/8/8/8/8/R6P/4K3 w - - 99 80") {
            play("a2b2").ends(End.FIFTY_MOVES)
            assertEquals(Outcome.Draw, play("a2b2").state.outcome)
        }
        both("4k3/r7/8/8/8/8/R6P/4K3 w - - 98 80") {
            play("a2b2").ends(null)
            play("a2b2", "a7b7").ends(End.FIFTY_MOVES)
        }
    }

    @Test fun `a capture or a pawn move starts the count again`() {
        both("4k3/r7/8/8/8/8/R6P/4K3 w - - 99 80") {
            play("h2h3").ends(null)
            play("h2h4").ends(null)
            play("a2a7").ends(null)
        }
        both("4k3/r6p/8/8/8/8/R6P/4K3 w - - 98 80") {
            play("h2h3", "a7b7").ends(null)
        }
    }

    @Test fun `the count starts from the last capture or pawn move in play`() {
        // Kings and rooks wander without ever seeing a position three times.
        var state = play("e2e4", "d7d5", "e4d5", "d8d5")
        var quiet = 0
        val seen = mutableSetOf<List<PlacedPiece>>()
        while (state.end == null) {
            state = state.legalMoves.firstNotNullOf { number ->
                val pawnOrCapture = state[number.from]!!.kind == Kind.PAWN || state[number.to] != null
                state.play(number)?.takeIf { !pawnOrCapture && seen.add(it.pieces) && (it.end == null || quiet == 99) }
            }
            quiet++
            if (quiet < 100) assertNull("after $quiet", state.end)
        }
        assertEquals(100, quiet)
        assertEquals(End.FIFTY_MOVES, state.end)
    }

    @Test fun `checkmate on the hundredth quiet move wins`() = both("6k1/5ppp/8/8/8/8/8/R3K3 w - - 99 80") {
        val mated = play("a1a8")
        mated.ends(End.CHECKMATE)
        assertEquals(Outcome.Win(state.turn), mated.state.outcome)
    }

    // Insufficient material

    @Test fun `too little to checkmate is a draw at once`() {
        for (placement in listOf(
            "4k3/8/8/8/8/8/8/4K3",
            "4k3/8/8/8/8/8/8/1N2K3",
            "1n2k3/8/8/8/8/8/8/4K3",
            "4k3/8/8/8/8/8/8/2B1K3",
            "2b1k3/8/8/8/8/8/8/4K3",
            "4kb2/8/8/8/8/8/8/2B1K3",
            "4k3/8/8/8/8/4B3/8/2B1K3",
            "4kb2/8/1b6/8/8/8/8/4K3",
        )) {
            both("$placement w - - 0 1") {
                ends(End.MATERIAL)
                assertEquals(Outcome.Draw, state.outcome)
                assertTrue(state.legalMoves.isEmpty())
            }
        }
    }

    @Test fun `anything that could still mate plays on`() {
        for (placement in listOf(
            "4k3/8/8/8/8/8/8/1N2K1N1",
            "1n2k3/8/8/8/8/8/8/1N2K3",
            "2b1k3/8/8/8/8/8/8/2B1K3",
            "4k3/8/8/8/8/8/8/2B1KB2",
            "1n2k3/8/8/8/8/8/8/2B1K3",
            "2b1k3/8/8/8/8/8/8/1N2K3",
            "4k3/8/8/8/8/8/8/1NB1K3",
            "4k3/8/8/8/8/8/P7/4K3",
            "4k3/8/8/8/8/8/8/R3K3",
            "4k3/8/8/8/8/8/8/3QK3",
            "4k3/p7/8/8/8/8/8/2B1K3",
        )) {
            both("$placement w - - 0 1") { ends(null) }
        }
    }

    @Test fun `taking the last piece that mattered draws`() = both("7k/8/8/8/8/8/3q4/2B1K3 w - - 0 1") {
        play("e1d2").ends(End.MATERIAL)
        play("c1d2").ends(End.MATERIAL)
    }

    @Test fun `promoting to a knight or bishop against a bare king draws`() = both("7k/P7/8/8/8/8/8/4K3 w - - 0 1") {
        play("a7a8n").ends(End.MATERIAL)
        play("a7a8b").ends(End.MATERIAL)
        play("a7a8q").ends(null)
        play("a7a8r").ends(null)
    }

    // The end

    @Test fun `no move is accepted once the game is over`() {
        val finished = listOf(
            play("f2f3", "e7e5", "g2g4", "d8h4"),
            play(*shuffle, *shuffle),
            fen("4k3/8/8/8/8/8/8/4K3 w - - 0 1"),
            fen("4k3/r7/8/8/8/8/R7/4K3 w - - 100 80"),
            fen("7k/8/6Q1/5K2/8/8/8/8 b - - 0 1"),
        )
        for (state in finished) {
            assertNotNull(state.end)
            assertTrue(state.legalMoves.isEmpty())
            for (number in 0 until 5 * 4096) assertNull(state.play(number))
        }
    }

    // Published move counts: https://www.chessprogramming.org/Perft_Results

    private fun perft(state: ChessState, depth: Int): Long =
        if (depth == 1) state.legalMoves.size.toLong()
        else state.legalMoves.sumOf { perft(state.play(it)!!, depth - 1) }

    private fun counts(fen: String, vararg expected: Long) {
        for (color in listOf(fen, mirrorFen(fen))) {
            expected.forEachIndexed { index, nodes ->
                assertEquals("depth ${index + 1} of $color", nodes, perft(fen(color), index + 1))
            }
        }
    }

    @Test fun `move counts from the start`() = counts(START, 20, 400, 8902, 197281)

    @Test fun `move counts for Kiwipete`() =
        counts("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", 48, 2039, 97862)

    @Test fun `move counts for position 3`() = counts("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", 14, 191, 2812, 43238)

    @Test fun `move counts for position 4`() =
        counts("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1", 6, 264, 9467)

    @Test fun `move counts for position 5`() =
        counts("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", 44, 1486, 62379)

    @Test fun `move counts for position 6`() = counts(
        "r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10", 46, 2079, 89890,
    )
}
