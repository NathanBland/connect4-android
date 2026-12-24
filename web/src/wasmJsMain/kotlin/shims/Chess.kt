@file:Suppress("PackageDirectoryMismatch")

package io.github.nathanbland.passandplay.chess

import web.fill

internal fun String.format(vararg values: Any): String = fill(*values)
