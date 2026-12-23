package io.github.nathanbland.connect4

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            Connect4Theme {
                val model = viewModel<GameViewModel>()
                GameScreen(model.state, onDrop = model::drop, onNewGame = model::newGame)
            }
        }
    }
}
