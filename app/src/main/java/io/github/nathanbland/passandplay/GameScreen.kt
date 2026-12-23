package io.github.nathanbland.passandplay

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nathanbland.passandplay.phones.Session
import kotlinx.coroutines.launch

/**
 * The screen around every game: whose turn it is, the score, the board and the buttons. Both players
 * share this phone unless there is a [session] with another one.
 */
@Composable
fun GameScreen(match: Match<*>, session: Session? = null, onBack: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    var showingRules by rememberSaveable { mutableStateOf(false) }

    val board = @Composable {
        val modifier = Modifier.aspectRatio(match.info.aspectRatio).testTag("board")
        if (session == null) match.Board(modifier) else RemoteBoard(match, session, modifier)
    }
    val buttons = @Composable {
        Buttons(match, session) {
            when {
                // The other player confirms it instead.
                session != null -> session.newGame(match)
                // Finishing a game needs no confirmation; throwing one away does.
                match.state.isOver -> match.newGame()
                else -> confirming = true
            }
        }
    }
    val header = @Composable { Header(match, onBack) { showingRules = true } }

    BoxWithConstraints(
        Modifier.fillMaxSize().testTag("screen").safeDrawingPadding().padding(16.dp),
        Alignment.Center,
    ) {
        if (maxWidth > maxHeight) {
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1.6f, fill = false), Alignment.Center) { board() }
                Column(
                    Modifier.weight(1f).widthIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    header()
                    Status(match, session)
                    for (player in Player.entries) PlayerCard(match, session, player, Modifier.fillMaxWidth())
                    buttons()
                }
            }
        } else {
            // On short windows the buttons move up beside the status to leave room for the board.
            val compact = maxHeight < 600.dp
            Column(
                Modifier.fillMaxHeight().widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                header()
                if (compact) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Status(match, session, Modifier.weight(1f))
                        buttons()
                    }
                } else {
                    Status(match, session)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (player in Player.entries) PlayerCard(match, session, player, Modifier.weight(1f))
                }
                Box(Modifier.weight(1f, fill = false), Alignment.Center) { board() }
                if (!compact) buttons()
            }
        }
    }

    if (showingRules) RulesSheet(match.info) { showingRules = false }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.confirm_title)) },
            text = { Text(stringResource(R.string.confirm_text)) },
            confirmButton = {
                TextButton(onClick = { confirming = false; match.newGame() }) {
                    Text(stringResource(R.string.confirm_yes))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.confirm_no)) }
            },
        )
    }
}

/** A board only this phone's player can use, and only on their turn. It is turned to face them. */
@Composable
private fun RemoteBoard(match: Match<*>, session: Session, modifier: Modifier) {
    CompositionLocalProvider(LocalViewer provides session.me) {
        Box(modifier.keepScreenOn()) {
            match.Board(Modifier.fillMaxSize()) { session.play(match, it) }
            if (!session.connected || !session.myTurn(match)) {
                Box(
                    Modifier.fillMaxSize().testTag("not-your-turn").pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
                    },
                )
            }
        }
    }
}

@Composable
private fun Header(match: Match<*>, onBack: () -> Unit, onHelp: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
        Box(Modifier.weight(1f), Alignment.Center) {
            FittedText(
                stringResource(match.info.title),
                MaterialTheme.typography.titleLarge,
                Modifier.semantics { heading() },
            )
        }
        IconButton(onHelp) { Icon(painterResource(R.drawable.ic_help), stringResource(R.string.how_to_play)) }
    }
}

@Composable
private fun Status(match: Match<*>, session: Session?, modifier: Modifier = Modifier) {
    val text = when (val outcome = match.state.outcome) {
        Outcome.InProgress ->
            if (session?.me == match.state.turn) stringResource(R.string.phones_your_move)
            else stringResource(R.string.turn, stringResource(match.side(match.state.turn).name))
        Outcome.Draw -> stringResource(R.string.draw)
        is Outcome.Win ->
            if (session?.me == outcome.player) stringResource(R.string.phones_you_win)
            else stringResource(R.string.wins, stringResource(match.side(outcome.player).name))
    }
    val note = when {
        session == null -> match.note()
        !session.connected -> stringResource(R.string.phones_reconnecting)
        session.isAsking(match) -> stringResource(R.string.phones_asking)
        session.wasRefused(match) -> stringResource(R.string.phones_refused)
        // An empty note keeps the board still when one appears.
        else -> match.note() ?: ""
    }
    Column(
        modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedContent(
            targetState = text,
            transitionSpec = {
                (fadeIn(tween(200)) + slideInVertically { it / 2 }) togetherWith
                    (fadeOut(tween(120)) + slideOutVertically { -it / 2 })
            },
            contentAlignment = Alignment.Center,
            label = "status",
        ) { FittedText(it, MaterialTheme.typography.headlineMedium) }
        note?.let { FittedText(it, MaterialTheme.typography.bodyLarge) }
    }
}

/** A player's piece, name, points and win count; highlighted on their turn and when they win. */
@Composable
private fun PlayerCard(match: Match<*>, session: Session?, player: Player, modifier: Modifier) {
    val active = when (val outcome = match.state.outcome) {
        Outcome.InProgress -> match.state.turn == player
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
        if (active) 1f else 0.8f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "piece",
    )
    val side = match.side(player)
    Surface(modifier.testTag("card-$player"), MaterialTheme.shapes.large, container, content) {
        Row(
            Modifier.semantics(mergeDescendants = true) {}.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(36.dp).graphicsLayer { scaleX = scale; scaleY = scale }) {
                side.drawPiece(this, size.minDimension / 2)
            }
            Column(Modifier.weight(1f)) {
                val wins = match.wins(player)
                val name = stringResource(side.name)
                FittedText(
                    if (session?.me == player) stringResource(R.string.phones_you, name) else name,
                    MaterialTheme.typography.titleMedium,
                )
                FittedText(pluralStringResource(R.plurals.win_count, wins, wins), MaterialTheme.typography.bodyMedium)
            }
            match.points(player)?.let {
                Text("$it", Modifier.testTag("points-$player"), style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
}

@Composable
private fun Buttons(match: Match<*>, session: Session?, onNewGame: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = {
                if (session == null) match.undo() else session.undo(match)
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            },
            enabled = session?.canUndo(match) ?: match.canUndo,
        ) { Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.undo)) }
        val label = @Composable { Text(stringResource(R.string.new_game), maxLines = 1) }
        val enabled = session?.canStartNew(match) ?: match.moves.isNotEmpty()
        if (match.state.isOver) {
            Button(onNewGame, enabled = enabled) { label() }
        } else {
            FilledTonalButton(onNewGame, enabled = enabled) { label() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RulesSheet(info: GameInfo<*>, onDismiss: () -> Unit) {
    val sheet = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismiss, sheetState = sheet) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)
                .testTag("rules"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val rules = stringArrayResource(info.rules)
            Text(
                stringResource(R.string.how_to_play),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(rules.first(), style = MaterialTheme.typography.titleMedium)
            rules.drop(1).forEachIndexed { index, rule ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "${index + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(rule, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Button(
                onClick = { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } },
                modifier = Modifier.align(Alignment.End),
            ) { Text(stringResource(R.string.got_it)) }
        }
    }
}

/** One line of text that shrinks instead of wrapping when large fonts would not fit. */
@Composable
internal fun FittedText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        style = style,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize),
    )
}
