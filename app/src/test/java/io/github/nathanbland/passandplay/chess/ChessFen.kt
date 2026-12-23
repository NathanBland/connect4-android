package io.github.nathanbland.passandplay.chess

import io.github.nathanbland.passandplay.Player

/** A position written in Forsyth-Edwards Notation. */
internal fun fen(text: String, first: Player = Player.ONE): ChessState {
    val fields = text.split(" ")
    val pieces = fields[0].split("/").flatMap { rank ->
        rank.flatMap { char ->
            if (char.isDigit()) {
                List<Piece?>(char.digitToInt()) { null }
            } else {
                listOf(Piece(Kind.entries["pnbrqk".indexOf(char.lowercaseChar())], char.isUpperCase()))
            }
        }
    }
    check(pieces.size == SQUARES)
    val castling = "KQkq".foldIndexed(0) { i, bits, char -> if (char in fields[2]) bits or (1 shl i) else bits }
    val skipped = if (fields[3] == "-") -1 else square(fields[3])
    return ChessState(first, pieces, fields[1] == "w", castling, skipped, fields.getOrNull(4)?.toInt() ?: 0)
}

/** "a8" is square 0 and "h1" is square 63. */
internal fun square(name: String): Int = (8 - name[1].digitToInt()) * SIZE + (name[0] - 'a')

/** "e2e4", or "a7a8q" with a promotion. */
internal fun move(text: String): Int = chessMove(
    square(text.substring(0, 2)),
    square(text.substring(2, 4)),
    if (text.length == 4) 0 else "qrbn".indexOf(text[4]) + 1,
)

/** The same position seen from the other side: ranks reversed, colors swapped. */
internal fun mirrorFen(text: String): String {
    val fields = text.split(" ").toMutableList()
    fun swap(char: Char) = if (char.isUpperCase()) char.lowercaseChar() else char.uppercaseChar()
    fields[0] = fields[0].split("/").reversed().joinToString("/") { rank -> rank.map(::swap).joinToString("") }
    fields[1] = if (fields[1] == "w") "b" else "w"
    if (fields[2] != "-") fields[2] = fields[2].map(::swap).sorted().joinToString("")
    if (fields[3] != "-") fields[3] = "${fields[3][0]}${9 - fields[3][1].digitToInt()}"
    return fields.joinToString(" ")
}
