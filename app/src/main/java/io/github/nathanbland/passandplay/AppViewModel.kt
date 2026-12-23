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

/** Holds one match per game, saved on the device so a long game can be finished another day. */
class AppViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val store = object : MatchStore {
        override fun get(id: String) = prefs.getString(id, null)
        override fun set(id: String, value: String) = prefs.edit { putString(id, value) }
    }

    val matches: List<Match<*>> = GAMES.map { it.match(store, SystemClock::uptimeMillis) }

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
