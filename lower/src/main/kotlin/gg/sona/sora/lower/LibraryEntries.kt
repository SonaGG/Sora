package gg.sona.sora.lower

import gg.sona.sora.klib.IrComponent

class LibraryEntries private constructor(files: List<FileEntries>) {
    private val functions = HashMap<String, MutableList<DeclarationPosition>>()
    val testInitializers = ArrayList<DeclarationPosition>()
    val exports = ArrayList<DeclarationPosition>()
    val eagerFiles = ArrayList<Int>()

    init {
        files.forEachIndexed { file, entries ->
            for ((name, position) in entries.functions) functions.getOrPut(name) { ArrayList(1) }.add(DeclarationPosition(file, position))
            entries.testInitializers.mapTo(testInitializers) { DeclarationPosition(file, it) }
            entries.exports.mapTo(exports) { DeclarationPosition(file, it) }
            if (entries.isEager) eagerFiles.add(file)
        }
    }

    fun functionsNamed(name: String): List<DeclarationPosition> = functions[name].orEmpty()

    companion object {
        fun of(component: IrComponent?, parallelism: Parallelism = Parallelism.NONE): LibraryEntries {
            val files = arrayOfNulls<FileEntries>(component?.fileCount ?: 0)
            if (component != null) parallelism.forEach(files.size) { files[it] = FileEntries(component.file(it)) }
            return LibraryEntries(files.map(::checkNotNull))
        }
    }
}
