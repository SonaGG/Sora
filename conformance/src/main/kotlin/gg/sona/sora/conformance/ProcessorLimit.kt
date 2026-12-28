package gg.sona.sora.conformance

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandle

object ProcessorLimit {
    private const val BELOW_NORMAL_PRIORITY = 0x4000
    private const val NO_CRASH_DIALOGS = 0x3
    private val kernel = SymbolLookup.libraryLookup("kernel32", Arena.global())

    fun apply(processors: Int) {
        val self = bind("GetCurrentProcess", FunctionDescriptor.of(ValueLayout.ADDRESS)).invokeExact() as MemorySegment
        val affinity = FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)
        val isLimited = bind("SetProcessAffinityMask", affinity).invokeExact(self, (1L shl processors) - 1) as Int
        check(isLimited != 0) { "Could not limit the harness to $processors processors" }
        val priority = FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
        val isLowered = bind("SetPriorityClass", priority).invokeExact(self, BELOW_NORMAL_PRIORITY) as Int
        check(isLowered != 0) { "Could not lower the priority of the harness" }
        val errorMode = FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT)
        bind("SetErrorMode", errorMode).invokeExact(NO_CRASH_DIALOGS) as Int
    }

    private fun bind(name: String, descriptor: FunctionDescriptor): MethodHandle =
        Linker.nativeLinker().downcallHandle(kernel.find(name).orElseThrow(), descriptor)
}
