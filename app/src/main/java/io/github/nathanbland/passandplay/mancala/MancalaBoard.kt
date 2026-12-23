package io.github.nathanbland.passandplay.mancala

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.nathanbland.passandplay.Outcome
import io.github.nathanbland.passandplay.Facing
import io.github.nathanbland.passandplay.LocalTurned
import io.github.nathanbland.passandplay.Player
import io.github.nathanbland.passandplay.R
import io.github.nathanbland.passandplay.RoundFade
import io.github.nathanbland.passandplay.isOver
import io.github.nathanbland.passandplay.rememberBoardReady
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Fixed colors, so the wooden board looks the same in any theme. */
internal object MancalaColors {
    val wood = Color(0xFFC98F52)
    val woodDark = Color(0xFFA86F38)
    val pit = Color(0xFF6B3F1D)
    val pitShade = Color(0xFF45260F)
    val label = Color(0xFF2E1906)
    val mark = Color.White
    val highlight = Color(0xFFFFF3C4)
    val seeds = listOf(Color(0xFFFFC145), Color(0xFF3FBF8F), Color(0xFFB48CF2), Color(0xFFF4EBD9), Color(0xFFFF8A65))

    fun of(player: Player) = if (player == Player.ONE) Color(0xFFB8232B) else Color(0xFF3F9BF0)
}

/**
 * When each part of a move happens, in milliseconds: a hand carries the seeds along [Sowing.path]
 * dropping one in each hole, then any capture, then any end-of-game sweep.
 */
internal class Timeline(sowing: Sowing) {
    private val extraMillis =
        (if (sowing.captured.isEmpty()) 0 else GATHER_MILLIS) + (if (sowing.swept.isEmpty()) 0 else GATHER_MILLIS)

    /** How long each seed takes. */
    val step: Float = minOf(MAX_STEP, (MAX_MILLIS - extraMillis) / sowing.path.size.toFloat())
    val sown: Float = step * sowing.path.size
    val captured: Float = sown + if (sowing.captured.isEmpty()) 0 else GATHER_MILLIS
    val totalMillis: Int = (sown + extraMillis).toInt()

    companion object {
        const val MAX_MILLIS = 900
        const val GATHER_MILLIS = 200
        private const val MAX_STEP = 100f
    }
}

/** Positions of everything, in pixels, for a board of the given size. */
private class Geometry(val size: Size, val turned: Boolean) {
    val column = size.width / 8
    val pitSize = Size(column * 0.86f, size.height * 0.33f)
    val seedRadius = column * 0.11f

    fun rect(hole: Int): Rect {
        val player = if (hole <= store(Player.ONE)) Player.ONE else Player.TWO
        if (hole == store(player)) {
            val x = if (player == Player.ONE) 7.5f * column else 0.5f * column
            return Rect(Offset(x - pitSize.width / 2, size.height * 0.15f), Size(pitSize.width, size.height * 0.7f))
        }
        val index = hole - firstPit(player)
        val x = (if (player == Player.ONE) index + 1.5f else 6.5f - index) * column
        val y = size.height * if (player == Player.ONE) 0.69f else 0.31f
        return Rect(Offset(x - pitSize.width / 2, y - pitSize.height / 2), pitSize)
    }

    /** Where the number for a hole goes: along the outside edge, nearest its owner. */
    fun label(hole: Int): Offset {
        // Pits are numbered on their owner's edge, stores on the far one to leave room for the mark.
        val isStore = hole == store(Player.ONE) || hole == store(Player.TWO)
        val y = if ((hole <= store(Player.ONE)) != isStore) 0.925f else 0.075f
        return Offset(rect(hole).center.x, size.height * y)
    }

    /** A stable, scattered spot for the seed in the given [slot] of a hole. */
    fun seed(hole: Int, slot: Int): Offset {
        val rect = rect(hole)
        val spread = sqrt((slot % PILE + 0.7f) / PILE)
        // The golden angle keeps neighbors apart; later layers are turned so they don't hide them.
        val angle = slot * 2.39996f + hole * 1.3f + slot / PILE * 0.9f
        return rect.center + Offset(
            cos(angle) * spread * (rect.width / 2 - seedRadius * 1.2f),
            sin(angle) * spread * minOf(rect.height / 2 - seedRadius * 1.5f, rect.width * 1.6f),
        )
    }

    companion object {
        private const val PILE = 14
    }
}

private fun seedColor(hole: Int, slot: Int) = MancalaColors.seeds[(hole * 3 + slot * 7) % MancalaColors.seeds.size]

@Composable
internal fun MancalaBoard(state: MancalaState, round: Int, onMove: (Int) -> Boolean, modifier: Modifier) {
    val ready = rememberBoardReady()
    RoundFade(state, round, modifier) { shown ->
        Facing(Player.ONE) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp))) {
                Scene(shown, ready)
                Targets(shown, onMove)
            }
        }
    }
}

@Composable
private fun Scene(state: MancalaState, ready: () -> Boolean) {
    val timeline = remember(state) { state.last?.let(::Timeline) }
    // Only a move made while watching is acted out: not an undo, a rotation or reopening.
    val seen = remember { intArrayOf(state.plies) }
    val clock = remember(state) {
        val total = timeline?.totalMillis?.toFloat() ?: 0f
        val animate = ready() && state.plies == seen[0] + 1
        seen[0] = state.plies
        Animatable(if (animate) 0f else total)
    }
    LaunchedEffect(clock) {
        val total = timeline?.totalMillis ?: 0
        clock.animateTo(total.toFloat(), tween((total - clock.value).toInt(), easing = LinearEasing))
    }
    val numbers = rememberTextMeasurer()
    val turned = LocalTurned.current
    Canvas(Modifier.fillMaxSize()) {
        val board = Geometry(size, turned)
        val sowing = state.last
        val time = clock.value
        val moving = timeline != null && time < timeline.totalMillis
        drawWood(board)
        for (hole in 0 until HOLES) drawPit(board, hole, state, moving)
        if (moving) {
            drawMove(board, sowing!!, timeline, time, numbers)
        } else {
            for (hole in 0 until HOLES) drawHole(board, hole, state.holes[hole], numbers)
        }
    }
}

private fun DrawScope.drawWood(board: Geometry) {
    drawRect(Brush.verticalGradient(listOf(MancalaColors.wood, MancalaColors.woodDark)))
    for (line in 1..6) {
        val y = size.height * line / 7
        val grain = Path().apply {
            moveTo(0f, y)
            cubicTo(size.width * 0.3f, y - board.column * 0.15f, size.width * 0.6f, y + board.column * 0.2f, size.width, y)
        }
        drawPath(grain, MancalaColors.pit.copy(alpha = 0.12f), style = Stroke(board.column * 0.03f))
    }
}

private fun DrawScope.drawPit(board: Geometry, hole: Int, state: MancalaState, moving: Boolean) {
    val rect = board.rect(hole)
    val corner = CornerRadius(rect.width / 2)
    drawRoundRect(
        Brush.verticalGradient(listOf(MancalaColors.pitShade, MancalaColors.pit), rect.top, rect.bottom),
        rect.topLeft, rect.size, corner,
    )
    val owner = if (hole <= store(Player.ONE)) Player.ONE else Player.TWO
    val isStore = hole == store(owner)
    val outcome = state.outcome
    val usable = !isStore && owner == state.turn && state.canSow(hole - firstPit(owner))
    val winner = isStore && !moving && outcome == Outcome.Win(owner)
    val stroke = board.column * 0.055f
    when {
        usable || winner -> {
            drawRoundRect(MancalaColors.highlight, rect.topLeft, rect.size, corner, Stroke(stroke * 2))
            drawRoundRect(MancalaColors.of(owner), rect.topLeft, rect.size, corner, Stroke(stroke))
        }
        isStore -> drawRoundRect(MancalaColors.of(owner), rect.topLeft, rect.size, corner, Stroke(stroke))
    }
    // Dim the side that has to wait.
    if (!isStore && owner != state.turn && !state.isOver) {
        drawRoundRect(MancalaColors.wood.copy(alpha = 0.28f), rect.topLeft, rect.size, corner)
    }
    val last = state.last
    if (last != null && (hole == last.from || hole == last.path.last())) {
        val ring = rect.inflate(stroke * 1.6f)
        val color = if (hole == last.from) MancalaColors.label.copy(alpha = 0.5f) else MancalaColors.highlight
        drawRoundRect(color, ring.topLeft, ring.size, CornerRadius(ring.width / 2), Stroke(stroke * 0.7f))
    }
    if (isStore) {
        val badge = Offset(rect.center.x, size.height * if (owner == Player.ONE) 0.925f else 0.075f)
        drawSideStone(owner, board.column * 0.2f, badge)
    }
}

/** A hole's resting seeds and its number. */
private fun DrawScope.drawHole(board: Geometry, hole: Int, count: Int, numbers: TextMeasurer) {
    for (slot in 0 until count) drawSeed(board.seed(hole, slot), board.seedRadius, seedColor(hole, slot))
    val style = TextStyle(MancalaColors.label, (board.column * 0.36f).toSp(), FontWeight.Bold)
    val text = numbers.measure(count.toString(), style)
    val at = board.label(hole)
    rotate(if (board.turned) 180f else 0f, at) {
        drawText(text, topLeft = at - Offset(text.size.width / 2f, text.size.height / 2f))
    }
}

private fun DrawScope.drawSeed(at: Offset, radius: Float, color: Color) {
    drawCircle(Color(0x55000000), radius, at + Offset(0f, radius * 0.3f))
    drawCircle(color, radius, at)
    drawCircle(Color(0x88FFFFFF), radius * 0.3f, at - Offset(radius * 0.3f, radius * 0.3f))
}

private fun DrawScope.drawMove(
    board: Geometry, sowing: Sowing, timeline: Timeline, time: Float, numbers: TextMeasurer,
) {
    val holes = sowing.before.toMutableList()
    holes[sowing.from] = 0
    val dropped = (time / timeline.step).toInt().coerceAtMost(sowing.path.size)
    for (hole in sowing.path.take(dropped)) holes[hole]++

    // Flying seeds are drawn after the resting ones, so work out what has left before drawing either.
    val flights = mutableListOf<() -> Unit>()
    if (time >= timeline.sown && sowing.captured.isNotEmpty()) {
        val progress = (time - timeline.sown) / Timeline.GATHER_MILLIS
        val target = store(sowing.player)
        val held = sowing.captured.map { it to holes[it] }
        val start = holes[target]
        sowing.captured.forEach { holes[it] = 0 }
        if (progress < 1f) {
            flights += {
                var offset = start
                for ((pit, count) in held) {
                    for (slot in 0 until count) {
                        val to = board.seed(target, offset++)
                        drawSeed(lerp(board.seed(pit, slot), to, progress), board.seedRadius, seedColor(pit, slot))
                    }
                }
            }
        } else {
            holes[target] += held.sumOf { it.second }
        }
    }
    val sweeping = time >= timeline.captured && sowing.swept.isNotEmpty()
    val owner = { pit: Int -> if (pit < store(Player.ONE)) Player.ONE else Player.TWO }
    if (sweeping) {
        val progress = (time - timeline.captured) / Timeline.GATHER_MILLIS
        val start = holes.toList()
        sowing.swept.forEach { holes[it] = 0 }
        flights += {
            val taken = IntArray(HOLES)
            for (pit in sowing.swept) {
                val target = store(owner(pit))
                for (slot in 0 until start[pit]) {
                    val to = board.seed(target, start[target] + taken[target]++)
                    drawSeed(lerp(board.seed(pit, slot), to, progress), board.seedRadius, seedColor(pit, slot))
                }
            }
        }
    }

    for (hole in 0 until HOLES) drawHole(board, hole, holes[hole], numbers)
    flights.forEach { it() }

    if (dropped < sowing.path.size) {
        val from = if (dropped == 0) sowing.from else sowing.path[dropped - 1]
        val to = sowing.path[dropped]
        val progress = time / timeline.step - dropped
        val lift = Offset(0f, -sin(progress * PI.toFloat()) * board.column * 0.25f)
        val hand = lerp(board.rect(from).center, board.rect(to).center, progress) + lift
        for (slot in 0 until sowing.path.size - dropped) {
            val angle = slot * 2.39996f
            val at = hand + Offset(cos(angle), sin(angle)) * (board.seedRadius * 0.6f * sqrt(slot.toFloat()))
            drawSeed(at, board.seedRadius, seedColor(sowing.from, dropped + slot))
        }
    }
}

/** One tall target per pit, covering its half of the board, and a description for each store. */
@Composable
private fun Targets(state: MancalaState, onMove: (Int) -> Boolean) {
    Row(Modifier.fillMaxSize()) {
        StoreTarget(state, Player.TWO, Modifier.weight(1f))
        Column(Modifier.weight(SIDE_PITS.toFloat())) {
            for (player in listOf(Player.TWO, Player.ONE)) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    for (column in 0 until SIDE_PITS) {
                        val pit = if (player == Player.ONE) column else SIDE_PITS - 1 - column
                        PitTarget(state, player, pit, onMove, Modifier.weight(1f))
                    }
                }
            }
        }
        StoreTarget(state, Player.ONE, Modifier.weight(1f))
    }
}

@Composable
private fun PitTarget(state: MancalaState, player: Player, pit: Int, onMove: (Int) -> Boolean, modifier: Modifier) {
    val name = stringResource(R.string.mancala_pit, stringResource(player.mancalaName), pit + 1)
    val count = state.holes[firstPit(player) + pit]
    val contents = pluralStringResource(R.plurals.mancala_seeds, count, count)
    Box(
        modifier
            .fillMaxHeight()
            .testTag("pit-$player-$pit")
            .clickable(state.turn == player && state.canSow(pit), stringResource(R.string.mancala_sow)) {
                onMove(pit)
            }
            .semantics {
                contentDescription = name
                stateDescription = contents
            },
    )
}

@Composable
private fun StoreTarget(state: MancalaState, player: Player, modifier: Modifier) {
    val name = stringResource(R.string.mancala_store, stringResource(player.mancalaName))
    val count = state.holes[store(player)]
    val contents = pluralStringResource(R.plurals.mancala_seeds, count, count)
    Box(
        modifier
            .fillMaxHeight()
            .testTag("store-$player")
            .semantics {
                contentDescription = name
                stateDescription = contents
            },
    )
}
