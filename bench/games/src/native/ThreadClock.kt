package gg.sona.sora.games.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.windows.GetCurrentThread
import platform.windows.QueryThreadCycleTime
import platform.windows.ULONG64Var

@OptIn(ExperimentalForeignApi::class)
class ThreadClock {
    private val cycles = nativeHeap.alloc<ULONG64Var>()

    fun read(): Long {
        QueryThreadCycleTime(GetCurrentThread(), cycles.ptr)
        return cycles.value.toLong()
    }
}
