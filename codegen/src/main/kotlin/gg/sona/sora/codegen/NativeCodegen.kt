package gg.sona.sora.codegen

import gg.sona.sora.mir.MirModule
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandle
import java.nio.file.Path

class NativeCodegen(directory: Path) {
    private val symbols = SymbolLookup.libraryLookup(directory.resolve(System.mapLibraryName("sora_llvm")), Arena.global())
    private val compile = compileFunction("sora_compile")
    private val compileBitcode = compileFunction("sora_compile_bitcode")
    private val link = bind(
        "sora_link",
        FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.ADDRESS),
    )
    private val release = bind("sora_release", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS))

    fun compile(module: MirModule, options: CompileOptions): ByteArray = Arena.ofConfined().use { arena ->
        invoke(compile, ModulePacker(module).pack(arena), options, arena)
    }

    fun compileBitcode(bitcode: ByteArray, options: CompileOptions): ByteArray = Arena.ofConfined().use { arena ->
        invoke(compileBitcode, arena.allocateFrom(ValueLayout.JAVA_BYTE, *bitcode), options, arena)
    }

    fun link(arguments: List<String>) {
        Arena.ofConfined().use { arena ->
            val pointers = arena.allocate(ValueLayout.ADDRESS, arguments.size.toLong())
            arguments.forEachIndexed { index, argument ->
                pointers.setAtIndex(ValueLayout.ADDRESS, index.toLong(), arena.allocateFrom(argument))
            }
            collect(arena) { artifact -> link.invokeExact(pointers, arguments.size, artifact) as Unit }
        }
    }

    private fun invoke(function: MethodHandle, input: MemorySegment, options: CompileOptions, arena: Arena): ByteArray =
        collect(arena) { artifact ->
            function.invokeExact(input, input.byteSize(), nativeOptions(options, arena), artifact) as Unit
        }

    private inline fun collect(arena: Arena, call: (MemorySegment) -> Unit): ByteArray {
        val artifact = arena.allocate(ARTIFACT_SIZE, ValueLayout.ADDRESS.byteAlignment())
        call(artifact)
        try {
            val size = artifact.get(ValueLayout.JAVA_LONG, ARTIFACT_LENGTH)
            val bytes = artifact.get(ValueLayout.ADDRESS, 0).reinterpret(size).toArray(ValueLayout.JAVA_BYTE)
            if (artifact.get(ValueLayout.JAVA_INT, ARTIFACT_FAILED) != 0) throw CodegenException(bytes.decodeToString())
            return bytes
        } finally {
            release.invokeExact(artifact) as Unit
        }
    }

    private fun nativeOptions(options: CompileOptions, arena: Arena): MemorySegment {
        val segment = arena.allocate(OPTIONS_SIZE, ValueLayout.ADDRESS.byteAlignment())
        segment.set(ValueLayout.ADDRESS, 0, arena.allocateFrom(options.target.triple))
        segment.set(ValueLayout.ADDRESS, 8, arena.allocateFrom(options.cpu))
        segment.set(ValueLayout.ADDRESS, 16, arena.allocateFrom(options.features))
        segment.set(ValueLayout.JAVA_INT, 24, options.level.ordinal)
        segment.set(ValueLayout.JAVA_INT, 28, options.output.ordinal)
        segment.set(ValueLayout.JAVA_INT, 32, options.compressedShift)
        return segment
    }

    private fun compileFunction(name: String): MethodHandle = bind(
        name,
        FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.ADDRESS),
    )

    private fun bind(name: String, descriptor: FunctionDescriptor): MethodHandle =
        Linker.nativeLinker().downcallHandle(symbols.find(name).orElseThrow(), descriptor)

    private companion object {
        const val OPTIONS_SIZE = 40L
        const val ARTIFACT_SIZE = 24L
        const val ARTIFACT_LENGTH = 8L
        const val ARTIFACT_FAILED = 16L
    }
}
