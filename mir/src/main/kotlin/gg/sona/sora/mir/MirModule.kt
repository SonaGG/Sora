package gg.sona.sora.mir

class MirModule(val name: String) {
    private val mutableFunctions = ArrayList<MirFunction>()
    private val mutableGlobals = ArrayList<MirGlobal>()

    val symbols = SymbolTable()
    val functions: List<MirFunction> get() = mutableFunctions
    val globals: List<MirGlobal> get() = mutableGlobals

    fun add(function: MirFunction): Int {
        mutableFunctions.add(function)
        return mutableFunctions.lastIndex
    }

    fun replace(index: Int, function: MirFunction) {
        mutableFunctions[index] = function
    }

    fun replace(index: Int, global: MirGlobal) {
        mutableGlobals[index] = global
    }

    fun add(global: MirGlobal): Int {
        mutableGlobals.add(global)
        return mutableGlobals.lastIndex
    }
}
