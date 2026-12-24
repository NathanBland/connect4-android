// The browser's half of what Internet.kt and PeerJs.kt do in the Android app. Both sides must agree
// on the server, the address prefix, the message fields and the data channel's settings.
const SERVER = 'wss://0.peerjs.com/peerjs'
const STUN = ['stun:stun.l.google.com:19302', 'stun:stun.cloudflare.com:3478']
const PREFIX = 'pass-and-play-'
const OPEN_MILLIS = 15000
const CONNECT_MILLIS = 20000
const HEARTBEAT_MILLIS = 5000
const RETRY_MILLIS = 2000

/** Made by hand because crypto.randomUUID only exists on https pages. */
export function newId() {
    const hex = Array.from(crypto.getRandomValues(new Uint8Array(16)), b => b.toString(16).padStart(2, '0')).join('')
    return hex.replace(/^(.{8})(.{4})(.{4})(.{4})(.{12})$/, '$1-$2-$3-$4-$5')
}

const token = newId()

class Unreachable extends Error {}

/** Signs in to the PeerJS server as `id`. */
function signIn(id, signal) {
    return new Promise((resolve, reject) => {
        const query = new URLSearchParams({ key: 'peerjs', id, token, version: '1.5.5' })
        const socket = new WebSocket(`${SERVER}?${query}`)
        const line = {
            onMessage: null,
            onLost: null,
            send(type, dst, payload) {
                payload.type = 'data'
                if (type === 'OFFER') Object.assign(payload, { label: 'games', reliable: true, serialization: 'raw' })
                if (socket.readyState === WebSocket.OPEN) socket.send(JSON.stringify({ type, dst, payload }))
            },
            close() {
                clearTimeout(timeout)
                clearInterval(heartbeat)
                signal.removeEventListener('abort', line.close)
                socket.close()
            },
        }
        const fail = () => {
            line.close()
            reject(new Unreachable('NO_INTERNET'))
            line.onLost?.()
        }
        const timeout = setTimeout(fail, OPEN_MILLIS)
        const heartbeat = setInterval(() => {
            if (socket.readyState === WebSocket.OPEN) socket.send('{"type":"HEARTBEAT"}')
        }, HEARTBEAT_MILLIS)
        signal.addEventListener('abort', line.close)
        socket.onclose = fail
        socket.onmessage = ({ data }) => {
            let message
            try { message = JSON.parse(data) } catch { return }
            if (message.type === 'OPEN') {
                clearTimeout(timeout)
                resolve(line)
            } else if (message.type === 'ID-TAKEN') {
                fail()
            } else {
                line.onMessage?.(message)
            }
        }
    })
}

/** Makes one connection to `peer`, answering its `offer` if there is one. */
function call(line, peer, id, offer, signal, route) {
    return new Promise((resolve, reject) => {
        const connection = new RTCPeerConnection({ iceServers: STUN.map(urls => ({ urls })) })
        const channel = connection.createDataChannel('games', { negotiated: true, id: 0 })
        channel.binaryType = 'arraybuffer'
        const send = (type, body) => line.send(type, peer, { connectionId: id, ...body })
        const fail = why => {
            finish()
            connection.close()
            reject(new Unreachable(why))
        }
        const abort = () => fail('NO_ROUTE')
        const finish = () => {
            clearTimeout(timeout)
            signal.removeEventListener('abort', abort)
            line.onLost = null
            delete route[id]
        }
        const timeout = setTimeout(abort, CONNECT_MILLIS)
        signal.addEventListener('abort', abort)
        line.onLost = () => fail('NO_INTERNET')
        connection.onicecandidate = ({ candidate }) => {
            // The Android app has no use for the empty one that marks the end.
            if (candidate?.candidate) send('CANDIDATE', { candidate: candidate.toJSON() })
        }
        connection.onconnectionstatechange = () => { if (connection.connectionState === 'failed') abort() }
        channel.onopen = () => { finish(); resolve({ connection, channel }) }

        // One at a time and in order, since a candidate can't be used before the description it belongs to.
        let work = Promise.resolve()
        const then = step => { work = work.then(step).catch(abort) }
        const describe = async type => {
            const description = type === 'OFFER' ? await connection.createOffer() : await connection.createAnswer()
            await connection.setLocalDescription(description)
            send(type, { sdp: { type: description.type, sdp: description.sdp } })
        }
        route[id] = ({ type, src, payload }) => {
            if (type === 'EXPIRE' && !offer) fail('NO_SUCH_CODE')
            else if (src !== peer) return
            else if (type === 'ANSWER' && !offer) then(() => connection.setRemoteDescription(payload.sdp))
            else if (type === 'CANDIDATE' && payload.candidate) {
                then(() => connection.addIceCandidate(payload.candidate).catch(() => {}))
            }
        }
        if (offer) then(() => connection.setRemoteDescription(offer.payload.sdp).then(() => describe('ANSWER')))
        else then(() => describe('OFFER'))
    })
}

/** Carries lines of text both ways over an open data channel. */
function pipe({ connection, channel }, onOpen) {
    let rest = ''
    let ended = false
    const waiting = []
    const handler = { onLine: null, onEnd: null }
    const end = () => {
        if (ended) return
        ended = true
        connection.close()
        handler.onEnd?.()
    }
    channel.onmessage = ({ data }) => {
        const lines = (rest + (typeof data === 'string' ? data : new TextDecoder().decode(data))).split('\n')
        rest = lines.pop()
        if (rest.length > 100000) return end()
        for (const text of lines) handler.onLine ? handler.onLine(text) : waiting.push(text)
    }
    channel.onclose = end
    connection.onconnectionstatechange = () => {
        if (['disconnected', 'failed', 'closed'].includes(connection.connectionState)) end()
    }
    onOpen({
        start(onLine, onEnd) {
            Object.assign(handler, { onLine, onEnd })
            waiting.splice(0).forEach(onLine)
            if (ended) onEnd()
        },
        send(text) { if (channel.readyState === 'open') channel.send(text + '\n') },
        close: end,
    })
}

const pause = millis => new Promise(resolve => setTimeout(resolve, millis))

function run(work, onOpen, onFail) {
    const abort = new AbortController()
    work(abort.signal).then(
        found => abort.signal.aborted ? found.connection.close() : pipe(found, onOpen),
        error => { if (!abort.signal.aborted) onFail(error instanceof Unreachable ? error.message : 'NO_ROUTE') },
    )
    return () => abort.abort()
}

/** Waits for another phone to `dial` the same code. Returns a function that stops waiting. */
export function listen(code, onOpen, onFail) {
    return run(async signal => {
        let reached = false
        while (true) {
            try {
                const line = await signIn(PREFIX + code.toLowerCase(), signal)
                reached = true
                try {
                    return await answer(line, signal)
                } finally {
                    line.close()
                }
            } catch (error) {
                if (!reached || signal.aborted) throw error
                await pause(RETRY_MILLIS)
            }
        }
    }, onOpen, onFail)
}

/** The first caller to get through. One that doesn't may try again. */
function answer(line, signal) {
    return new Promise((resolve, reject) => {
        const route = {}
        let busy = false
        const lost = () => reject(new Unreachable('NO_INTERNET'))
        line.onLost = lost
        signal.addEventListener('abort', lost, { once: true })
        line.onMessage = message => {
            const id = message.payload?.connectionId
            if (message.type !== 'OFFER') return route[id]?.(message)
            if (busy || !id) return
            busy = true
            call(line, message.src, id, message, signal, route).then(resolve, error => {
                if (error.message === 'NO_INTERNET') return reject(error)
                busy = false
                line.onLost = lost
            })
        }
    })
}

/** Joins whoever is waiting with the code. Returns a function that gives up. */
export function dial(code, onOpen, onFail) {
    return run(async signal => {
        const line = await signIn(PREFIX + newId(), signal)
        const route = {}
        const id = newId()
        // An EXPIRE names no connection, but there is only one it could be about.
        line.onMessage = message => route[message.type === 'EXPIRE' ? id : message.payload?.connectionId]?.(message)
        try {
            return await call(line, PREFIX + code.toLowerCase(), id, null, signal, route)
        } finally {
            line.close()
        }
    }, onOpen, onFail)
}
