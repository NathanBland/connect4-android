package io.github.nathanbland.passandplay.phones

import android.content.Context
import android.os.Build
import io.github.nathanbland.passandplay.R
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Reaches another phone anywhere, by a code that one player gives the other. */
interface Internet {
    /** Waits for another phone to [dial] the same [code]. */
    suspend fun listen(code: String): Pipe

    suspend fun dial(code: String): Pipe
}

/** Introduces phones to each other, so that they can then connect directly. */
interface Switchboard {
    /** Signs in as [id]. Signing in again with the same [token] takes over from a lost connection. */
    suspend fun connect(id: String, token: String): Line

    interface Line : Closeable {
        fun send(type: String, to: String, payload: JSONObject)

        /** The next message. Fails with [Problem.NO_INTERNET] once the connection is gone. */
        suspend fun receive(): Message
    }

    data class Message(val type: String, val from: String, val payload: JSONObject)
}

/** Direct, encrypted connections over WebRTC. The switchboard never sees the games. */
class WebRtc(private val context: Context, private val switchboard: Switchboard) : Internet {
    private val token = UUID.randomUUID().toString()

    private val factory by lazy {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context.applicationContext).createInitializationOptions(),
        )
        PeerConnectionFactory.builder().createPeerConnectionFactory()
    }

    override suspend fun listen(code: String): Pipe {
        var reached = false
        while (true) {
            try {
                switchboard.connect(address(code), token).use { line ->
                    reached = true
                    while (true) {
                        val offer = line.receive()
                        if (offer.type != OFFER) continue
                        try {
                            return call(line, offer.from, offer.payload.optString(CALL), offer)
                        } catch (e: Unreachable) {
                            // That caller didn't get through. Another try, or another caller, still might.
                            if (e.why == Problem.NO_INTERNET) throw e
                        }
                    }
                }
            } catch (e: Unreachable) {
                if (!reached) throw e
                delay(RETRY_MILLIS)
            }
        }
    }

    override suspend fun dial(code: String): Pipe =
        switchboard.connect("$PREFIX${UUID.randomUUID()}", token).use { line ->
            call(line, address(code), UUID.randomUUID().toString(), null)
        }

    private fun address(code: String) = PREFIX + code.lowercase()

    private sealed interface Event {
        class Candidate(val candidate: IceCandidate) : Event
        data object Open : Event
        data object Lost : Event
    }

    /** Makes one connection to [peer], answering its [offer] if there is one. */
    private suspend fun call(line: Switchboard.Line, peer: String, id: String, offer: Switchboard.Message?): Pipe {
        val events = Channel<Any>(Channel.UNLIMITED)
        val connection = Connection(factory) { events.trySend(it) }
        var done = false
        try {
            withTimeoutOrNull(CONNECT_MILLIS) {
                fun send(type: String, name: String, value: JSONObject) =
                    line.send(type, peer, JSONObject().put(CALL, id).put(name, value))

                if (offer == null) {
                    send(OFFER, SDP, connection.describe { createOffer(it, MediaConstraints()) }.toJson())
                } else {
                    connection.accept(offer.payload.sdp(SessionDescription.Type.OFFER))
                    send(ANSWER, SDP, connection.describe { createAnswer(it, MediaConstraints()) }.toJson())
                }
                merge(line, events) { event ->
                    when (event) {
                        is Event.Candidate -> send(CANDIDATE, CANDIDATE_BODY, event.candidate.toJson())
                        Event.Lost -> throw Unreachable(Problem.NO_ROUTE)
                        Event.Open -> done = true
                        is Switchboard.Message -> when {
                            // The switchboard gave up on finding the other phone.
                            event.type == EXPIRE && offer == null -> throw Unreachable(Problem.NO_SUCH_CODE)
                            event.from != peer || event.payload.optString(CALL) != id -> {}
                            event.type == ANSWER && offer == null ->
                                connection.accept(event.payload.sdp(SessionDescription.Type.ANSWER))
                            event.type == CANDIDATE -> event.payload.optJSONObject(CANDIDATE_BODY)?.let {
                                connection.addCandidate(
                                    IceCandidate(it.optString("sdpMid"), it.optInt("sdpMLineIndex"), it.optString("candidate")),
                                )
                            }
                        }
                    }
                    !done
                }
            }
            if (!done) throw Unreachable(Problem.NO_ROUTE)
            return Pipe(context.getString(R.string.phones_friend), connection.input, connection.output, connection)
        } finally {
            if (!done) connection.close()
        }
    }

    /** Handles whichever comes next until [handle] returns false. */
    private suspend fun merge(line: Switchboard.Line, events: Channel<Any>, handle: suspend (Any) -> Boolean) =
        coroutineScope {
            val reader = launch {
                try {
                    while (true) events.send(line.receive())
                } catch (e: Unreachable) {
                    events.send(e)
                }
            }
            try {
                for (event in events) {
                    if (event is Unreachable) throw event
                    if (!handle(event)) break
                }
            } finally {
                reader.cancel()
            }
        }

    private fun SessionDescription.toJson() = JSONObject().put("type", type.canonicalForm()).put("sdp", description)

    private fun JSONObject.sdp(type: SessionDescription.Type) =
        SessionDescription(type, optJSONObject(SDP)?.optString("sdp").orEmpty())

    private fun IceCandidate.toJson() =
        JSONObject().put("candidate", sdp).put("sdpMid", sdpMid).put("sdpMLineIndex", sdpMLineIndex)

    /** A connection with a single channel, usable as a pair of streams. */
    private class Connection(factory: PeerConnectionFactory, private val onEvent: (Event) -> Unit) :
        Closeable, PeerConnection.Observer, DataChannel.Observer {
        val input = Inbox()
        private val peer = factory.createPeerConnection(
            PeerConnection.RTCConfiguration(
                STUN.map { PeerConnection.IceServer.builder(it).createIceServer() },
            ).apply { sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN },
            this,
        ) ?: throw Unreachable(Problem.NO_ROUTE)

        // Both sides create the same channel, so neither has to wait to be told of it.
        private val channel = peer.createDataChannel("games", DataChannel.Init().apply { negotiated = true; id = 0 })
        private var closed = false

        init {
            channel.registerObserver(this)
        }

        val output = object : OutputStream() {
            override fun write(byte: Int) = write(byteArrayOf(byte.toByte()))
            override fun write(bytes: ByteArray, offset: Int, length: Int) = synchronized(this@Connection) {
                val message = DataChannel.Buffer(ByteBuffer.wrap(bytes, offset, length).slice(), false)
                if (closed || !channel.send(message)) throw IOException("connection closed")
            }
        }

        /** Creates a description of this end and starts using it. */
        suspend fun describe(create: PeerConnection.(SdpObserver) -> Unit): SessionDescription {
            val description = sdp { peer.create(it) }!!
            sdp { peer.setLocalDescription(it, description) }
            return description
        }

        suspend fun accept(remote: SessionDescription) {
            sdp { peer.setRemoteDescription(it, remote) }
        }

        fun addCandidate(candidate: IceCandidate) {
            peer.addIceCandidate(candidate)
        }

        private suspend fun sdp(start: (SdpObserver) -> Unit): SessionDescription? = suspendCancellableCoroutine { waiting ->
            start(object : SdpObserver {
                override fun onCreateSuccess(description: SessionDescription) = waiting.resume(description)
                override fun onSetSuccess() = waiting.resume(null)
                override fun onCreateFailure(error: String?) = waiting.resumeWithException(Unreachable(Problem.NO_ROUTE))
                override fun onSetFailure(error: String?) = waiting.resumeWithException(Unreachable(Problem.NO_ROUTE))
            })
        }

        override fun close() {
            synchronized(this) {
                if (closed) return
                closed = true
            }
            input.end()
            // Closing waits for WebRTC's own thread, which may be the one calling.
            thread(name = "webrtc-close") {
                channel.unregisterObserver()
                channel.close()
                peer.close()
                channel.dispose()
                peer.dispose()
            }
        }

        override fun onMessage(buffer: DataChannel.Buffer) {
            val bytes = ByteArray(buffer.data.remaining())
            buffer.data.get(bytes)
            if (!input.add(bytes)) close()
        }

        override fun onStateChange() = when (channel.state()) {
            DataChannel.State.OPEN -> onEvent(Event.Open)
            DataChannel.State.CLOSING, DataChannel.State.CLOSED -> lost()
            else -> {}
        }

        override fun onConnectionChange(state: PeerConnection.PeerConnectionState) = when (state) {
            // Starting over is quicker than waiting to see whether the old route comes back.
            PeerConnection.PeerConnectionState.DISCONNECTED, PeerConnection.PeerConnectionState.FAILED -> lost()
            else -> {}
        }

        private fun lost() {
            input.end()
            onEvent(Event.Lost)
        }

        override fun onIceCandidate(candidate: IceCandidate) = onEvent(Event.Candidate(candidate))
        override fun onBufferedAmountChange(previous: Long) {}
        override fun onSignalingChange(state: PeerConnection.SignalingState) {}
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {}
        override fun onIceConnectionReceivingChange(receiving: Boolean) {}
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {}
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) {}
        override fun onAddStream(stream: MediaStream) {}
        override fun onRemoveStream(stream: MediaStream) {}
        override fun onDataChannel(channel: DataChannel) {}
        override fun onRenegotiationNeeded() {}
    }

    companion object {
        /** The library is only packed for ARM, which is nearly every phone, to keep the download small. */
        val isSupported: Boolean get() = Build.SUPPORTED_ABIS.firstOrNull()?.startsWith("arm") == true

        /** These only tell a phone its own public address. */
        private val STUN = listOf("stun:stun.l.google.com:19302", "stun:stun.cloudflare.com:3478")
        private const val PREFIX = "pass-and-play-"
        private const val OFFER = "OFFER"
        private const val ANSWER = "ANSWER"
        private const val CANDIDATE = "CANDIDATE"
        private const val EXPIRE = "EXPIRE"
        private const val CALL = "connectionId"
        private const val SDP = "sdp"
        private const val CANDIDATE_BODY = "candidate"
        private const val CONNECT_MILLIS = 20_000L
        private const val RETRY_MILLIS = 2_000L
    }
}

/** Received bytes waiting to be read. */
private class Inbox : InputStream() {
    private val queue = LinkedBlockingQueue<ByteArray>()
    private val waiting = AtomicInteger()
    private var current = END
    private var position = 0
    private var ended = false

    /** False if the other phone is sending more than this one can keep up with. */
    fun add(bytes: ByteArray): Boolean {
        if (bytes.isNotEmpty()) queue.add(bytes)
        return waiting.addAndGet(bytes.size) <= MAX_WAITING
    }

    fun end() {
        queue.add(END)
    }

    override fun read(): Int {
        while (position == current.size) {
            if (ended) return -1
            current = queue.take()
            position = 0
            if (current.isEmpty()) ended = true
            waiting.addAndGet(-current.size)
        }
        return current[position++].toInt() and 0xff
    }

    private companion object {
        val END = ByteArray(0)
        const val MAX_WAITING = 1_000_000
    }
}
