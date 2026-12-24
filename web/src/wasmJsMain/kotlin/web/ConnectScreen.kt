package web

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.nathanbland.passandplay.GameGrid
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.phones.Code
import io.github.nathanbland.passandplay.phones.Favor
import io.github.nathanbland.passandplay.phones.Problem
import io.github.nathanbland.passandplay.phones.Session
import io.github.nathanbland.passandplay.phones.Stage
import io.github.nathanbland.passandplay.phones.TwoPhones

/** TwoPhonesScreen without Bluetooth. A finished port would share one version of the two. */
@Composable
fun ConnectScreen(phones: TwoPhones) {
    val stage = phones.stage
    if (stage is Stage.Playing) return Lobby(phones, stage)
    var typed by remember { mutableStateOf("") }
    val back = { if (stage == Stage.Choosing) phones.leave() else phones.open() }
    BackHandler(back)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(16.dp)
            .wrapContentWidth().widthIn(max = 560.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Heading(stringResource(R.string.phones_title), back)
        when (stage) {
            is Stage.Inviting -> {
                Busy(stringResource(R.string.phones_inviting))
                Text(
                    Code.show(stage.code),
                    Modifier.align(Alignment.CenterHorizontally).semantics {
                        contentDescription = stage.code.toList().joinToString(" ")
                    },
                    style = MaterialTheme.typography.displayMedium,
                )
                Text(stringResource(R.string.phones_inviting_hint))
                OutlinedButton(phones::open) { Text(stringResource(R.string.phones_cancel)) }
            }
            is Stage.Connecting -> {
                Busy(stringResource(R.string.phones_connecting, stage.phone.name))
                OutlinedButton(phones::open) { Text(stringResource(R.string.phones_cancel)) }
            }
            else -> {
                Text("Each of you uses your own phone. The other player can use this page or the Android app.")
                phones.problem?.let { ProblemCard(it) }
                Text(stringResource(R.string.phones_online_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(phones::invite, Modifier.fillMaxWidth()) { Text(stringResource(R.string.phones_invite)) }
                CodeField(typed, { typed = it }, phones::join)
            }
        }
    }
}

@Composable
private fun CodeField(text: String, onType: (String) -> Unit, onJoin: (String) -> Unit) {
    val code = Code.parse(text)
    val join = { if (code != null) onJoin(code) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            text,
            { onType(it.take(12)) },
            Modifier.weight(1f),
            label = { Text(stringResource(R.string.phones_code)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { join() }),
        )
        FilledTonalButton(join, enabled = code != null) { Text(stringResource(R.string.phones_join)) }
    }
}

@Composable
private fun Heading(text: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.phones_back)) }
        Text(text, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun Busy(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium)
    LinearProgressIndicator(Modifier.fillMaxWidth())
}

@Composable
private fun ProblemCard(problem: Problem) {
    val text = when (problem) {
        Problem.LEFT -> R.string.phones_left
        Problem.DIFFERENT_VERSION -> R.string.phones_version
        Problem.NO_INTERNET -> R.string.phones_no_internet
        Problem.NO_SUCH_CODE -> R.string.phones_no_code
        // The rest are about Bluetooth on Android.
        else -> R.string.phones_no_route
    }
    Card(Modifier.fillMaxWidth()) { Text(stringResource(text), Modifier.padding(16.dp)) }
}

@Composable
private fun Lobby(phones: TwoPhones, stage: Stage.Playing) {
    val session = stage.session
    var leaving by remember { mutableStateOf(false) }
    BackHandler { leaving = true }
    GameGrid(
        session.matches,
        onOpen = session::choose,
        modifier = Modifier,
        enabled = session.connected,
        progress = { stringResource(if (session.myTurn(it)) R.string.phones_your_move else R.string.phones_their_move) },
        header = {
            Column {
                Heading(stringResource(R.string.phones_with, stage.peerName)) { leaving = true }
                Text(
                    stringResource(if (session.connected) R.string.phones_choose else R.string.phones_reconnecting),
                    Modifier.padding(start = 56.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
    if (leaving) {
        Ask(
            stringResource(R.string.phones_leave_title),
            stringResource(R.string.phones_leave_text, stage.peerName),
            stringResource(R.string.phones_leave_yes),
            stringResource(R.string.confirm_no),
        ) { yes ->
            leaving = false
            if (yes) phones.leave()
        }
    }
}

@Composable
fun FavorDialog(session: Session) {
    val (match, favor) = session.favorAsked ?: return
    val undo = favor == Favor.UNDO
    Ask(
        stringResource(if (undo) R.string.phones_undo_title else R.string.phones_new_title),
        stringResource(if (undo) R.string.phones_undo_text else R.string.phones_new_text, stringResource(match.info.title)),
        stringResource(R.string.phones_yes),
        stringResource(R.string.phones_no),
        session::answer,
    )
}

@Composable
private fun Ask(title: String, text: String, yes: String, no: String, onAnswer: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAnswer(false) },
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton({ onAnswer(true) }) { Text(yes) } },
        dismissButton = { TextButton({ onAnswer(false) }) { Text(no) } },
    )
}
