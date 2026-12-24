package io.github.nathanbland.passandplay.phones

import io.github.nathanbland.passandplay.GAMES
import io.github.nathanbland.passandplay.MatchStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/** Runs the real connection code between two phones, with local network sockets standing in for Bluetooth. */
class TwoPhonesTest {
    private class SocketRadio(override val name: String, private val port: () -> Int, private val setPort: (Int) -> Unit) : Radio {
        val sockets = mutableListOf<Socket>()
        var allowed = true

        override fun scan(): Flow<List<Phone>> = flowOf(listOf(Phone("Host phone", "host")))

        private fun pipe(socket: Socket, peer: String): Pipe {
            sockets += socket
            return Pipe(peer, socket.getInputStream().buffered(), socket.getOutputStream(), socket)
        }

        override suspend fun listen(): Pipe {
            if (!allowed) throw SecurityException()
            val server = withContext(Dispatchers.IO) { ServerSocket(0, 1, InetAddress.getLoopbackAddress()) }
            setPort(server.localPort)
            return server.use { pipe(blocking(it) { it.accept() }, "Guest phone") }
        }

        override suspend fun dial(phone: Phone): Pipe =
            pipe(withContext(Dispatchers.IO) { Socket(InetAddress.getLoopbackAddress(), port()) }, phone.name)
    }

    /** Codes work like phones do, except that only the right one is answered. */
    private inner class FakeInternet(private val radio: Radio) : Internet {
        override suspend fun listen(code: String): Pipe {
            expected = code
            return radio.listen()
        }

        override suspend fun dial(code: String): Pipe {
            if (code != expected) throw Unreachable(Problem.NO_SUCH_CODE)
            return radio.dial(somewhere)
        }
    }

    private var expected: String? = null

    private class MapStore : MatchStore {
        val map = mutableMapOf<String, String>()
        override fun get(id: String) = map[id]
        override fun set(id: String, value: String) { map[id] = value }
    }

    private var port = 1
    private var time = 0L
    private val hostRadio = SocketRadio("Host phone", { port }) { port = it }
    private val guestRadio = SocketRadio("Guest phone", { port }) { port = it }
    private val hostStore = MapStore()
    private val guestStore = MapStore()
    private val somewhere = Phone("Host phone", "host")

    private fun CoroutineScope.phone(radio: Radio, id: String, store: MatchStore) =
        TwoPhones(radio, FakeInternet(radio), GAMES, store, { time += 10_000; time }, { id }, this)

    private suspend fun until(what: String, condition: () -> Boolean) = try {
        withTimeout(8_000) { while (!condition()) delay(5) }
    } catch (e: Exception) {
        throw AssertionError("never happened: $what", e)
    }

    private val TwoPhones.session get() = (stage as? Stage.Playing)?.session
    private fun Session.match(id: String) = matches.first { it.info.id == id }

    private fun test(block: suspend CoroutineScope.(host: TwoPhones, guest: TwoPhones) -> Unit) = runBlocking {
        block(phone(hostRadio, "aaa", hostStore), phone(guestRadio, "bbb", guestStore))
        coroutineContext.job.cancelChildren()
    }

    private suspend fun meet(host: TwoPhones, guest: TwoPhones) {
        port = 1
        host.waitForPhone()
        until("host is listening") { port != 1 }
        guest.join(somewhere)
        until("both are playing") { host.session?.connected == true && guest.session?.connected == true }
    }

    @Test fun `two phones find each other and play`() = test { host, guest ->
        guest.findPhones()
        until("search ends") { guest.stage == Stage.Finding(listOf(somewhere), false) }
        meet(host, guest)
        assertEquals("Guest phone", (host.stage as Stage.Playing).peerName)
        host.session!!.choose(host.session!!.match("four"))
        until("guest opens it") { guest.session!!.open?.info?.id == "four" }
        assertTrue(host.session!!.play(host.session!!.match("four"), 3))
        until("move arrives") { guest.session!!.match("four").moves == listOf(3) }
        assertTrue(guest.session!!.play(guest.session!!.match("four"), 4))
        until("reply arrives") { host.session!!.match("four").moves == listOf(3, 4) }
        assertEquals("0;0,0;3,4", hostStore["bbb/four"])
        assertEquals("0;0,0;3,4", guestStore["aaa/four"])
    }

    @Test fun `two phones meet by code and find their old games again`() = test { host, guest ->
        meet(host, guest)
        host.session!!.play(host.session!!.match("four"), 3)
        until("move arrives") { guest.session!!.match("four").moves == listOf(3) }
        guest.leave()
        until("host is told") { host.problem == Problem.LEFT }

        port = 1
        // This time the other way around, and over the internet.
        guest.invite()
        until("a code is up") { port != 1 }
        host.join("AAAAAA")
        until("a wrong code is refused") { host.problem == Problem.NO_SUCH_CODE }
        assertEquals(Stage.Choosing, host.stage)
        host.join((guest.stage as Stage.Inviting).code)
        until("both are playing") { host.session?.connected == true && guest.session?.connected == true }
        assertEquals(listOf(3), host.session!!.match("four").moves)
        assertTrue(guest.session!!.play(guest.session!!.match("four"), 4))
        until("reply arrives") { host.session!!.match("four").moves == listOf(3, 4) }
    }

    @Test fun `codes are easy to pass on`() {
        repeat(1_000) {
            val code = Code.new()
            assertEquals(code, Code.parse(code))
            assertEquals(code, Code.parse(" ${Code.show(code).lowercase()} "))
        }
        for (bad in listOf("", "ABCDE", "ABCDEFG", "ABCDE0", "ABCDEÉ", "ABC-DE")) assertEquals(bad, null, Code.parse(bad))
    }

    @Test fun `a dropped connection comes back by itself with the game intact`() = test { host, guest ->
        meet(host, guest)
        val session = guest.session!!
        host.session!!.play(host.session!!.match("four"), 3)
        until("move arrives") { session.match("four").moves.size == 1 }
        port = 1
        guestRadio.sockets.last().close()
        until("both notice") { !session.connected && !host.session!!.connected }
        assertFalse(session.play(session.match("four"), 4))
        until("reconnected") { session.connected && host.session!!.connected }
        assertTrue("the same session goes on", session === guest.session)
        assertTrue(session.play(session.match("four"), 4))
        until("move arrives after all") { host.session!!.match("four").moves == listOf(3, 4) }
    }

    @Test fun `a stranger cannot take over a dropped game`() = test { host, guest ->
        meet(host, guest)
        val session = host.session!!
        port = 1
        guest.leaveWithoutSayingSo()
        until("host is listening again") { !session.connected && port != 1 }
        val stranger = phone(guestRadio, "ccc", MapStore())
        port.let { port = it }
        stranger.join(somewhere)
        until("stranger is turned away") { stranger.problem == Problem.UNREACHABLE }
        assertFalse(session.connected)
    }

    private fun TwoPhones.leaveWithoutSayingSo() {
        guestRadio.sockets.last().close()
        leave()
    }

    @Test fun `leaving tells the other phone`() = test { host, guest ->
        meet(host, guest)
        guest.leave()
        assertEquals(Stage.Off, guest.stage)
        until("host hears") { host.problem == Problem.LEFT }
        assertEquals(Stage.Choosing, host.stage)
        // And they can go again, the other way round, with the same seats.
        meet(guest.also { }, host)
        assertTrue(host.session!!.me != guest.session!!.me)
    }

    @Test fun `saved games fit whichever phone hosts`() = test { host, guest ->
        meet(host, guest)
        val seat = host.session!!.me
        host.session!!.play(host.session!!.match("four"), 3)
        until("move arrives") { guest.session!!.match("four").moves.size == 1 }
        host.leave()
        until("guest hears") { guest.problem == Problem.LEFT }
        meet(guest, host)
        assertEquals(seat, host.session!!.me)
        assertEquals(listOf(3), host.session!!.match("four").moves)
        assertTrue(guest.session!!.myTurn(guest.session!!.match("four")))
    }

    @Test fun `nobody there, or no permission`() = test { host, guest ->
        guest.join(somewhere)
        until("gives up") { guest.stage == Stage.Choosing && guest.problem == Problem.UNREACHABLE }
        hostRadio.allowed = false
        host.waitForPhone()
        until("refused") { host.problem == Problem.NOT_READY }
    }

    @Test fun `cancelling stops waiting`() = test { host, guest ->
        host.waitForPhone()
        until("host is listening") { port != 1 }
        host.leave()
        delay(200)
        guest.join(somewhere)
        until("nobody answers") { guest.problem == Problem.UNREACHABLE }
        assertEquals(Stage.Off, host.stage)
    }

    /** Something else entirely calls the waiting phone. */
    private suspend fun call(text: String): String = withContext(Dispatchers.IO) {
        Socket(InetAddress.getLoopbackAddress(), port).use {
            it.soTimeout = 5_000
            it.getOutputStream().write(text.toByteArray())
            it.getOutputStream().flush()
            try { it.getInputStream().bufferedReader().readText() } catch (_: IOException) { "" }
        }
    }

    @Test fun `other versions are told apart and junk is ignored`() = test { host, guest ->
        host.waitForPhone()
        until("host is listening") { port != 1 }
        for (junk in listOf("GET / HTTP/1.1\n", "\n", "hello\n", "hello 1 ../../x four\n", "x".repeat(150_000))) {
            val before = port
            call(junk)
            until("host listens again after ${junk.take(20)}") { port != before }
            assertEquals(Stage.Waiting, host.stage)
        }
        guest.join(somewhere)
        until("still works") { host.session?.connected == true }
        guest.leave()
        until("host hears") { host.problem == Problem.LEFT }
        port = 1
        host.waitForPhone()
        until("host is listening") { port != 1 }
        assertTrue(call("hello 2 zzz four\n").startsWith("hello $PROTOCOL aaa four,"))
        until("different version") { host.problem == Problem.DIFFERENT_VERSION }
    }
}
