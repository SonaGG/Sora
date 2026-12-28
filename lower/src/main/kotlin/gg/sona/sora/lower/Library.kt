package gg.sona.sora.lower

import gg.sona.sora.klib.AbiVersion
import gg.sona.sora.klib.Fingerprint
import gg.sona.sora.klib.IrComponent
import gg.sona.sora.klib.IrFile
import gg.sona.sora.klib.Klib
import gg.sona.sora.klib.KlibIndex
import java.lang.foreign.MemorySegment

class Library(
    private val klib: Klib,
    val ir: IrComponent? = klib.ir,
    loadIndex: () -> KlibIndex? = { ir?.let(KlibIndex::build) },
) {
    val name: String = klib.manifest.uniqueName
    internal val sharesVariables: Boolean = klib.manifest.abiVersion >= SHARING
    internal val declarations = HashMap<Fingerprint, Declaration>()
    private val index by lazy(loadIndex)
    private val sources = HashMap<IrFile, SourceFile>()

    fun linkerOptions(target: String): List<String> = klib.manifest.words("linkerOpts") + klib.manifest.words("linkerOpts.$target")

    fun stubs(target: String): List<MemorySegment> =
        klib.targets.filter { it.name == target }.flatMap { it.native }.filter { it.name.endsWith(".bc") }.map { it.content }

    fun included(target: String): List<MemorySegment> =
        klib.targets.filter { it.name == target }.flatMap { it.included }.map {
            if (it.name.endsWith(".bc")) throw UnsupportedFeatureException("Included bitcode ${it.name} in $name")
            it.content
        }

    internal fun source(file: IrFile): SourceFile = sources.getOrPut(file) { SourceFile(this, file) }

    internal fun load(topLevel: Fingerprint): Boolean {
        val index = index ?: return false
        val entry = index.find(topLevel)
        if (entry == KlibIndex.NOT_FOUND) return false
        source(index.file(entry)).declaration(index.position(entry))
        return true
    }

    private companion object {
        val SHARING = AbiVersion(2, 4, 0)
    }
}
