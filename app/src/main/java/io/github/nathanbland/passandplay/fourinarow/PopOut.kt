package io.github.nathanbland.passandplay.fourinarow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import io.github.nathanbland.passandplay.GameInfo
import io.github.nathanbland.passandplay.R

val PopOut = GameInfo(
    id = "popout",
    title = R.string.popout_title,
    summary = R.string.popout_summary,
    rules = R.array.popout_rules,
    icon = {
        drawDiscIcon("...", "21.", "121")
        drawPopArrow(center + Offset(-size.width / 3.4f, size.width / 3.4f), size.width / 9)
    },
    start = ::PopOutState,
    side = { _, player -> DISC_SIDES.getValue(player) },
    aspectRatio = COLUMNS / ROWS.toFloat(),
    lockMillis = { state -> maxOf(GameInfo.MIN_LOCK_MILLIS, state.landMillis()) },
    board = { state, round, onMove, modifier -> PopOutBoard(state, round, onMove, modifier) },
)

private fun PopOutState.landMillis(): Int {
    val dropped = discs.maxByOrNull { it.disc.id }
    return DropMotion.landMillis(if (popped != null || dropped == null) 1 else ROWS - dropped.cell.row)
}

/** Tapping your own disc in the bottom row pops it out; tapping anywhere else in a column drops. */
@Composable
private fun PopOutBoard(state: PopOutState, round: Int, onMove: (Int) -> Boolean, modifier: Modifier) {
    DiscGrid(GridView(round, state.discs, state.popped, state.winningLines, state.landMillis()), modifier) {
        Row(Modifier.fillMaxSize()) {
            for (column in 0 until COLUMNS) {
                val turnName = stringResource(state.turn.discName)
                val drop = stringResource(R.string.four_drop, turnName)
                val contents = columnContents(state.column(column))
                val name = stringResource(R.string.four_column, column + 1)
                val poppable = state.canPop(column)
                Column(Modifier.weight(1f)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(ROWS - 1f)
                            .testTag("column-$column")
                            .clickable(state.canDrop(column), drop) { onMove(column) }
                            .semantics {
                                contentDescription = name
                                stateDescription = contents
                            },
                    )
                    val pop = stringResource(R.string.popout_pop, turnName, column + 1)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("pop-$column")
                            .clickable(poppable || state.canDrop(column), if (poppable) pop else drop) {
                                onMove(if (poppable) COLUMNS + column else column)
                            }
                            // Only a second target for screen readers when it does something different.
                            .semantics { if (poppable) contentDescription = pop },
                    ) {
                        if (poppable) Canvas(Modifier.fillMaxSize()) { drawPopArrow(center, size.minDimension / 6) }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawPopArrow(at: Offset, r: Float) {
    val arrow = Path().apply {
        moveTo(at.x - r, at.y - r / 2)
        lineTo(at.x, at.y + r / 2)
        lineTo(at.x + r, at.y - r / 2)
    }
    drawPath(arrow, BoardColors.back, style = Stroke(r * 1.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(arrow, Color.White, style = Stroke(r * 0.55f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
