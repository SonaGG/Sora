package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirType

internal class ForeignFunctionTable(private val module: MirModule) {
    private val functions = HashMap<Pair<String, List<MirType>>, Int>()
    private val used = LinkedHashSet<Library>()

    val libraries: Set<Library> get() = used

    fun use(library: Library) {
        used.add(library)
    }

    fun of(symbol: String, library: Library, parameters: List<MirType>, result: MirType): Int {
        used.add(library)
        return functions.getOrPut(symbol to parameters) {
            module.add(MirFunction("$symbol#${functions.size}", result, parameters, FunctionFlag.FOREIGN.mask))
        }
    }
}
