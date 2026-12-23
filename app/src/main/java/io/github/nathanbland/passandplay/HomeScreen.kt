package io.github.nathanbland.passandplay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun HomeScreen(matches: List<Match<*>>, onOpen: (Match<*>) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
        contentPadding = WindowInsets.safeDrawing.add(WindowInsets(16.dp, 16.dp, 16.dp, 16.dp)).asPaddingValues(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("home"),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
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
        }
        items(matches, key = { it.info.id }) { match -> GameCard(match) { onOpen(match) } }
    }
}

@Composable
private fun GameCard(match: Match<*>, onClick: () -> Unit) {
    Card(onClick, Modifier.fillMaxWidth().testTag("game-${match.info.id}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Canvas(Modifier.padding(bottom = 8.dp).size(72.dp).clip(RoundedCornerShape(16.dp))) {
                match.info.icon(this)
            }
            FittedText(stringResource(match.info.title), MaterialTheme.typography.titleMedium)
            Text(
                stringResource(if (match.inProgress) R.string.game_in_progress else match.info.summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.run { if (match.inProgress) primary else onSurfaceVariant },
                minLines = 2,
            )
        }
    }
}
