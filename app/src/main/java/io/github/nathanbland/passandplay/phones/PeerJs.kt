package io.github.nathanbland.passandplay.phones

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** The free public server of the PeerJS project, which any app may use to introduce its users. */
class PeerJs(private val server: String = "https://0.peerjs.com/peerjs") : Switchboard {
    private val client by lazy {
        // Pinging notices a connection that died while the app was in the background.
        OkHttpClient.Builder().pingInterval(PING_SECONDS, TimeUnit.SECONDS).build()
    }

    override suspend fun connect(id: String, token: String): Switchboard.Line {
        val url = server.toHttpUrl().newBuilder()
            .addQueryParameter("key", "peerjs")
            .addQueryParameter("id", id)
            .addQueryParameter("token", token)
            .addQueryParameter("version", "1.5.5")
            .build()
        val line = PeerJsLine()
        line.socket = client.newWebSocket(Request.Builder().url(url).build(), line)
        var open = false
        try {
            open = withTimeoutOrNull(OPEN_MILLIS) { line.receive().type == "OPEN" } == true
            if (!open) throw Unreachable(Problem.NO_INTERNET)
        } finally {
            if (!open) line.close()
        }
        line.keepAlive()
        return line
    }

    private class PeerJsLine : WebSocketListener(), Switchboard.Line {
        lateinit var socket: WebSocket
        private val messages = Channel<Switchboard.Message>(Channel.UNLIMITED)
        private val scope = CoroutineScope(Dispatchers.Default)

        /** The server drops anyone it hasn't heard from in a while. */
        fun keepAlive() {
            scope.launch {
                while (true) {
                    delay(HEARTBEAT_MILLIS)
                    socket.send("""{"type":"HEARTBEAT"}""")
                }
            }
        }

        override fun send(type: String, to: String, payload: JSONObject) {
            // The server hangs up on messages without the fields that PeerJS itself sends.
            payload.put("type", "data")
            if (type == "OFFER") payload.put("label", "games").put("reliable", true).put("serialization", "raw")
            socket.send(JSONObject().put("type", type).put("dst", to).put("payload", payload).toString())
        }

        override suspend fun receive(): Switchboard.Message = try {
            messages.receive()
        } catch (_: ClosedReceiveChannelException) {
            throw Unreachable(Problem.NO_INTERNET)
        }

        override fun close() {
            scope.cancel()
            messages.close()
            socket.close(NORMAL, null)
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val json = try {
                JSONObject(text)
            } catch (_: JSONException) {
                return
            }
            val payload = json.optJSONObject("payload") ?: JSONObject()
            messages.trySend(Switchboard.Message(json.optString("type"), json.optString("src"), payload))
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) = close()

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = close()
    }

    private companion object {
        const val PING_SECONDS = 10L
        const val OPEN_MILLIS = 15_000L
        const val HEARTBEAT_MILLIS = 5_000L
        const val NORMAL = 1000
    }
}
