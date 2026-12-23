package io.github.nathanbland.passandplay.phones

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.MatchStore
import io.github.nathanbland.passandplay.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.IOException

/** Where the optional two-phone mode has got to. Nothing here runs until somebody opens it. */
sealed interface Stage {
    /** Playing on one phone, as usual. */
    data object Off : Stage
    data object Choosing : Stage
    data object Waiting : Stage
    data class Finding(val phones: List<Phone>, val searching: Boolean) : Stage
    data class Connecting(val phone: Phone) : Stage

    /** Lasts through dropped connections, until somebody leaves. */
    data class Playing(val session: Session, val peerName: String) : Stage
}

enum class Problem { UNREACHABLE, LEFT, DIFFERENT_VERSION, NOT_READY }

/** Connects two phones, and keeps them connected until one of them leaves. */
@Stable
class TwoPhones(
    private val radio: Radio,
    private val games: List<GameInfo<*>>,
    private val store: MatchStore,
    private val now: () -> Long,
    /** Tells this phone from others, so that saved matches are found again. Not asked for until needed. */
    getId: () -> String,
    private val scope: CoroutineScope,
) {
    var stage by mutableStateOf<Stage>(Stage.Off)
        private set

    /** Why the last attempt or session ended, if it wasn't this phone's doing. */
    var problem by mutableStateOf<Problem?>(null)
        private set

    val myName: String? get() = radio.name

    private val myId by lazy(getId)
    private var job: Job? = null
    private var pipe: Pipe? = null
    private var lastPeer: String? = null

    fun open() = move(Stage.Choosing)

    /** Stops whatever is going on, telling the other phone if there is one. */
    fun leave() = move(Stage.Off)

    /** Bluetooth is off, or may not be used. */
    fun notReady() {
        move(Stage.Choosing)
        problem = Problem.NOT_READY
    }

    fun waitForPhone() = move(Stage.Waiting) { keepPlaying(host = true) { radio.listen() } }

    fun findPhones() = move(Stage.Finding(emptyList(), true)) {
        val found = attempt { radio.scan().collect { stage = Stage.Finding(it, true) } }
        (stage as? Stage.Finding)?.let { stage = it.copy(searching = false) }
        if (found == null && problem == null) problem = Problem.UNREACHABLE
    }

    fun join(phone: Phone) = move(Stage.Connecting(phone)) { keepPlaying(host = false) { radio.dial(phone) } }

    private fun move(to: Stage, work: (suspend () -> Unit)? = null) {
        val old = job
        val connection = pipe
        pipe = null
        problem = null
        stage = to
        // An open connection says goodbye and then winds down by itself.
        if (connection == null) old?.cancel() else connection.apply { send(BYE); finish() }
        job = work?.let { scope.launch { it() } }
    }

    private fun stop(why: Problem) {
        stage = Stage.Choosing
        problem = why
    }

    /** The result, or null if it didn't work out. */
    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (_: IOException) {
        // Cancelling closes the socket, which can surface here first as a failure.
        currentCoroutineContext().ensureActive()
        null
    } catch (_: SecurityException) {
        problem = Problem.NOT_READY
        null
    }

    private suspend fun keepPlaying(host: Boolean, connect: suspend () -> Pipe) {
        var session: Session? = null
        while (true) {
            val connection = attempt(connect)
            if (problem == Problem.NOT_READY) return stop(Problem.NOT_READY)
            if (connection == null) {
                if (session == null) return stop(Problem.UNREACHABLE)
                delay(RETRY_MILLIS)
                continue
            }
            val end = converse(connection, host, session) { session = it }
            if (end == End.ABANDONED) return
            pipe = null
            when {
                end == End.LEFT -> return stop(Problem.LEFT)
                end == End.DIFFERENT_VERSION -> return stop(Problem.DIFFERENT_VERSION)
                // A host that was called by something else just goes on waiting.
                session == null && !host -> return stop(Problem.UNREACHABLE)
            }
        }
    }

    private enum class End { LOST, LEFT, DIFFERENT_VERSION, ABANDONED }

    /** Plays over one connection until it ends. */
    private suspend fun converse(
        connection: Pipe,
        host: Boolean,
        earlier: Session?,
        onSession: (Session) -> Unit,
    ): End = coroutineScope {
        pipe = connection
        var session: Session? = null
        var end = End.LOST
        // The guest introduces itself first, so that the host can turn it away without a word.
        val introduction = Hello(PROTOCOL, myId, games.map { it.id }).toString()
        if (!host) connection.send(introduction)
        val timeout = launch {
            delay(GREETING_MILLIS)
            connection.close()
        }
        connection.run { line ->
            val current = session
            when {
                // This phone has left, and is only waiting for its goodbye to go.
                pipe !== connection -> {}
                end != End.LOST -> {}
                line == BYE -> {
                    end = End.LEFT
                    connection.close()
                }
                current != null -> current.receive(line)
                else -> {
                    val hello = Hello.parse(line)
                    // While a session is waiting to resume, only the phone it was with may come back.
                    if (hello == null || earlier != null && hello.id != lastPeer) {
                        connection.close()
                    } else if (hello.protocol != PROTOCOL) {
                        end = End.DIFFERENT_VERSION
                        if (host) connection.send(introduction)
                        connection.finish()
                    } else {
                        timeout.cancel()
                        if (host) connection.send(introduction)
                        val joined = earlier ?: newSession(host, hello)
                        session = joined
                        onSession(joined)
                        lastPeer = hello.id
                        joined.connect(connection::send)
                        stage = Stage.Playing(joined, connection.peerName)
                    }
                }
            }
        }
        timeout.cancel()
        session?.disconnect()
        if (pipe !== connection) End.ABANDONED else end
    }

    /** Which player each phone is depends only on their ids, so saved matches fit whoever hosts. */
    private fun newSession(host: Boolean, hello: Hello): Session {
        val first = if (myId == hello.id) host else myId < hello.id
        val matches = object : MatchStore {
            override fun get(id: String) = store["${hello.id}/$id"]
            override fun set(id: String, value: String) { store["${hello.id}/$id"] = value }
        }
        return Session(host, if (first) Player.ONE else Player.TWO, games.filter { it.id in hello.games }, matches, now)
    }

    private companion object {
        const val BYE = "bye"
        const val RETRY_MILLIS = 2_000L
        const val GREETING_MILLIS = 10_000L
    }
}
