package gg.sona.sora.codegen

import gg.sona.sora.mir.MirModule
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandle
import java.nio.channels.FileChannel
import java.nio.file.Path
import java.security.MessageDigest
import java.util.HexFormat

class NativeCodegen(directory: Path) {
    private val library = directory.resolve(System.mapLibraryName("sora_llvm"))
    private val symbols = SymbolLookup.libraryLookup(library, Arena.global())

    val identity: String by lazy {
        val digest = MessageDigest.getInstance("SHA-256")
        Arena.ofConfined().use { arena ->
            FileChannel.open(library).use { digest.update(it.map(FileChannel.MapMode.READ_ONLY, 0, it.size(), arena).asByteBuffer()) }
        }
        HexFormat.of().formatHex(digest.digest())
    }

    private val compile = bind(
        "sora_compile",
        FunctionDescriptor.ofVoid(
            ValueLayout.ADDRESS, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
        ),
    )
    private val compileBitcode = bind(
        "sora_compile_bitcode",
        FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.ADDRESS),
    )
    private val link = bind(
        "sora_link",
        FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.ADDRESS),
    )
    private val release = bind("sora_release", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS))

    fun compile(module: MirModule, options: CompileOptions, libraries: List<MemorySegment> = emptyList()): ByteArray =
        Arena.ofConfined().use { arena ->
            val plan = UnitPlan.single(module)
            compile(UnitPacker(plan).pack(plan.units.single(), arena), options, libraries)
        }

    fun compile(input: MemorySegment, options: CompileOptions, libraries: List<MemorySegment> = emptyList()): ByteArray =
        Arena.ofConfined().use { arena ->
            val bitcode = arena.allocate(BITCODE_SIZE * libraries.size, ValueLayout.ADDRESS.byteAlignment())
            libraries.forEachIndexed { index, library ->
                bitcode.set(ValueLayout.ADDRESS, index * BITCODE_SIZE, library)
                bitcode.set(ValueLayout.JAVA_LONG, index * BITCODE_SIZE + ValueLayout.ADDRESS.byteSize(), library.byteSize())
            }
            collect(arena) { artifact ->
                compile.invokeExact(input, input.byteSize(), bitcode, libraries.size, nativeOptions(options, arena), artifact) as Unit
            }
        }

    fun compileBitcode(bitcode: ByteArray, options: CompileOptions): ByteArray = Arena.ofConfined().use { arena ->
        val input = arena.allocateFrom(ValueLayout.JAVA_BYTE, *bitcode)
        collect(arena) { artifact -> compileBitcode.invokeExact(input, input.byteSize(), nativeOptions(options, arena), artifact) as Unit }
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
        segment.set(ValueLayout.JAVA_INT, 36, if (options.debuggable) 1 else 0)
        return segment
    }

    private fun bind(name: String, descriptor: FunctionDescriptor): MethodHandle =
        Linker.nativeLinker().downcallHandle(symbols.find(name).orElseThrow(), descriptor)

    private companion object {
        const val BITCODE_SIZE = 16L
        const val OPTIONS_SIZE = 40L
        const val ARTIFACT_SIZE = 24L
        const val ARTIFACT_LENGTH = 8L
        const val ARTIFACT_FAILED = 16L
    }
}
