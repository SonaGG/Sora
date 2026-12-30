package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.klib.IrFile
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.lower.Annotations
import gg.sona.sora.lower.Declaration
import gg.sona.sora.lower.Library
import gg.sona.sora.lower.SourceFile
import gg.sona.sora.lower.ownership.Mode
import gg.sona.sora.lower.ownership.Ownership

internal class MarkedFiles(libraries: List<Library>, private val types: TypeFacts, private val contracts: Contracts, includesAll: Boolean = false) {
    private val marked = HashSet<IrFile>()
    val sources = ArrayList<SourceFile>()
    private val candidates = libraries.filterNot { it.isPlatform || it.name == STANDARD_LIBRARY }

    init {
        if (includesAll) candidates.forEach { library -> filesOf(library).mapTo(sources, library::source) } else findMarked()
    }

    private fun findMarked() {
        var names = OwnershipNames.ALL.mapTo(HashSet()) { "$it.<init>" }
        val known = HashSet(names)
        while (names.isNotEmpty()) {
            val found = HashSet<String>()
            val words = names.mapTo(HashSet()) { it.removeSuffix(".<init>").substringAfterLast('/').substringAfterLast('.') }
            for (library in candidates) for (file in filesOf(library)) {
                if (file in marked || !file.mentions(words)) continue
                val source = library.source(file)
                if ((0..<file.signatureCount).none { source.name(it) in names }) continue
                marked.add(file)
                sources.add(source)
                for (position in 0..<file.declarationCount) collect(source.declaration(position), found)
            }
            names = found.filterTo(HashSet()) { known.add(it) }
        }
    }

    val declarations: List<Declaration> get() = sources.flatMap { source -> List(source.file.declarationCount, source::declaration) }

    private fun filesOf(library: Library): List<IrFile> = library.ir?.let { ir -> List(ir.fileCount, ir::file) }.orEmpty()

    private fun collect(declaration: Declaration, found: MutableSet<String>) {
        when (declaration.kind) {
            NodeKind.CLASS -> {
                if (types.ownership(declaration) != Ownership.NONE) found += declaration.name
                else declaration.members.forEach { collect(it, found) }
            }
            NodeKind.PROPERTY -> declaration.members.forEach { collect(it, found) }
            NodeKind.FUNCTION, NodeKind.CONSTRUCTOR -> if (isSpecial(declaration)) found += declaration.name
            else -> Unit
        }
    }

    private fun isSpecial(function: Declaration): Boolean {
        val contract = contracts.of(function)
        return contract.result != Mode.ORDINARY || contract.demands.any { it.mode.isBorrow || it.mode == Mode.OWNED || it.lambda != null } ||
            function.typeParameters.any { parameter -> OwnershipNames.ALL.any { Annotations.has(function, parameter, it) } }
    }

    private companion object {
        const val STANDARD_LIBRARY = "stdlib"
    }
}
