package gg.sona.sora.compiler

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_BOOLEAN
import java.lang.foreign.ValueLayout.JAVA_BYTE
import java.lang.foreign.ValueLayout.JAVA_DOUBLE
import java.lang.foreign.ValueLayout.JAVA_FLOAT
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG
import java.lang.foreign.ValueLayout.JAVA_SHORT
import java.lang.invoke.MethodHandle
import java.lang.invoke.MethodHandles
import java.lang.invoke.MethodType
import java.nio.file.Path

internal class SharedLibrary(path: Path) {
    private val symbols = SymbolLookup.libraryLookup(path, Arena.global())
    private val mix = bind("mix", FunctionDescriptor.of(JAVA_DOUBLE, JAVA_BYTE, JAVA_SHORT, JAVA_FLOAT, JAVA_DOUBLE, JAVA_BOOLEAN, JAVA_INT))
    private val create = bind("create", FunctionDescriptor.of(ADDRESS, JAVA_LONG))
    private val churn = bind("churn", FunctionDescriptor.of(JAVA_LONG, ADDRESS, JAVA_INT))
    private val free = bind("free", FunctionDescriptor.ofVoid(ADDRESS))
    private val length = bind("length", FunctionDescriptor.of(JAVA_INT, ADDRESS))
    private val visit = bind("visit", FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS))
    private val guarded = bind("guarded", FunctionDescriptor.of(JAVA_INT, JAVA_INT))

    fun use(start: Long, rounds: Int): List<Any> = Arena.ofConfined().use { arena ->
        val counter = create.invoke(start) as MemorySegment
        val total = churn.invoke(counter, rounds)
        free.invoke(counter)
        val texts = listOf(length.invoke(arena.allocateFrom("thread")), length.invoke(MemorySegment.NULL))
        val mixed = mix.invoke((-1).toByte(), 2.toShort(), 1.5f, 2.25, true, 7)
        listOf(total, visit.invoke(20, TWICE), guarded.invoke(-5), guarded.invoke(3), mixed) + texts
    }

    private fun bind(name: String, descriptor: FunctionDescriptor): MethodHandle =
        LINKER.downcallHandle(symbols.find("shared_$name").orElseThrow(), descriptor)

    companion object {
        private val LINKER = Linker.nativeLinker()
        private val TWICE: MemorySegment = LINKER.upcallStub(
            MethodHandles.lookup().findStatic(SharedLibrary::class.java, "twice", MethodType.methodType(Int::class.java, Int::class.java)),
            FunctionDescriptor.of(JAVA_INT, JAVA_INT),
            Arena.global(),
        )

        @JvmStatic
        fun twice(value: Int): Int = value * 2
    }
}
