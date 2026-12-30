@file:OptIn(NativeRuntimeApi::class, ExperimentalAtomicApi::class)

package holding

import org.jetbrains.skia.impl.reachabilityBarrier
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi

fun isKept(address: Long): Boolean {
    GC.collect()
    return released.load() and (1 shl address.toInt()) == 0
}

private fun passed(picture: Picture): Boolean = isKept(picture.address)

private inline fun <T : Any, R> T.read(block: (T) -> R): R = block(this)

private fun declared(): Boolean {
    val picture = Picture(1)
    return isKept(picture.address)
}

private fun temporary(): Boolean = isKept(Picture(2).address)

private fun chosen(isNeeded: Boolean): Boolean = isKept(if (isNeeded) Picture(3).address else 31)

private fun inlined(): Boolean = isKept(Picture(4).read { it.address })

private fun repeated(): Boolean = (5L..7L).all { isKept(Picture(it).address) }

private fun pictures(): Array<Picture> = Array(3) { Picture(8L + it) }

private fun listed(): Boolean {
    val pictures = pictures()
    val addresses = LongArray(pictures.size) { pictures[it].address }
    val areKept = addresses.all(::isKept)
    reachabilityBarrier(pictures)
    return areKept
}

private fun use() {
    println(listOf(declared(), temporary(), chosen(true), inlined(), repeated(), listed()))
    println(listOf(passed(Picture(11)), Picture(12).isKept(), Frame(13).isKept()))
}

fun main() {
    use()
    GC.collect()
    println(released.load().toString(2))
}
