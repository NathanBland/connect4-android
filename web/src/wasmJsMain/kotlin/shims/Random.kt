@file:Suppress("PackageDirectoryMismatch")

package java.security

import web.randomBelow

class SecureRandom {
    fun nextInt(bound: Int): Int = randomBelow(bound)
}
