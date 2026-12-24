@file:Suppress("PackageDirectoryMismatch")

package androidx.activity.compose

import androidx.compose.runtime.Composable

@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    if (enabled) web.BackHandler(onBack)
}
