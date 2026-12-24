package io.github.nathanbland.passandplay

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.nathanbland.passandplay.phones.FavorDialog
import io.github.nathanbland.passandplay.phones.Session
import io.github.nathanbland.passandplay.phones.Stage
import io.github.nathanbland.passandplay.phones.TwoPhonesScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) { App(viewModel()) }
            }
        }
    }
}

private sealed interface Screen {
    data object Home : Screen
    data class Game(val match: Match<*>, val session: Session?) : Screen
    data object Phones : Screen
}

@Composable
private fun App(model: AppViewModel) {
    val phones = model.twoPhones
    val session = (phones.stage as? Stage.Playing)?.session
    val shared = model.open
    val remote = session?.open
    val screen = when {
        remote != null -> Screen.Game(remote, session)
        phones.stage != Stage.Off -> Screen.Phones
        shared != null -> Screen.Game(shared, null)
        else -> Screen.Home
    }
    val closeGame = { if (session != null) session.closeMatch() else model.open(null) }
    BackHandler(enabled = screen is Screen.Game, onBack = closeGame)
    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            // Zoom into a game or the two-phone screens, and back out to the list.
            val inward = targetState is Screen.Game || initialState == Screen.Home
            val from = if (inward) 0.92f else 1.06f
            val to = if (inward) 1.06f else 0.92f
            (fadeIn() + scaleIn(initialScale = from)) togetherWith (fadeOut() + scaleOut(targetScale = to))
        },
        label = "screen",
    ) { shown ->
        when (shown) {
            Screen.Home -> HomeScreen(
                model.matches,
                onOpen = model::open,
                onTwoPhones = if (model.canUseBluetooth || model.canUseInternet) phones::open else null,
            )
            is Screen.Game -> GameScreen(shown.match, shown.session, onBack = closeGame)
            Screen.Phones -> TwoPhonesScreen(phones, model.canUseBluetooth, model.canUseInternet)
        }
    }
    if (session != null) FavorDialog(session)
}
