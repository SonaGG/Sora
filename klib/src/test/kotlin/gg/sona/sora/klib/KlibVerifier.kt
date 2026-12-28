package gg.sona.sora.klib

internal class KlibVerifier(private val statistics: KlibStatistics) {
    fun verify(klib: Klib) {
        statistics.klibs++
        statistics.versions.merge(klib.manifest.abiVersion, 1, Int::plus)
        check(klib.manifest.uniqueName.isNotEmpty())
        for (target in klib.targets) for (resource in target.included + target.native) check(resource.content.byteSize() >= 0)
        if (klib.ir != null) statistics.klibsWithIr++
        if (klib.inlinableFunctions != null) statistics.klibsWithInlinableFunctions++
        klib.ir?.let { verify(it, isInlinable = false) }
        klib.inlinableFunctions?.let { verify(it, isInlinable = true) }
    }

    fun verify(component: IrComponent, isInlinable: Boolean): List<BodyReference> {
        val references = ArrayList<BodyReference>()
        for (index in 0..<component.fileCount) {
            val verifier = FileVerifier(component.file(index), isInlinable, statistics)
            verifier.verify()
            references += verifier.references
        }
        verifyIndex(component, isInlinable)
        statistics.files += component.fileCount
        statistics.bytes += component.byteSize
        return references
    }

    private fun verifyIndex(component: IrComponent, isInlinable: Boolean) {
        val index = KlibIndex.build(component)
        val hasher = SignatureHasher()
        for (fileIndex in 0..<component.fileCount) {
            val file = component.file(fileIndex)
            for (position in 0..<file.declarationCount) {
                val id = file.declarationId(position)
                check(file.declarationPosition(id) == position)
                hasher.hash(file, id)
                val entry = index.find(hasher)
                check(entry != KlibIndex.NOT_FOUND)
                if (index.duplicateCount == 0) check(index.file(entry) === file && index.position(entry) == position)
                if (isInlinable) continue
                check(hasher.hashTopLevel(file, id)) { "Declaration $position of file $fileIndex is not top-level" }
                check(index.find(hasher) == entry) { "Top-level signature of $position in file $fileIndex differs" }
            }
        }
        statistics.indexed += index.size
        statistics.duplicates += index.duplicateCount
    }
}
