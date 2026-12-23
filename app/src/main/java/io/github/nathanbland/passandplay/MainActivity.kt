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
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                val model = viewModel<AppViewModel>()
                BackHandler(enabled = model.open != null) { model.open(null) }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    AnimatedContent(
                        targetState = model.open,
                        transitionSpec = {
                            // Zoom into a game, and back out to the list.
                            val from = if (targetState != null) 0.92f else 1.06f
                            val to = if (targetState != null) 1.06f else 0.92f
                            (fadeIn() + scaleIn(initialScale = from)) togetherWith
                                (fadeOut() + scaleOut(targetScale = to))
                        },
                        label = "screen",
                    ) { match ->
                        if (match == null) {
                            HomeScreen(model.matches, onOpen = model::open)
                        } else {
                            GameScreen(match, onBack = { model.open(null) })
                        }
                    }
                }
            }
        }
    }
}
