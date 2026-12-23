package io.github.nathanbland.passandplay.chess

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign

/**
 * A second, deliberately naive implementation of the rules to check the real one against. It shares
 * no code with it: a map of letters on (file, rank), rank 0 being White's back rank; a move is tried
 * by asking whether a piece could geometrically get from any square to any other, and is legal if
 * afterwards nothing can get to the king. Only the answers are converted to the game's numbering.
 */
internal class Referee private constructor(
    private val board: Map<At, Char>,
    val whiteToMove: Boolean,
    private val rights: Set<Char>,
    private val passed: At?,
    private val quiet: Int,
    private val earlier: List<String>,
    /** Counts of unusual things seen while generating moves. */
    private val tally: MutableMap<String, Int>,
) {
    data class At(val file: Int, val rank: Int)

    data class Step(val from: At, val to: At, val promotion: Char?) {
        val number: Int
            get() = (7 - from.rank) * 8 + from.file + 64 * ((7 - to.rank) * 8 + to.file) +
                4096 * (if (promotion == null) 0 else "qrbn".indexOf(promotion) + 1)
    }

    private fun white(piece: Char) = piece.isUpperCase()

    private fun reaches(map: Map<At, Char>, from: At, to: At): Boolean {
        val piece = map.getValue(from)
        val x = to.file - from.file
        val y = to.rank - from.rank
        if (x == 0 && y == 0) return false
        fun clear() = (1 until max(abs(x), abs(y))).all { At(from.file + it * x.sign, from.rank + it * y.sign) !in map }
        val diagonal = abs(x) == abs(y)
        val straight = x == 0 || y == 0
        return when (piece.lowercaseChar()) {
            'n' -> abs(x * y) == 2
            'k' -> max(abs(x), abs(y)) == 1
            'b' -> diagonal && clear()
            'r' -> straight && clear()
            'q' -> (diagonal || straight) && clear()
            else -> abs(x) == 1 && y == if (white(piece)) 1 else -1
        }
    }

    private fun attacked(map: Map<At, Char>, target: At, byWhite: Boolean) =
        map.any { (at, piece) -> white(piece) == byWhite && reaches(map, at, target) }

    private fun kingAttacked(map: Map<At, Char>, whiteKing: Boolean): Boolean {
        val king = map.entries.first { it.value == if (whiteKing) 'K' else 'k' }.key
        return attacked(map, king, !whiteKing)
    }

    val inCheck: Boolean by lazy { kingAttacked(board, whiteToMove) }

    private fun after(step: Step): Map<At, Char> {
        val map = board.toMutableMap()
        val piece = map.remove(step.from)!!
        if (piece.lowercaseChar() == 'p' && step.from.file != step.to.file && step.to !in map) {
            map.remove(At(step.to.file, step.from.rank))
        }
        map[step.to] = when {
            step.promotion == null -> piece
            white(piece) -> step.promotion.uppercaseChar()
            else -> step.promotion
        }
        if (piece.lowercaseChar() == 'k' && abs(step.to.file - step.from.file) == 2) {
            val corner = At(if (step.to.file == 6) 7 else 0, step.from.rank)
            map[At((step.from.file + step.to.file) / 2, step.from.rank)] = map.remove(corner)!!
        }
        return map
    }

    private fun note(what: String) {
        val key = "$what ${if (whiteToMove) "white" else "black"}"
        tally[key] = (tally[key] ?: 0) + 1
    }

    private fun candidates(): List<Step> {
        val steps = mutableListOf<Step>()
        val forward = if (whiteToMove) 1 else -1
        for ((from, piece) in board) {
            if (white(piece) != whiteToMove) continue
            for (file in 0..7) for (rank in 0..7) {
                val to = At(file, rank)
                val target = board[to]
                if (target != null && white(target) == whiteToMove) continue
                if (piece.lowercaseChar() != 'p') {
                    if (reaches(board, from, to)) steps += Step(from, to, null)
                    continue
                }
                val x = file - from.file
                val y = rank - from.rank
                val push = x == 0 && target == null && (
                    y == forward ||
                        y == 2 * forward && from.rank == (if (whiteToMove) 1 else 6) &&
                        At(file, from.rank + forward) !in board
                    )
                val takes = reaches(board, from, to) && (target != null || to == passed)
                if (!push && !takes) continue
                if (rank == 0 || rank == 7) {
                    for (choice in "qrbn") steps += Step(from, to, choice)
                } else {
                    steps += Step(from, to, null)
                }
            }
        }
        val rank = if (whiteToMove) 0 else 7
        for ((right, corner) in listOf('K' to 7, 'Q' to 0)) {
            if ((if (whiteToMove) right else right.lowercaseChar()) !in rights) continue
            val between = if (corner == 7) 5..6 else 1..3
            if (between.any { At(it, rank) in board }) continue
            val path = if (corner == 7) listOf(4, 5, 6) else listOf(4, 3, 2)
            val hit = path.indexOfFirst { attacked(board, At(it, rank), !whiteToMove) }
            if (hit >= 0) {
                note(listOf("castle out of check", "castle through check", "castle into check")[hit])
                continue
            }
            steps += Step(At(4, rank), At(path.last(), rank), null)
        }
        return steps
    }

    private fun isEnPassant(step: Step) =
        step.to == passed && board.getValue(step.from).lowercaseChar() == 'p'

    val legal: List<Step> by lazy {
        candidates().filter { step ->
            val ok = !kingAttacked(after(step), whiteToMove)
            if (!ok && isEnPassant(step)) note("en passant exposes king")
            ok
        }
    }

    /** Placement, player to move, castling rights and any legal en passant capture. */
    private val identity: String by lazy {
        val placed = board.entries.map { "${it.key.file}${it.key.rank}${it.value}" }.sorted()
        "$placed $whiteToMove ${rights.sorted()} ${legal.filter(::isEnPassant).map(Step::number).sorted()}"
    }

    val end: End? by lazy {
        val minor = board.entries.filter { it.value.lowercaseChar() != 'k' }
        val colors = minor.map { (it.key.file + it.key.rank) % 2 }.toSet()
        val dead = minor.isEmpty() ||
            (minor.size == 1 && minor[0].value.lowercaseChar() in "nb") ||
            (minor.all { it.value.lowercaseChar() == 'b' } && colors.size == 1)
        when {
            legal.isEmpty() && inCheck -> End.CHECKMATE
            legal.isEmpty() -> End.STALEMATE
            dead -> End.MATERIAL
            quiet >= 100 -> End.FIFTY_MOVES
            earlier.count { it == identity } >= 2 -> End.REPETITION
            else -> null
        }
    }

    val moves: Set<Int> by lazy { if (end == null) legal.map(Step::number).toSet() else emptySet() }

    /** Whether this exact position has been seen before, to steer playouts. */
    val repeated: Boolean get() = identity in earlier

    fun play(number: Int): Referee {
        val step = legal.first { it.number == number }
        val piece = board.getValue(step.from)
        val pawn = piece.lowercaseChar() == 'p'
        val capture = step.to in board || isEnPassant(step)
        val lost = listOf(step.from, step.to).flatMap {
            when (it) {
                At(4, 0) -> listOf('K', 'Q')
                At(7, 0) -> listOf('K')
                At(0, 0) -> listOf('Q')
                At(4, 7) -> listOf('k', 'q')
                At(7, 7) -> listOf('k')
                At(0, 7) -> listOf('q')
                else -> emptyList()
            }
        }
        return Referee(
            after(step), !whiteToMove, rights - lost.toSet(),
            if (pawn && abs(step.to.rank - step.from.rank) == 2) {
                At(step.from.file, (step.from.rank + step.to.rank) / 2)
            } else {
                null
            },
            if (pawn || capture) 0 else quiet + 1,
            earlier + identity, tally,
        )
    }

    /** The letter on the game's [square], or null. */
    operator fun get(square: Int): Char? = board[At(square % 8, 7 - square / 8)]

    fun fen(): String {
        val placement = (7 downTo 0).joinToString("/") { rank ->
            val row = (0..7).joinToString("") { file -> board[At(file, rank)]?.toString() ?: "1" }
            Regex("1+").replace(row) { it.value.length.toString() }
        }
        val castling = "KQkq".filter { it in rights }.ifEmpty { "-" }
        val skipped = passed?.let { "${'a' + it.file}${it.rank + 1}" } ?: "-"
        return "$placement ${if (whiteToMove) "w" else "b"} $castling $skipped $quiet 1"
    }

    companion object {
        fun from(fen: String, tally: MutableMap<String, Int> = mutableMapOf()): Referee {
            val fields = fen.split(" ")
            val board = mutableMapOf<At, Char>()
            fields[0].split("/").forEachIndexed { row, text ->
                var file = 0
                for (char in text) {
                    if (char.isDigit()) file += char.digitToInt() else board[At(file++, 7 - row)] = char
                }
            }
            val passed = fields[3].takeIf { it != "-" }?.let { At(it[0] - 'a', it[1].digitToInt() - 1) }
            return Referee(
                board, fields[1] == "w", fields[2].filter { it != '-' }.toSet(), passed,
                fields.getOrNull(4)?.toInt() ?: 0, emptyList(), tally,
            )
        }
    }
}
