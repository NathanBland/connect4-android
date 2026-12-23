package io.github.nathanbland.passandplay.mancala

import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.Position
import io.github.nathanbland.passandplay.isOver

/** Pits on each side. */
internal const val SIDE_PITS = 6
internal const val SEEDS = 4

/** All the holes on the board, in the order seeds travel: ONE's six pits and store, then TWO's. */
internal const val HOLES = 2 * SIDE_PITS + 2

/** The first of a player's pits; their store follows the sixth. */
internal fun firstPit(player: Player) = player.ordinal * (SIDE_PITS + 1)

internal fun store(player: Player) = firstPit(player) + SIDE_PITS

/** What the last move did, so the board can act it out. */
data class Sowing(
    val player: Player,
    /** The hole the seeds were picked up from. */
    val from: Int,
    /** Seeds in every hole before the move. */
    val before: List<Int>,
    /** The hole each seed was dropped into, in order. */
    val path: List<Int>,
    /** The two pits emptied into the mover's store by a capture, or nothing. */
    val captured: List<Int>,
    /** Pits emptied into their owners' stores because the game ended. */
    val swept: List<Int>,
) {
    /** The capturing seed and everything that was opposite it. */
    val capturedSeeds: Int
        get() = captured.sumOf { pit -> (if (pit == from) 0 else before[pit]) + path.count { it == pit } }
}

class MancalaState internal constructor(
    override val first: Player,
    override val turn: Player,
    /** Seeds in each hole. */
    val holes: List<Int>,
    val last: Sowing?,
    /** How many moves have been made. */
    val plies: Int,
) : Position<MancalaState> {
    constructor(first: Player) :
        this(first, first, List(HOLES) { if (it % (SIDE_PITS + 1) == SIDE_PITS) 0 else SEEDS }, null, 0)

    override val outcome: Outcome
        get() {
            if (Player.entries.none { sideEmpty(holes, it) }) return Outcome.InProgress
            val one = holes[store(Player.ONE)]
            val two = holes[store(Player.TWO)]
            return when {
                one > two -> Outcome.Win(Player.ONE)
                two > one -> Outcome.Win(Player.TWO)
                else -> Outcome.Draw
            }
        }

    /** True if the player to move may sow their pit [pit], counted 0 to 5 from their left. */
    fun canSow(pit: Int): Boolean = !isOver && pit in 0 until SIDE_PITS && holes[firstPit(turn) + pit] > 0

    /** Whether the last move ended in the mover's store and so earned another. */
    val goesAgain: Boolean get() = !isOver && last?.path?.last() == store(turn)

    override fun play(move: Int): MancalaState? {
        if (!canSow(move)) return null
        val from = firstPit(turn) + move
        val next = holes.toMutableList()
        var seeds = next[from]
        next[from] = 0
        val path = mutableListOf<Int>()
        var at = from
        while (seeds > 0) {
            at = (at + 1) % HOLES
            if (at == store(turn.other)) continue
            next[at]++
            path += at
            seeds--
        }

        var captured = emptyList<Int>()
        val ownPit = at - firstPit(turn) in 0 until SIDE_PITS
        // Pits face each other across the board, so their indices add up to the same number.
        val opposite = 2 * SIDE_PITS - at
        if (ownPit && next[at] == 1 && next[opposite] > 0) {
            captured = listOf(at, opposite)
            next.moveToStore(captured, turn)
        }

        val swept = mutableListOf<Int>()
        if (Player.entries.any { sideEmpty(next, it) }) {
            for (player in Player.entries) {
                val left = (firstPit(player) until store(player)).filter { next[it] > 0 }
                swept += left
                next.moveToStore(left, player)
            }
        }
        val mover = if (at == store(turn)) turn else turn.other
        return MancalaState(first, mover, next, Sowing(turn, from, holes, path, captured, swept), plies + 1)
    }

    private fun sideEmpty(holes: List<Int>, player: Player) =
        (firstPit(player) until store(player)).all { holes[it] == 0 }

    private fun MutableList<Int>.moveToStore(pits: List<Int>, player: Player) {
        for (pit in pits) {
            this[store(player)] += this[pit]
            this[pit] = 0
        }
    }
}
