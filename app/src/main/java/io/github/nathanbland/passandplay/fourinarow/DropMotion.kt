package io.github.nathanbland.passandplay.fourinarow

import kotlin.math.sqrt

/** Closed-form motion of a disc falling under gravity and bouncing twice. Distances are in cells. */
object DropMotion {
    private const val FULL_FALL_MILLIS = 360f
    private const val GRAVITY = 2 * ROWS / (FULL_FALL_MILLIS * FULL_FALL_MILLIS)
    private const val BOUNCE = 0.28f

    /** Time until a disc dropped from [distance] cells up first touches down. */
    fun landMillis(distance: Int): Int = fallTime(distance).toInt()

    /** Time until it has stopped bouncing. */
    fun totalMillis(distance: Int): Int =
        (fallTime(distance) * (1 + 2 * BOUNCE + 2 * BOUNCE * BOUNCE)).toInt()

    /** Height above the resting place after [millis]. */
    fun height(distance: Int, millis: Float): Float {
        val fall = fallTime(distance)
        if (millis <= fall) return (distance - GRAVITY * millis * millis / 2).coerceAtLeast(0f)
        var t = millis - fall
        var speed = GRAVITY * fall
        repeat(2) {
            speed *= BOUNCE
            val hop = 2 * speed / GRAVITY
            if (t < hop) return (speed * t - GRAVITY * t * t / 2).coerceAtLeast(0f)
            t -= hop
        }
        return 0f
    }

    private fun fallTime(distance: Int) = sqrt(2 * distance / GRAVITY)
}
