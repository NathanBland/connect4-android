package io.github.nathanbland.passandplay.dots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.nathanbland.passandplay.Player
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import kotlin.math.hypot

@RunWith(AndroidJUnit4::class)
class DotsTapTest {
    @get:Rule val rule = createComposeRule()

    /** Distance from a point, measured in steps between dots, to a line. */
    private fun distance(line: Line, x: Float, y: Float): Float {
        val along = (if (line.horizontal) x else y) - (if (line.horizontal) line.column else line.row)
        val across = (if (line.horizontal) y else x) - (if (line.horizontal) line.row else line.column)
        return hypot(along - along.coerceIn(0f, 1f), abs(across))
    }

    @Test fun everyTapGoesToTheNearestLineOrNowhere() {
        // Every other line is already drawn; a tap on one must not reach its neighbor.
        val state = (0 until LINES step 2).fold(DotsAndBoxesState(Player.ONE)) { state, move -> state.play(move)!! }
        val tapped = mutableListOf<Int>()
        rule.setContent {
            Box(Modifier.requiredSize(200.dp).testTag("board")) {
                DotsBoard(state, 0, { tapped += it; true }, Modifier)
            }
        }
        val wrong = mutableListOf<String>()
        val steps = 26
        for (i in 0 until steps) for (j in 0 until steps) {
            val fx = (i + 0.5f) / steps
            val fy = (j + 0.5f) / steps
            val x = fx * DOTS - 0.5f
            val y = fy * DOTS - 0.5f
            val nearest = (0 until LINES).map(::Line).sortedBy { distance(it, x, y) }
            // Skip points too close to call, and the margin's corners, which belong to no line.
            if (distance(nearest[1], x, y) - distance(nearest[0], x, y) < 0.1f) continue
            tapped.clear()
            rule.onNodeWithTag("board").performTouchInput { click(Offset(width * fx, height * fy)) }
            rule.waitForIdle()
            val expected = listOf(nearest[0].move).filter { state.canDraw(it) }
            if (tapped != expected) wrong += "($x, $y): $tapped, not $expected"
        }
        assertEquals("${wrong.size} wrong", emptyList<String>(), wrong.take(8))
    }
}
