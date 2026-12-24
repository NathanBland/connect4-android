@file:Suppress("PackageDirectoryMismatch")

package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import io.github.nathanbland.passandplay.ARRAYS
import io.github.nathanbland.passandplay.ICONS
import io.github.nathanbland.passandplay.PLURALS
import io.github.nathanbland.passandplay.STRINGS
import web.fill

/** Stand-ins for Android's resources, reading what the build generated from the app's own files. */
@Composable
fun stringResource(id: Int): String = STRINGS[id]

@Composable
fun stringResource(id: Int, vararg values: Any): String = STRINGS[id].fill(*values)

@Composable
fun stringArrayResource(id: Int): Array<String> = ARRAYS[id].toTypedArray()

@Composable
fun pluralStringResource(id: Int, count: Int, vararg values: Any): String =
    PLURALS[id].let { (one, other) -> if (count == 1) one else other }.fill(*values)

@Composable
fun painterResource(id: Int): Painter = rememberVectorPainter(
    remember(id) {
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(addPathNodes(ICONS[id]), PathFillType.EvenOdd, fill = SolidColor(Color.Black))
            .build()
    },
)
