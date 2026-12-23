package io.github.nathanbland.passandplay.fourinarow

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.Side

@get:StringRes
internal val Player.discName: Int get() = if (this == Player.ONE) R.string.four_red else R.string.four_yellow

internal val DISC_SIDES = Player.entries.associateWith { player ->
    Side(player.discName) { radius -> drawDisc(player, radius) }
}

val FourInARow = GameInfo(
    id = "four",
    title = R.string.four_title,
    summary = R.string.four_summary,
    rules = R.array.four_rules,
    icon = { drawDiscIcon("..1", ".12", "122") },
    start = ::FourState,
    side = { _, player -> DISC_SIDES.getValue(player) },
    aspectRatio = COLUMNS / ROWS.toFloat(),
    lockMillis = { state -> maxOf(GameInfo.MIN_LOCK_MILLIS, state.landMillis()) },
    board = { state, round, onMove, modifier -> FourBoard(state, round, onMove, modifier) },
)

private fun FourState.landMillis(): Int =
    discs.lastOrNull()?.let { DropMotion.landMillis(ROWS - it.cell.row) } ?: 0

@Composable
private fun FourBoard(state: FourState, round: Int, onMove: (Int) -> Boolean, modifier: Modifier) {
    DiscGrid(GridView(round, state.discs, null, state.winningLines, state.landMillis()), modifier) {
        Row(Modifier.fillMaxSize()) {
            for (column in 0 until COLUMNS) {
                val drop = stringResource(R.string.four_drop, stringResource(state.turn.discName))
                val contents = columnContents(state.column(column))
                val name = stringResource(R.string.four_column, column + 1)
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("column-$column")
                        .clickable(state.canDrop(column), drop) { onMove(column) }
                        .semantics {
                            contentDescription = name
                            stateDescription = contents
                        },
                )
            }
        }
    }
}

/** Describes a column's discs for screen readers, bottom first. */
@Composable
internal fun columnContents(discs: List<Player>): String {
    val names = Player.entries.associateWith { stringResource(it.discName) }
    val contents = stringResource(R.string.four_contents, discs.joinToString { names.getValue(it) })
    return when (discs.size) {
        0 -> stringResource(R.string.four_empty)
        ROWS -> stringResource(R.string.four_full) + ". " + contents
        else -> contents
    }
}

/** A 3 by 3 corner of the board: `1` and `2` are discs, `.` is empty. */
internal fun DrawScope.drawDiscIcon(vararg rows: String) {
    drawRect(BoardColors.face)
    val cell = size.width / 3.4f
    rows.forEachIndexed { r, row ->
        row.forEachIndexed { c, char ->
            val at = center + Offset((c - 1) * cell, (r - 1) * cell)
            val player = Player.entries.getOrNull(char - '1')
            if (player == null) drawCircle(BoardColors.back, cell * 0.4f, at) else drawDisc(player, cell * 0.4f, at)
        }
    }
}
