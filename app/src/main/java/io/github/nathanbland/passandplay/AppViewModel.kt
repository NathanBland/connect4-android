package io.github.nathanbland.passandplay

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import io.github.nathanbland.passandplay.phones.BluetoothRadio
import io.github.nathanbland.passandplay.phones.PeerJs
import io.github.nathanbland.passandplay.phones.TwoPhones
import io.github.nathanbland.passandplay.phones.WebRtc
import java.util.UUID

/** Holds one match per game, saved on the device so a long game can be finished another day. */
class AppViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private inner class PrefsStore(name: String) : MatchStore {
        private val prefs = getApplication<Application>().getSharedPreferences(name, Context.MODE_PRIVATE)
        override fun get(id: String) = prefs.getString(id, null)
        override fun set(id: String, value: String) = prefs.edit { putString(id, value) }
    }

    private val store = PrefsStore(PREFS)
    val matches: List<Match<*>> = GAMES.map { it.match(store, SystemClock::uptimeMillis) }

    private val radio = BluetoothRadio(app)
    val canUseBluetooth: Boolean get() = radio.isSupported
    val canUseInternet: Boolean get() = WebRtc.isSupported

    /** The optional games with another phone, saved apart from the ones on this phone. */
    val twoPhones = TwoPhones(
        radio, WebRtc(app, PeerJs()), GAMES, PrefsStore("two_phones"), SystemClock::uptimeMillis, ::phoneId, viewModelScope,
    )

    /** A random name for this phone, made the first time it is needed. */
    private fun phoneId(): String {
        val prefs = getApplication<Application>().getSharedPreferences("phone", Context.MODE_PRIVATE)
        return prefs.getString("id", null) ?: UUID.randomUUID().toString().also { prefs.edit { putString("id", it) } }
    }

    /** The match on screen, or null for the home screen. */
    var open by mutableStateOf(matches.find { it.info.id == saved.get<String>(KEY_OPEN) })
        private set

    fun open(match: Match<*>?) {
        open = match
        saved[KEY_OPEN] = match?.info?.id
    }

    companion object {
        const val PREFS = "matches"
        private const val KEY_OPEN = "open"
    }
}
