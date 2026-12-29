@file:OptIn(ExperimentalForeignApi::class)
package output

import kotlinx.cinterop.*
import platform.posix._get_osfhandle
import platform.posix._pipe
import platform.posix.dup2
import platform.windows.STD_OUTPUT_HANDLE
import platform.windows.SetStdHandle

fun openPipe(ends: CArrayPointer<IntVar>) {
    check(_pipe(ends, 4096u, 0x8000) == 0)
}

fun redirect(target: Int) {
    dup2(target, 1)
    SetStdHandle(STD_OUTPUT_HANDLE, _get_osfhandle(1).toCPointer())
}
