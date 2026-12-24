package io.github.nathanbland.passandplay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** The list of games to play on this phone. [onTwoPhones] is null if this phone has no Bluetooth. */
@Composable
fun HomeScreen(matches: List<Match<*>>, onOpen: (Match<*>) -> Unit, onTwoPhones: (() -> Unit)? = null) {
    GameGrid(
        matches,
        onOpen,
        Modifier.testTag("home"),
        progress = { stringResource(R.string.game_in_progress) },
        header = {
            Column(Modifier.padding(vertical = 8.dp)) {
                Text(
                    stringResource(R.string.app_name),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineLarge,
                )
                Text(
                    stringResource(R.string.home_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        footer = onTwoPhones?.let { { TwoPhonesOffer(it) } },
    )
}

@Composable
fun GameGrid(
    matches: List<Match<*>>,
    onOpen: (Match<*>) -> Unit,
    modifier: Modifier,
    /** What to say about a game that is under way. */
    progress: @Composable (Match<*>) -> String,
    header: @Composable () -> Unit,
    enabled: Boolean = true,
    footer: (@Composable () -> Unit)? = null,
) {
    val padding = WindowInsets.safeDrawing.add(WindowInsets(16.dp, 16.dp, 16.dp, 16.dp)).asPaddingValues()
    val direction = LocalLayoutDirection.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth - padding.calculateLeftPadding(direction) - padding.calculateRightPadding(direction)
        val columns = ((width + GAP) / (MIN_CARD_WIDTH + GAP)).toInt().coerceAtLeast(1)
        LazyColumn(modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(GAP)) {
            item { header() }
            items(matches.chunked(columns), key = { it.first().info.id }) { row ->
                // Every card is as tall as the tallest in its row, which a lazy grid can't do.
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(GAP)) {
                    for (match in row) {
                        val under = if (match.inProgress) progress(match) else null
                        GameCard(match, under, enabled, Modifier.weight(1f).fillMaxHeight()) { onOpen(match) }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (footer != null) item { footer() }
        }
    }
}

private val GAP = 12.dp
private val MIN_CARD_WIDTH = 150.dp

@Composable
private fun GameCard(match: Match<*>, progress: String?, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Card(onClick, modifier.testTag("game-${match.info.id}"), enabled) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Canvas(Modifier.padding(bottom = 8.dp).size(72.dp).clip(RoundedCornerShape(16.dp))) {
                match.info.icon(this)
            }
            FittedText(stringResource(match.info.title), MaterialTheme.typography.titleMedium)
            Text(
                progress ?: stringResource(match.info.summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.run { if (progress != null) primary else onSurfaceVariant },
                minLines = 2,
            )
        }
    }
}

@Composable
private fun TwoPhonesOffer(onClick: () -> Unit) {
    OutlinedCard(onClick, Modifier.fillMaxWidth().testTag("two-phones-offer")) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_two_phones), null)
            Column {
                Text(stringResource(R.string.phones_offer), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.phones_offer_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
