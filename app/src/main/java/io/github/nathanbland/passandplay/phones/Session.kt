package io.github.nathanbland.passandplay.phones

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.Match
import io.github.nathanbland.passandplay.MatchStore
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.isOver

/** Raise this whenever the messages below, or the rules or moves of any released game, change. */
const val PROTOCOL = 1

/** The first line each phone sends. */
data class Hello(val protocol: Int, val id: String, val games: List<String>) {
    override fun toString() = "hello $protocol $id ${games.joinToString(",")}"

    companion object {
        fun parse(line: String): Hello? {
            val words = line.split(" ")
            if (words.size < 4 || words[0] != "hello") return null
            val id = words[2].takeIf { it.length in 1..64 && it.all { c -> c.isLetterOrDigit() || c == '-' } }
            return Hello(words[1].toIntOrNull() ?: return null, id ?: return null, words[3].split(","))
        }
    }
}

/** Something one player can only do if the other agrees. */
enum class Favor { UNDO, NEW }

/**
 * The games between this phone and one other, whichever way they are connected. Both phones hold every
 * match and know the rules, so mostly they just tell each other their moves. Every message about a
 * match names the position it applies to. If the phones ever disagree, the host's version wins:
 *
 * - The guest gets one `at` for every message it sends that changes a match. While a match is owed
 *   any, a `save` of it could be older than what the guest has already done, so it is ignored.
 * - Once it isn't, the last `at` says where the host stands, and the guest asks for a `save` if it
 *   stands anywhere else.
 *
 * Messages are one line each, and arrive in order or not at all:
 * `save game round match`, `open game`, `move game position move`, `new game position`,
 * `ask game position favor`, `yes game position favor`, `no game position favor`, `at game position`
 * and `sync game`.
 */
@Stable
class Session(
    private val host: Boolean,
    /** Which player this phone is. */
    val me: Player,
    /** The games both phones have. */
    games: List<GameInfo<*>>,
    store: MatchStore,
    now: () -> Long,
) {
    private data class Request(val match: Match<*>, val position: String, val favor: Favor, val refused: Boolean = false)

    val matches: List<Match<*>> = games.map { it.match(store, now) }

    /** The match on this phone's screen, or null for the list. */
    var open by mutableStateOf<Match<*>?>(null)
        private set

    private var send by mutableStateOf<((String) -> Unit)?>(null)
    val connected: Boolean get() = send != null

    /** How many `at`s the guest is still owed for each match. */
    private val owed = mutableMapOf<Match<*>, Int>()
    private fun owed(match: Match<*>) = owed[match] ?: 0

    // A request only stands while the board is as it was when it was made.
    private var received by mutableStateOf<Request?>(null)
    private var sent by mutableStateOf<Request?>(null)
    private fun Request.stands() = position == match.position

    /** What the other player is asking for, and in which match. */
    val favorAsked: Pair<Match<*>, Favor>? get() = received?.takeIf { it.stands() }?.let { it.match to it.favor }

    fun isAsking(match: Match<*>) = sent?.let { it.match == match && it.stands() && !it.refused } == true
    fun wasRefused(match: Match<*>) = sent?.let { it.match == match && it.stands() && it.refused } == true

    fun myTurn(match: Match<*>) = !match.state.isOver && match.state.turn == me

    fun connect(send: (String) -> Unit) {
        this.send = send
        owed.clear()
        if (host) {
            matches.forEach(::sendSave)
            open?.let { say("open", it) }
        }
    }

    fun disconnect() {
        send = null
        received = null
        sent = null
    }

    /** Shows a match on both phones. */
    fun choose(match: Match<*>) {
        if (!connected) return
        if (host) show(match) else say("open", match)
    }

    /** Goes back to the list, on this phone only. */
    fun closeMatch() {
        open = null
    }

    fun play(match: Match<*>, move: Int): Boolean {
        val before = match.position
        if (!connected || !myTurn(match) || !match.play(move)) return false
        change("move", match, before, move)
        return true
    }

    /** Only your own move, and only until the other player answers it. */
    fun canUndo(match: Match<*>) = connected && match.canUndo && match.lastMover == me && !isAsking(match)

    fun undo(match: Match<*>) {
        if (canUndo(match)) ask(match, Favor.UNDO)
    }

    fun canStartNew(match: Match<*>) = connected && match.moves.isNotEmpty() && !isAsking(match)

    /** Starts another game at once if this one is over, and otherwise asks. */
    fun newGame(match: Match<*>) {
        if (!canStartNew(match)) return
        if (match.state.isOver) {
            val before = match.position
            match.newGame()
            change("new", match, before)
        } else {
            ask(match, Favor.NEW)
        }
    }

    /** Answers [favorAsked]. */
    fun answer(yes: Boolean) {
        val request = received ?: return
        received = null
        if (!connected || !request.stands()) return
        val (match, position, favor) = request
        if (yes) {
            match.grant(favor)
            change("yes", match, position, favor)
        } else {
            say("no", match, position, favor)
        }
    }

    /** Acts on a line from the other phone. Anything that makes no sense is ignored or resynced. */
    fun receive(line: String) {
        val words = line.split(" ", limit = 4)
        val match = matches.find { it.info.id == words.getOrNull(1) } ?: return
        val position = words.getOrNull(2)
        val rest = words.getOrNull(3)
        when (words[0]) {
            "save" -> if (!host && owed(match) == 0) match.load(rest.orEmpty(), position?.toIntOrNull() ?: 0)
            "open" -> if (host) show(match) else open = match
            "sync" -> if (host) sendSave(match)
            "at" -> if (!host) {
                owed[match] = (owed(match) - 1).coerceAtLeast(0)
                if (owed(match) == 0 && position != match.position) say("sync", match)
            }
            "ask" -> favor(rest)?.let {
                if (position == match.position) received = Request(match, position, it)
            }
            "no" -> sent = sent?.let { if (it.match == match && it.position == position) it.copy(refused = true) else it }
            "move", "new", "yes" -> {
                val done = position == match.position && when (words[0]) {
                    "move" -> match.state.turn != me && rest?.toIntOrNull()?.let(match::playNow) == true
                    "new" -> match.state.isOver.also { if (it) match.newGame() }
                    else -> sent == Request(match, position, favor(rest) ?: return) && match.grant(sent!!.favor)
                }
                if (host) say("at", match, match.position) else if (!done) say("sync", match)
            }
        }
    }

    private fun favor(name: String?) = Favor.entries.find { it.name == name }

    private fun Match<*>.grant(favor: Favor): Boolean {
        if (favor == Favor.UNDO) undo() else newGame()
        return true
    }

    private fun ask(match: Match<*>, favor: Favor) {
        sent = Request(match, match.position, favor)
        say("ask", match, match.position, favor)
    }

    private fun show(match: Match<*>) {
        open = match
        sendSave(match)
        say("open", match)
    }

    private fun sendSave(match: Match<*>) = say("save", match, match.round, match.saved)

    /** Reports something that has already been done to this phone's copy of the match. */
    private fun change(verb: String, match: Match<*>, before: String, vararg detail: Any) {
        if (!host) owed[match] = owed(match) + 1
        say(verb, match, before, *detail)
    }

    private fun say(verb: String, match: Match<*>, vararg detail: Any) {
        send?.invoke((listOf(verb, match.info.id) + detail).joinToString(" "))
    }
}

/** Names a position in a match, so that a message can't be applied to a different one. */
private val Match<*>.position: String get() = "$round.${state.first.ordinal}.${moves.size}.${moves.hashCode()}"
