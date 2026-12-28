package gg.sona.sora.lower

import gg.sona.sora.klib.Fingerprint
import gg.sona.sora.klib.IrComponent
import gg.sona.sora.klib.IrFile
import gg.sona.sora.klib.Klib
import gg.sona.sora.klib.KlibIndex
import java.lang.foreign.MemorySegment

class Library(private val klib: Klib) {
    val name: String = klib.manifest.uniqueName
    val ir: IrComponent? = klib.ir
    internal val declarations = HashMap<Fingerprint, Declaration>()
    private val index by lazy { ir?.let(KlibIndex::build) }
    private val sources = HashMap<IrFile, SourceFile>()

    val linkerOptions: List<String> get() = klib.manifest.words("linkerOpts")

    fun stubs(target: String): List<MemorySegment> =
        klib.targets.filter { it.name == target }.flatMap { it.native }.filter { it.name.endsWith(".bc") }.map { it.content }

    internal fun source(file: IrFile): SourceFile = sources.getOrPut(file) { SourceFile(this, file) }

    internal fun load(topLevel: Fingerprint): Boolean {
        val index = index ?: return false
        val entry = index.find(topLevel)
        if (entry == KlibIndex.NOT_FOUND) return false
        source(index.file(entry)).declaration(index.position(entry))
        return true
    }
}
