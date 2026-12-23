package io.github.nathanbland.connect4

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@get:StringRes
val Player.label: Int get() = if (this == Player.RED) R.string.red else R.string.yellow

@Composable
fun GameScreen(state: MatchState, onDrop: (Int) -> Boolean, onNewGame: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    val board = @Composable { modifier: Modifier ->
        Board(
            state = state,
            onDrop = { if (onDrop(it)) haptics.performHapticFeedback(HapticFeedbackType.ContextClick) },
            modifier = modifier.aspectRatio(COLUMNS / ROWS.toFloat()).testTag("board"),
        )
    }
    val newGame = @Composable {
        NewGameButton(state.game) {
            // Finishing a game needs no confirmation; throwing one away does.
            if (state.game.isOver) onNewGame() else confirming = true
        }
    }

    Surface(Modifier.fillMaxSize().testTag("screen"), color = MaterialTheme.colorScheme.surface) {
        BoxWithConstraints(Modifier.safeDrawingPadding().padding(16.dp), Alignment.Center) {
            if (maxWidth > maxHeight) {
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1.6f, fill = false), Alignment.Center) { board(Modifier) }
                    Column(
                        Modifier.weight(1f).widthIn(max = 360.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Status(state.game)
                        PlayerCard(Player.RED, state, Modifier.fillMaxWidth())
                        PlayerCard(Player.YELLOW, state, Modifier.fillMaxWidth())
                        newGame()
                    }
                }
            } else {
                // On short windows the button moves up beside the status to leave room for the board.
                val compact = maxHeight < 560.dp
                Column(
                    Modifier.fillMaxHeight().widthIn(max = 720.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 20.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (compact) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Status(state.game, Modifier.weight(1f))
                            newGame()
                        }
                    } else {
                        Status(state.game)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PlayerCard(Player.RED, state, Modifier.weight(1f))
                        PlayerCard(Player.YELLOW, state, Modifier.weight(1f))
                    }
                    Box(Modifier.weight(1f, fill = false), Alignment.Center) { board(Modifier) }
                    if (!compact) newGame()
                }
            }
        }
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.confirm_title)) },
            text = { Text(stringResource(R.string.confirm_text)) },
            confirmButton = {
                TextButton(onClick = { confirming = false; onNewGame() }) {
                    Text(stringResource(R.string.confirm_yes))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.confirm_no)) }
            },
        )
    }
}

@Composable
private fun Status(game: Game, modifier: Modifier = Modifier) {
    val text = when (val outcome = game.outcome) {
        Outcome.InProgress -> stringResource(R.string.turn, stringResource(game.nextPlayer.label))
        Outcome.Draw -> stringResource(R.string.draw)
        is Outcome.Win -> stringResource(R.string.wins, stringResource(outcome.player.label))
    }
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (fadeIn(tween(200)) + slideInVertically { it / 2 }) togetherWith
                (fadeOut(tween(120)) + slideOutVertically { -it / 2 })
        },
        contentAlignment = Alignment.Center,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite; heading() },
        label = "status",
    ) {
        FittedText(it, MaterialTheme.typography.headlineMedium)
    }
}

/** A player's disc, name and win count; highlighted on their turn and when they win. */
@Composable
private fun PlayerCard(player: Player, state: MatchState, modifier: Modifier) {
    val outcome = state.game.outcome
    val active = when (outcome) {
        Outcome.InProgress -> state.game.nextPlayer == player
        Outcome.Draw -> false
        is Outcome.Win -> outcome.player == player
    }
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (active) colors.primaryContainer else colors.surfaceContainer, label = "card",
    )
    val content by animateColorAsState(
        if (active) colors.onPrimaryContainer else colors.onSurfaceVariant, label = "cardContent",
    )
    val scale by animateFloatAsState(
        if (active) 1f else 0.8f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "disc",
    )
    Surface(modifier, MaterialTheme.shapes.large, container, content) {
        Row(
            Modifier.semantics(mergeDescendants = true) {}.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(36.dp).graphicsLayer { scaleX = scale; scaleY = scale }) {
                drawDisc(player, size.minDimension / 2)
            }
            Column {
                val wins = state.wins.getValue(player)
                FittedText(stringResource(player.label), MaterialTheme.typography.titleMedium)
                FittedText(
                    pluralStringResource(R.plurals.win_count, wins, wins),
                    MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/** One line of text that shrinks instead of wrapping when large fonts would not fit. */
@Composable
private fun FittedText(text: String, style: TextStyle) {
    Text(
        text,
        style = style,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize),
    )
}

@Composable
private fun NewGameButton(game: Game, onClick: () -> Unit) {
    val label = @Composable { Text(stringResource(R.string.new_game)) }
    if (game.isOver) {
        Button(onClick) { label() }
    } else {
        FilledTonalButton(onClick, enabled = game.moves.isNotEmpty()) { label() }
    }
}
