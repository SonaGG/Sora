package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp

internal class InlineRequests(private val module: MirModule, private val isOptimized: Boolean) {
    private val forced = LinkedHashSet<Int>()
    private val found = LinkedHashSet<String>()

    val warnings: List<String> get() = found.toList()

    fun flags(declaration: Declaration): Int =
        requested(declaration) or if (declaration.kind == NodeKind.CONSTRUCTOR) FunctionFlag.CONSTRUCTOR.mask else 0

    private fun requested(declaration: Declaration): Int {
        if (Annotations.has(declaration, NEVER)) return FunctionFlag.NO_INLINE.mask
        if (isOptimized && ProgressionLowering.flags(declaration) != 0) return ProgressionLowering.flags(declaration)
        if (!isOptimized || !Annotations.has(declaration, FORCE)) return 0
        if (!declaration.isSuspend) return FunctionFlag.ALWAYS_INLINE.mask
        found.add("${declaration.name} is not inlined because it suspends")
        return 0
    }

    fun add(function: Int) {
        if (module.functions[function].isForced) forced.add(function)
    }

    fun refuseRecursion(selectors: Collection<Selector>) {
        val targets = selectors.associate { it.index to it.targets.values }
        for (function in forced) {
            if (!reachesItself(function, targets)) continue
            module.functions[function].remove(FunctionFlag.ALWAYS_INLINE)
            found.add("${module.functions[function].name} is not inlined because it calls itself")
        }
    }

    private fun reachesItself(start: Int, targets: Map<Int, Collection<Int>>): Boolean {
        val seen = HashSet<Int>()
        val pending = ArrayDeque(listOf(start))
        while (pending.isNotEmpty()) {
            val index = pending.removeFirst()
            for (callee in callees(index) + targets[index].orEmpty()) {
                if (callee == start) return true
                if (module.functions[callee].isForced && seen.add(callee)) pending.addLast(callee)
            }
        }
        return false
    }

    private fun callees(index: Int): List<Int> {
        val function = module.functions[index]
        return (0..<function.heads.size).filter { function.op(it) == MirOp.CALL || function.op(it) == MirOp.INVOKE }.map { function.first[it] }
    }

    private companion object {
        const val FORCE = "gg.sona.sora/ForceInline"
        const val NEVER = "gg.sona.sora/NeverInline"
    }
}
