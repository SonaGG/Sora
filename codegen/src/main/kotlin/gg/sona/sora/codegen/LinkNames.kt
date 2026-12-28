package gg.sona.sora.codegen

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.MirModule

internal class LinkNames(module: MirModule) {
    val functions: Array<String> = resolve(module.functions, ::name, compareBy(MirFunction::line))
    val globals: Array<String> = resolve(module.globals, ::name, null)

    private fun <T> resolve(members: List<T>, name: (T) -> String, order: Comparator<T>?): Array<String> {
        val names = Array(members.size) { name(members[it]) }
        val duplicates = LinkedHashMap<String, MutableList<Int>>(members.size * 2)
        names.forEachIndexed { index, value -> duplicates.getOrPut(value) { ArrayList(1) }.add(index) }
        for ((value, indices) in duplicates) {
            if (indices.size == 1) continue
            val sorted = if (order == null) indices else indices.sortedWith { left, right -> order.compare(members[left], members[right]) }
            for (position in 1..<sorted.size) names[sorted[position]] = "$value#$position"
        }
        return names
    }

    private fun name(function: MirFunction): String {
        if (function.isDeclaration || function.flags and FunctionFlag.EXPORTED.mask != 0) return function.name
        var hash = StableHash.of(function.origin.orEmpty())
        hash = StableHash.add(hash, function.returnType.ordinal)
        for (type in function.parameterTypes) hash = StableHash.add(hash, type.ordinal)
        return "${function.name}#${StableHash.text(hash)}"
    }

    private fun name(global: MirGlobal): String = when {
        global.isExported -> global.name
        global.isObject && global.isConstant -> "${global.name}#${StableHash.text(StableHash.of(global.bytes))}"
        else -> "${global.name}#"
    }
}
