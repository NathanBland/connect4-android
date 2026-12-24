@file:Suppress("PackageDirectoryMismatch", "UnusedReceiverParameter")

package io.github.nathanbland.passandplay.phones

import java.util.Locale
import kotlinx.coroutines.flow.Flow

internal typealias SecurityException = web.NotAllowed

@Suppress("FunctionName")
internal fun String(chars: CharArray): String = chars.concatToString()

internal fun String.uppercase(locale: Locale): String = uppercase()

// The same shapes as in Radio.kt and Internet.kt, without Java's streams.

data class Phone(val name: String, val address: String)

interface Radio {
    val name: String?
    fun scan(): Flow<List<Phone>>
    suspend fun listen(): Pipe
    suspend fun dial(phone: Phone): Pipe
}

interface Internet {
    suspend fun listen(code: String): Pipe
    suspend fun dial(code: String): Pipe
}

interface Pipe {
    val peerName: String
    fun send(line: String)
    fun finish()
    suspend fun run(onLine: (String) -> Unit)
    fun close()
}
