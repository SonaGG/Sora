@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package simd

import kotlinx.cinterop.Vector128

class Holder(var v: Vector128, val n: Int)
