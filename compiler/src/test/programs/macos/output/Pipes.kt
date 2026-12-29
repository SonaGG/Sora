@file:OptIn(ExperimentalForeignApi::class)
package output

import kotlinx.cinterop.*
import platform.posix.dup2
import platform.posix.pipe

fun openPipe(ends: CArrayPointer<IntVar>) {
    check(pipe(ends) == 0)
}

fun redirect(target: Int) {
    dup2(target, 1)
}
