package gg.sona.sora.codegen

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.RelocationKind

internal class LinkNames(private val module: MirModule) {
    val functions: Array<String> = distinct(Array(module.functions.size) { name(module.functions[it]) }, compareBy { module.functions[it].line })
    val globals: Array<String> = distinct(withContent(Array(module.globals.size) { name(module.globals[it]) }))

    private fun distinct(names: Array<String>, order: Comparator<Int>? = null): Array<String> {
        for (indices in duplicates(names)) {
            val sorted = if (order == null) indices else indices.sortedWith(order)
            for (position in 1..<sorted.size) names[sorted[position]] += "#$position"
        }
        return names
    }

    private fun withContent(names: Array<String>): Array<String> {
        val result = names.copyOf()
        for (indices in duplicates(names)) for (index in indices) result[index] += StableHash.text(content(index, names, LONGEST_CHAIN))
        return result
    }

    private fun content(index: Int, names: Array<String>, depth: Int): Long {
        val global = module.globals[index]
        var hash = StableHash.add(StableHash.of(global.bytes), global.relocations.size)
        for (relocation in global.relocations) {
            val target = relocation.target
            val name = if (relocation.kind == RelocationKind.FUNCTION_32) functions[target] else names[target]
            hash = StableHash.add(StableHash.add(hash, relocation.offset), name.hashCode())
            if (depth > 0 && relocation.kind != RelocationKind.FUNCTION_32) hash = StableHash.add(hash, content(target, names, depth - 1).hashCode())
        }
        return hash
    }

    private fun duplicates(names: Array<String>): List<List<Int>> {
        val groups = LinkedHashMap<String, MutableList<Int>>(names.size * 2)
        names.forEachIndexed { index, value -> groups.getOrPut(value) { ArrayList(1) }.add(index) }
        return groups.values.filter { it.size > 1 }
    }

    private fun name(function: MirFunction): String {
        if (function.isDeclaration || function.flags and FunctionFlag.EXPORTED.mask != 0) return function.name
        var hash = StableHash.of(function.origin.orEmpty())
        hash = StableHash.add(hash, function.identity.hashCode())
        hash = StableHash.add(hash, function.returnType.ordinal)
        for (type in function.parameterTypes + function.results) hash = StableHash.add(hash, type.ordinal)
        return "${function.name}#${StableHash.text(hash)}"
    }

    private fun name(global: MirGlobal): String = when {
        global.isExported -> global.name
        global.isObject && global.isConstant -> "${global.name}#${StableHash.text(StableHash.of(global.bytes))}"
        else -> "${global.name}#"
    }

    private companion object {
        const val LONGEST_CHAIN = 3
    }
}
