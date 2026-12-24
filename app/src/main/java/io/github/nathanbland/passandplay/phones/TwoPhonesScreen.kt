package io.github.nathanbland.passandplay.phones

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.nathanbland.passandplay.GameGrid
import io.github.nathanbland.passandplay.R

/** Everything about playing on two phones except the games themselves. */
@Composable
fun TwoPhonesScreen(
    phones: TwoPhones,
    bluetooth: Boolean = true,
    internet: Boolean = true,
    /** Gets Bluetooth ready, asking for whatever it needs, and then waits or searches. */
    start: (waiting: Boolean) -> Unit = rememberBluetoothStart(phones),
) {
    val stage = phones.stage
    if (stage is Stage.Playing) return Lobby(phones, stage)
    // Kept here so that a code that didn't work can be corrected.
    var typed by rememberSaveable { mutableStateOf("") }
    val back = { if (stage == Stage.Choosing) phones.leave() else phones.open() }
    BackHandler(onBack = back)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(16.dp)
            .wrapContentWidth().widthIn(max = 560.dp).testTag("two-phones"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Heading(stringResource(R.string.phones_title), back)
        when (stage) {
            Stage.Waiting -> {
                val name = phones.myName
                Busy(
                    if (name == null) stringResource(R.string.phones_waiting_unnamed)
                    else stringResource(R.string.phones_waiting, name),
                )
                Text(stringResource(R.string.phones_waiting_hint), style = MaterialTheme.typography.bodyMedium)
                CancelButton(phones::open)
            }
            is Stage.Inviting -> Inviting(stage.code, phones::open)
            is Stage.Connecting -> {
                Busy(stringResource(R.string.phones_connecting, stage.phone.name))
                CancelButton(phones::open)
            }
            is Stage.Finding -> Finding(phones, stage) { start(false) }
            else -> {
                Text(stringResource(R.string.phones_intro), style = MaterialTheme.typography.bodyLarge)
                phones.problem?.let { ProblemCard(it) }
                if (bluetooth) {
                    Section(stringResource(R.string.phones_nearby), stringResource(R.string.phones_nearby_hint))
                    Button({ start(true) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.phones_wait)) }
                    FilledTonalButton({ start(false) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.phones_find)) }
                }
                if (internet) {
                    Section(stringResource(R.string.phones_online), stringResource(R.string.phones_online_hint))
                    Button(phones::invite, Modifier.fillMaxWidth()) { Text(stringResource(R.string.phones_invite)) }
                    CodeField(typed, { typed = it }, phones::join)
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.phones_back)) }
        Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun ColumnScope.Busy(text: String) {
    Text(
        text,
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.titleMedium,
    )
    LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.CenterHorizontally))
}

@Composable
private fun Section(title: String, hint: String) {
    Column(Modifier.padding(top = 8.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Text(
            hint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CodeField(text: String, onType: (String) -> Unit, onJoin: (String) -> Unit) {
    val code = Code.parse(text)
    val join = { if (code != null) onJoin(code) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            text,
            { onType(it.take(MAX_TYPED)) },
            Modifier.weight(1f).testTag("code"),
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
private fun ColumnScope.Inviting(code: String, onCancel: () -> Unit) {
    val context = LocalContext.current
    val shown = Code.show(code)
    Busy(stringResource(R.string.phones_inviting))
    Text(
        shown,
        // Read out one character at a time.
        Modifier.align(Alignment.CenterHorizontally).keepScreenOn().testTag("invitation").semantics {
            contentDescription = code.toList().joinToString(" ")
        },
        style = MaterialTheme.typography.displayMedium,
        fontFamily = FontFamily.Monospace,
    )
    Text(stringResource(R.string.phones_inviting_hint), style = MaterialTheme.typography.bodyMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val message = stringResource(R.string.phones_message, shown)
        Button(onClick = {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
            context.startActivity(Intent.createChooser(send, null))
        }) { Text(stringResource(R.string.phones_share)) }
        CancelButton(onCancel)
    }
}

@Composable
private fun CancelButton(onClick: () -> Unit) {
    OutlinedButton(onClick) { Text(stringResource(R.string.phones_cancel)) }
}

@Composable
private fun ColumnScope.Finding(phones: TwoPhones, stage: Stage.Finding, again: () -> Unit) {
    if (stage.searching) {
        Busy(stringResource(R.string.phones_searching))
    } else {
        Text(
            stringResource(if (stage.phones.isEmpty()) R.string.phones_none else R.string.phones_pick),
            style = MaterialTheme.typography.titleMedium,
        )
    }
    for (phone in stage.phones) {
        Card({ phones.join(phone) }, Modifier.fillMaxWidth()) {
            Text(phone.name, Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
        }
    }
    Text(stringResource(R.string.phones_find_hint), style = MaterialTheme.typography.bodyMedium)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        Text(stringResource(R.string.phones_location_hint), style = MaterialTheme.typography.bodyMedium)
    }
    if (!stage.searching) FilledTonalButton(again) { Text(stringResource(R.string.phones_again)) }
}

@Composable
private fun ProblemCard(problem: Problem) {
    Card(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(
                    when (problem) {
                        Problem.UNREACHABLE -> R.string.phones_unreachable
                        Problem.LEFT -> R.string.phones_left
                        Problem.DIFFERENT_VERSION -> R.string.phones_version
                        Problem.NOT_READY -> R.string.phones_not_ready
                        Problem.NO_INTERNET -> R.string.phones_no_internet
                        Problem.NO_SUCH_CODE -> R.string.phones_no_code
                        Problem.NO_ROUTE -> R.string.phones_no_route
                    },
                ),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (problem == Problem.NOT_READY) {
                val context = LocalContext.current
                TextButton(onClick = {
                    val app = Uri.fromParts("package", context.packageName, null)
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
                }) { Text(stringResource(R.string.phones_settings)) }
            }
        }
    }
}

/** The list of games, while connected. Choosing one opens it on both phones. */
@Composable
internal fun Lobby(phones: TwoPhones, stage: Stage.Playing) {
    val session = stage.session
    var leaving by rememberSaveable { mutableStateOf(false) }
    BackHandler { leaving = true }
    GameGrid(
        session.matches,
        onOpen = session::choose,
        modifier = Modifier.testTag("lobby").keepScreenOn(),
        enabled = session.connected,
        progress = { stringResource(if (session.myTurn(it)) R.string.phones_your_move else R.string.phones_their_move) },
        header = {
            Column {
                Heading(stringResource(R.string.phones_with, stage.peerName)) { leaving = true }
                Text(
                    stringResource(if (session.connected) R.string.phones_choose else R.string.phones_reconnecting),
                    Modifier.padding(start = 56.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(stringResource(R.string.phones_leave_title)) },
            text = { Text(stringResource(R.string.phones_leave_text, stage.peerName)) },
            confirmButton = {
                TextButton({ leaving = false; phones.leave() }) { Text(stringResource(R.string.phones_leave_yes)) }
            },
            dismissButton = {
                TextButton({ leaving = false }) { Text(stringResource(R.string.confirm_no)) }
            },
        )
    }
}

/** Asks this player for what the other one wants, wherever they are. */
@Composable
fun FavorDialog(session: Session) {
    val (match, favor) = session.favorAsked ?: return
    val undo = favor == Favor.UNDO
    AlertDialog(
        onDismissRequest = { session.answer(false) },
        title = { Text(stringResource(if (undo) R.string.phones_undo_title else R.string.phones_new_title)) },
        text = {
            val game = stringResource(match.info.title)
            Text(stringResource(if (undo) R.string.phones_undo_text else R.string.phones_new_text, game))
        },
        confirmButton = { TextButton({ session.answer(true) }) { Text(stringResource(R.string.phones_yes)) } },
        dismissButton = { TextButton({ session.answer(false) }) { Text(stringResource(R.string.phones_no)) } },
    )
}

/** Asks for permission, then for Bluetooth to be on (and visible, to be found), then starts. */
@Composable
private fun rememberBluetoothStart(phones: TwoPhones): (waiting: Boolean) -> Unit {
    val context = LocalContext.current
    // Kept by itself so that it survives a rotation while a system dialog is up.
    var waiting by rememberSaveable { mutableStateOf(false) }
    val begin = {
        when {
            !context.bluetoothIsOn() -> phones.notReady()
            waiting -> phones.waitForPhone()
            else -> phones.findPhones()
        }
    }
    // Refusing to be visible is fine: a phone that is already paired can still connect.
    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { begin() }
    val prepare = {
        when {
            !context.mayUseBluetooth() -> phones.notReady()
            waiting -> turnOn.launch(
                Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                    .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, VISIBLE_SECONDS),
            )
            !context.bluetoothIsOn() -> turnOn.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            else -> begin()
        }
    }
    val permit = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { prepare() }
    return { wait ->
        waiting = wait
        val missing = BluetoothRadio.permissions(wait).filterNot(context::has)
        if (missing.isEmpty()) prepare() else permit.launch(missing.toTypedArray())
    }
}

private const val MAX_TYPED = 12
private const val VISIBLE_SECONDS = 300

private fun Context.has(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

/** Without location, older versions can still reach phones that are already paired. */
private fun Context.mayUseBluetooth() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
    BluetoothRadio.permissions(false).all(::has)

private fun Context.bluetoothIsOn() = getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
