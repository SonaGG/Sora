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
    loadEntries: () -> LibraryEntries = { LibraryEntries.of(ir) },
    loadIndex: () -> KlibIndex? = { ir?.let(KlibIndex::build) },
) {
    val name: String = klib.manifest.uniqueName
    val isPlatform: Boolean = name.startsWith(PLATFORM)
    internal val sharesVariables: Boolean = klib.manifest.abiVersion >= SHARING && klib.manifest.enables(INLINER, SHARING)

    internal val unitesSetup: Boolean = klib.manifest.properties["new_companion_initialization"] == "true"
    internal val declarations = HashMap<Fingerprint, Declaration>()
    internal val entries by lazy(loadEntries)
    private val index by lazy(loadIndex)
    private val sources = HashMap<IrFile, SourceFile>()

    fun linkerOptions(target: String): List<String> = klib.manifest.wordsFor("linkerOpts", target)

    fun stubs(target: String): List<MemorySegment> = bitcode(target, areStubs = true)

    fun compiledSources(target: String): List<MemorySegment> = bitcode(target, areStubs = false)

    private fun bitcode(target: String, areStubs: Boolean): List<MemorySegment> =
        klib.targets.filter { it.name == target }.flatMap { it.native }
            .filter { it.name.endsWith(".bc") && (it.name == STUBS) == areStubs }
            .map { it.content }

    fun included(target: String): List<MemorySegment> = included(target, isBitcode = false)

    fun includedBitcode(target: String): List<MemorySegment> = included(target, isBitcode = true)

    private fun included(target: String, isBitcode: Boolean): List<MemorySegment> =
        klib.targets.filter { it.name == target }.flatMap { it.included }.filter { it.name.endsWith(".bc") == isBitcode }.map { it.content }

    internal fun declaration(entry: DeclarationPosition): Declaration = source(entry.file).declaration(entry.position)

    internal fun source(file: Int): SourceFile = source(checkNotNull(ir).file(file))

    internal fun source(file: IrFile): SourceFile = sources.getOrPut(file) { SourceFile(this, file) }

    internal fun load(topLevel: Fingerprint): Boolean {
        val index = index ?: return false
        val entry = index.find(topLevel)
        if (entry == KlibIndex.NOT_FOUND) return false
        source(index.file(entry)).declaration(index.position(entry))
        return true
    }

    private companion object {
        const val STUBS = "cstubs.bc"
        const val PLATFORM = "org.jetbrains.kotlin.native.platform."
        val SHARING = AbiVersion(2, 4, 0)
        const val INLINER = "IrIntraModuleInlinerBeforeKlibSerialization"
    }
}
