package gg.sona.sora.compiler

import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.interop.InteropCache
import gg.sona.sora.klib.Klib
import gg.sona.sora.link.ProgramLinker
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.mir.MirModule
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.isRegularFile

internal object CompilerIdentity {
    private val PARTS = listOf(
        Compiler::class, NativeCodegen::class, InteropCache::class, Klib::class, ProgramLinker::class, ProgramLowering::class, MirModule::class,
    )

    val digest: String by lazy {
        val key = ContentKey("compiler")
        for (part in PARTS) add(key, Path.of(part.java.protectionDomain.codeSource.location.toURI()))
        key.finish()
    }

    private fun add(key: ContentKey, root: Path) {
        val files = Files.walk(root).use { paths -> paths.filter { it.isRegularFile() }.toList() }
        for (file in files.sortedBy { root.relativize(it).invariantSeparatorsPathString }) {
            key.add(root.relativize(file).invariantSeparatorsPathString).add(file)
        }
    }
}
