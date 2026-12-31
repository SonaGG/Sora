package gg.sona.sora.games.platform

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandle

internal class WindowsCycles {
    private val cycles = Arena.global().allocate(ValueLayout.JAVA_LONG)
    private val thread = CURRENT.invokeWithArguments() as Long

    fun read(): Long {
        QUERY.invokeWithArguments(thread, cycles)
        return cycles.get(ValueLayout.JAVA_LONG, 0)
    }

    private companion object {
        val KERNEL: SymbolLookup = SymbolLookup.libraryLookup("kernel32", Arena.global())
        val CURRENT = bind("GetCurrentThread", FunctionDescriptor.of(ValueLayout.JAVA_LONG))
        val QUERY = bind(
            "QueryThreadCycleTime",
            FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS),
        )

        fun bind(name: String, descriptor: FunctionDescriptor): MethodHandle =
            Linker.nativeLinker().downcallHandle(KERNEL.find(name).orElseThrow(), descriptor)
    }
}
