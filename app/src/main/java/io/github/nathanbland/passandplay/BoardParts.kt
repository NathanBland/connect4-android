package io.github.nathanbland.passandplay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/**
 * Tells pieces whether to animate in. Returns false while the board is first appearing, so that
 * pieces already on it (after a rotation, say) don't replay their entrance, and true afterwards.
 * Call it from the board, and read the result once, in a `remember`, when a piece is created.
 */
@Composable
fun rememberBoardReady(): () -> Boolean {
    val ready = remember { booleanArrayOf(false) }
    LaunchedEffect(Unit) { ready[0] = true }
    return remember { { ready[0] } }
}

/** Cross-fades from the old board to the new one when a new game starts. */
@Composable
fun <S : Position<S>> RoundFade(state: S, round: Int, modifier: Modifier, content: @Composable (S) -> Unit) {
    AnimatedContent(
        targetState = round to state,
        modifier = modifier,
        contentKey = { it.first },
        transitionSpec = { fadeIn() togetherWith fadeOut() using null },
        label = "round",
    ) { (_, shown) -> LeftToRight { content(shown) } }
}

/** The player holding this phone, or null when both share it. */
val LocalViewer = staticCompositionLocalOf<Player?> { null }

/** Whether the board is upside down, so that pieces and text on it must be turned back. */
val LocalTurned = compositionLocalOf { false }

/** Turns the board so that whoever holds this phone looks from their own side. A shared phone never turns. */
@Composable
fun Facing(bottom: Player, content: @Composable () -> Unit) {
    val turned = (LocalViewer.current ?: bottom) != bottom
    CompositionLocalProvider(LocalTurned provides turned) {
        Box(Modifier.graphicsLayer { rotationZ = if (turned) 180f else 0f }) { content() }
    }
}

/** Boards look the same in every language, so they ignore right-to-left layout. */
@Composable
fun LeftToRight(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)

/** An evenly divided grid, for tap targets and their accessibility labels. Row 0 is at the top. */
@Composable
fun CellGrid(
    rows: Int,
    columns: Int,
    modifier: Modifier = Modifier,
    cell: @Composable RowScope.(row: Int, column: Int, modifier: Modifier) -> Unit,
) {
    Column(modifier) {
        for (row in 0 until rows) {
            Row(Modifier.weight(1f)) {
                for (column in 0 until columns) cell(row, column, Modifier.weight(1f))
            }
        }
    }
}
