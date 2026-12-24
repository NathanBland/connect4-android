@file:OptIn(ExperimentalWasmJsInterop::class)

package web

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.ComposeViewport
import io.github.nathanbland.passandplay.GAMES
import io.github.nathanbland.passandplay.GameScreen
import io.github.nathanbland.passandplay.HomeScreen
import io.github.nathanbland.passandplay.Match
import io.github.nathanbland.passandplay.phones.Stage
import io.github.nathanbland.passandplay.phones.TwoPhones
import kotlinx.browser.document
import kotlinx.browser.window
import kotlin.time.TimeSource

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    document.getElementById("loading")?.remove()
    listenForBack()
    ComposeViewport { App() }
}

private val started = TimeSource.Monotonic.markNow()
private fun now() = started.elapsedNow().inWholeMilliseconds

private fun phoneId(): String {
    val store = BrowserStore("phone")
    return store["id"] ?: newId().also { store["id"] = it }
}

@Composable
private fun App() {
    val scope = rememberCoroutineScope()
    val matches = remember { BrowserStore("matches").let { store -> GAMES.map { it.match(store, ::now) } } }
    val phones = remember { TwoPhones(NoRadio, WebInternet, GAMES, BrowserStore("two_phones"), ::now, ::phoneId, scope) }
    var open by remember { mutableStateOf<Match<*>?>(null) }
    val colors = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFFB3C5FF), onPrimary = Color(0xFF002B75))
    else lightColorScheme(primary = Color(0xFF2456C8))

    MaterialTheme(colors) {
        Surface(Modifier.fillMaxSize()) {
            val session = (phones.stage as? Stage.Playing)?.session
            val remote = session?.open
            val shared = open
            val closeGame = { if (session != null) session.closeMatch() else open = null }
            when {
                remote != null -> {
                    BackHandler(closeGame)
                    GameScreen(remote, session, closeGame)
                }
                phones.stage != Stage.Off -> ConnectScreen(phones)
                shared != null -> {
                    BackHandler(closeGame)
                    GameScreen(shared, null, closeGame)
                }
                else -> HomeScreen(matches, { open = it }, phones::open)
            }
            if (session != null) FavorDialog(session)
        }
    }
}

/** What the back button would do, innermost last. Only that one is called. */
private val backs = mutableListOf<() -> Unit>()

/** Makes the browser's back button, or a back swipe, do [onBack] instead of leaving the page. */
@Composable
fun BackHandler(onBack: () -> Unit) {
    val latest by rememberUpdatedState(onBack)
    DisposableEffect(Unit) {
        val back = { latest() }
        if (backs.isEmpty()) holdPage()
        backs += back
        onDispose { backs -= back }
    }
}

/** Adds a history entry for the back button to use up, unless there is one. */
private fun holdPage() {
    if (window.history.state == null) window.history.pushState("inside".toJsString(), "")
}

private fun listenForBack() = window.addEventListener("popstate") {
    val back = backs.lastOrNull()
    if (back != null) {
        holdPage()
        back()
    }
}
