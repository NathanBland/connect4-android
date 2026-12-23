package io.github.nathanbland.connect4

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** Fixed colors: the board and discs must stay recognizable whatever the wallpaper is. */
object BoardColors {
    val face = Color(0xFF2456C8)
    val rim = Color(0xFF1A429E)
    val back = Color(0xFF0E1D45)
    val win = Color.White

    fun disc(player: Player) = if (player == Player.RED) Color(0xFFE5383B) else Color(0xFFFFC928)
    fun mark(player: Player) = if (player == Player.RED) Color(0xFF8E1116) else Color(0xFF8A5A00)
}

@Composable
fun Connect4Theme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) {
        darkColorScheme(primary = Color(0xFFB3C5FF), onPrimary = Color(0xFF002B75))
    } else {
        lightColorScheme(primary = Color(0xFF2456C8))
    }
    MaterialTheme(colorScheme = colors, content = content)
}
