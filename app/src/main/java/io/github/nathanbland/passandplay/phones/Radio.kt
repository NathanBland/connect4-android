package io.github.nathanbland.passandplay.phones

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

data class Phone(val name: String, val address: String)

/** Ways to reach another phone. Failures are [IOException]s, or [SecurityException]s without permission. */
interface Radio {
    /** What other phones see this one as. */
    val name: String?

    /** Nearby and paired phones; completes when the search is over. */
    fun scan(): Flow<List<Phone>>

    /** Waits for another phone to [dial] this one. */
    suspend fun listen(): Pipe

    suspend fun dial(phone: Phone): Pipe
}

/** An open connection that carries lines of text both ways. */
class Pipe(
    val peerName: String,
    private val input: InputStream,
    private val output: OutputStream,
    private val socket: Closeable,
) {
    private val outbox = Channel<String>(Channel.UNLIMITED)

    fun send(line: String) {
        outbox.trySend(line)
    }

    /** Closes once everything already sent has gone. */
    fun finish() {
        outbox.close()
    }

    /** Runs the connection, calling [onLine] here for each line, until either phone ends it. */
    suspend fun run(onLine: (String) -> Unit) = coroutineScope {
        val lines = Channel<String>(Channel.UNLIMITED)
        launch(Dispatchers.IO) {
            try {
                for (line in outbox) {
                    output.write("$line\n".toByteArray())
                    output.flush()
                }
                // Closing a Bluetooth socket throws away what is still on its way.
                delay(FLUSH_MILLIS)
            } catch (_: IOException) {
            } finally {
                close()
            }
        }
        launch(Dispatchers.IO) {
            try {
                while (true) lines.trySend(input.readLimitedLine() ?: break)
            } catch (_: IOException) {
            } finally {
                lines.close()
            }
        }
        try {
            for (line in lines) onLine(line)
        } finally {
            outbox.close()
            close()
        }
    }

    /** Ends the connection now. This is also what stops a blocked read or write. */
    fun close() {
        try {
            socket.close()
        } catch (_: IOException) {
        }
    }

    private companion object {
        const val FLUSH_MILLIS = 300L
    }
}

private const val MAX_LINE = 100_000

/** The next line, or null at the end. The length limit keeps a broken sender from filling memory. */
private fun InputStream.readLimitedLine(): String? {
    val line = ByteArrayOutputStream()
    while (true) {
        val byte = read() // Callers pass a buffered stream.
        if (byte < 0) return null
        if (byte == '\n'.code) return line.toString("UTF-8")
        if (line.size() == MAX_LINE) throw IOException("line too long")
        line.write(byte)
    }
}

/** Runs [block] off the main thread. Cancelling closes [socket], which is what makes blocking calls return. */
internal suspend fun <T> blocking(socket: Closeable, block: () -> T): T = coroutineScope {
    val result = async(Dispatchers.IO) { block() }
    try {
        result.await()
    } catch (e: CancellationException) {
        socket.close()
        throw e
    }
}
