@file:OptIn(ExperimentalWasmJsInterop::class)

package web

import io.github.nathanbland.passandplay.phones.Internet
import io.github.nathanbland.passandplay.phones.Phone
import io.github.nathanbland.passandplay.phones.Pipe
import io.github.nathanbland.passandplay.phones.Problem
import io.github.nathanbland.passandplay.phones.Radio
import io.github.nathanbland.passandplay.phones.Unreachable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Reaches the Android app, or another browser, by code. The work is done in connect.mjs. */
object WebInternet : Internet {
    override suspend fun listen(code: String) = open { onOpen, onFail -> listen(code, onOpen, onFail) }
    override suspend fun dial(code: String) = open { onOpen, onFail -> dial(code, onOpen, onFail) }

    private suspend fun open(start: ((JsPipe) -> Unit, (String) -> Unit) -> () -> Unit): Pipe =
        suspendCancellableCoroutine { waiting ->
            val stop = start(
                { pipe -> if (waiting.isActive) waiting.resume(WebPipe(pipe)) else pipe.close() },
                { why ->
                    val problem = Problem.entries.find { it.name == why } ?: Problem.NO_ROUTE
                    if (waiting.isActive) waiting.resumeWithException(Unreachable(problem))
                },
            )
            waiting.invokeOnCancellation { stop() }
        }
}

private class WebPipe(private val pipe: JsPipe) : Pipe {
    override val peerName = "your friend"
    private val outbox = Channel<String>(Channel.UNLIMITED)

    override fun send(line: String) {
        outbox.trySend(line)
    }

    override fun finish() {
        outbox.close()
    }

    override suspend fun run(onLine: (String) -> Unit) = coroutineScope {
        val lines = Channel<String>(Channel.UNLIMITED)
        pipe.start({ lines.trySend(it) }, { lines.close() })
        val sender = launch {
            for (line in outbox) pipe.send(line)
            delay(FLUSH_MILLIS)
            close()
        }
        try {
            for (line in lines) onLine(line)
        } finally {
            sender.cancel()
            outbox.close()
            close()
        }
    }

    override fun close() = pipe.close()

    private companion object {
        const val FLUSH_MILLIS = 300L
    }
}

/** Browsers can't use the kind of Bluetooth that the Android app does. */
object NoRadio : Radio {
    override val name: String? = null
    override fun scan(): Flow<List<Phone>> = emptyFlow()
    override suspend fun listen(): Pipe = throw NotAllowed()
    override suspend fun dial(phone: Phone): Pipe = throw NotAllowed()
}
