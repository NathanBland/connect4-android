@file:OptIn(ExperimentalWasmJsInterop::class)

package web

import io.github.nathanbland.passandplay.MatchStore
import kotlinx.browser.window

class NotAllowed : Exception()

private val PLACEHOLDER = Regex("%(?:(\\d+)\\$)?([sd%])")

/** The part of Java's `format` that the app's strings use. */
fun String.fill(vararg values: Any): String {
    var next = 0
    return PLACEHOLDER.replace(this) { match ->
        val (position, kind) = match.destructured
        if (kind == "%") "%" else values[position.toIntOrNull()?.minus(1) ?: next++].toString()
    }
}

private fun randomInt(): Int = js("crypto.getRandomValues(new Uint32Array(1))[0] >>> 1")

fun randomBelow(bound: Int): Int {
    // Values from the uneven end of the range would favor low numbers.
    val limit = Int.MAX_VALUE - Int.MAX_VALUE % bound
    while (true) randomInt().let { if (it < limit) return it % bound }
}

/** Keeps matches in the browser. Private windows may refuse, and then they last until the tab closes. */
class BrowserStore(private val name: String) : MatchStore {
    private val unsaved = mutableMapOf<String, String>()

    override fun get(id: String): String? = unsaved[id] ?: try {
        window.localStorage.getItem("$name/$id")
    } catch (_: Throwable) {
        null
    }

    override fun set(id: String, value: String) = try {
        window.localStorage.setItem("$name/$id", value)
        unsaved -= id
    } catch (_: Throwable) {
        unsaved[id] = value
    }
}
