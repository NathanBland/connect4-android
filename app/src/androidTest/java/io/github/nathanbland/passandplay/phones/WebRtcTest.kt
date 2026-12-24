package io.github.nathanbland.passandplay.phones

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.ConcurrentHashMap

/** Real WebRTC connections within one device, introduced by a pretend switchboard. */
@RunWith(AndroidJUnit4::class)
class WebRtcTest {
    private class LocalSwitchboard : Switchboard {
        val lines = ConcurrentHashMap<String, LocalLine>()
        var garbled = false

        override suspend fun connect(id: String, token: String) = LocalLine(id).also { lines[id] = it }

        inner class LocalLine(private val id: String) : Switchboard.Line {
            val inbox = Channel<Switchboard.Message>(Channel.UNLIMITED)

            override fun send(type: String, to: String, payload: JSONObject) {
                val there = lines[to]
                when {
                    there == null -> inbox.trySend(Switchboard.Message("EXPIRE", to, JSONObject()))
                    garbled -> there.inbox.trySend(Switchboard.Message(type, id, JSONObject().put("sdp", "?")))
                    else -> there.inbox.trySend(Switchboard.Message(type, id, JSONObject(payload.toString())))
                }
            }

            override suspend fun receive() = inbox.receive()
            override fun close() { lines.remove(id, this) }
        }
    }

    private val switchboard = LocalSwitchboard()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val host = WebRtc(context, switchboard)
    private val guest = WebRtc(context, switchboard)

    private fun test(block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) =
        runBlocking { withTimeout(40_000) { block() } }

    private suspend fun waitForHost() {
        while (switchboard.lines.isEmpty()) delay(5)
    }

    @Test fun linesCrossBothWaysAndEndingIsNoticed() = test {
        // Twice, as after a dropped connection.
        repeat(2) {
            val waiting = async { host.listen("ABC234") }
            waitForHost()
            val there = guest.dial("ABC234")
            val here = waiting.await()
            val long = "x".repeat(50_000)
            val heard = mutableListOf<String>()
            val answers = mutableListOf<String>()
            val hosting = launch { here.run { line -> heard += line; here.send("got ${line.length}") } }
            for (i in 1..100) there.send("move $i")
            there.send(long)
            there.run { line ->
                answers += line
                if (answers.size == 101) there.finish()
            }
            hosting.join()
            assertEquals((1..100).map { "move $it" } + long, heard)
            assertEquals("got 50000", answers.last())
        }
    }

    @Test fun wrongCodeSaysSo() = test {
        val waiting = launch { host.listen("ABC234") }
        waitForHost()
        try {
            guest.dial("ABC235")
            fail("connected to nobody")
        } catch (e: Unreachable) {
            assertEquals(Problem.NO_SUCH_CODE, e.why)
        }
        waiting.cancel()
    }

    @Test fun nonsenseDoesNotStopTheHostFromWaiting() = test {
        val waiting = async { host.listen("ABC234") }
        waitForHost()
        switchboard.garbled = true
        val line = switchboard.connect("stranger", "")
        for (type in listOf("OFFER", "CANDIDATE", "?", "OFFER")) line.send(type, "pass-and-play-abc234", JSONObject())
        delay(500)
        switchboard.garbled = false
        val there = guest.dial("ABC234")
        waiting.await().close()
        there.close()
    }
}
