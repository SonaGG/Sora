@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
@file:Suppress("CAST_NEVER_SUCCEEDS")
package objectblocks

import kotlinx.cinterop.*
import platform.Foundation.*

fun visits() {
    var total = 0
    (listOf(3, 4, 5, 6) as NSArray).enumerateObjectsUsingBlock { value, index, stop ->
        total += value as Int
        println("$index $value")
        if (index == 2uL) stop!!.pointed.value = true
    }
    println(total)
}

fun sorting() {
    val sorted = (listOf("pear", "fig", "banana") as NSArray).sortedArrayUsingComparator { left, right ->
        (left as String).length.compareTo((right as String).length).toLong()
    }
    println(sorted)
}

fun returned() {
    val prefix = "value"
    val expression = NSExpression.expressionForBlock({ value, arguments, _ -> "$prefix $value ${arguments?.size}" }, null)
    val block = expression.expressionBlock
    println(block("text", listOf(1, 2), null))
}

fun main() {
    autoreleasepool {
        visits()
        sorting()
        returned()
    }
}
