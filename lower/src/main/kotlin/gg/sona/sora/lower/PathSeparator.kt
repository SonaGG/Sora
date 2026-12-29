package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionCloner
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirType

internal class PathSeparator(private val path: SuspendingPath, private val completion: Int) {
    private val body = path.body

    fun emitDirect(target: MirFunction, separated: Int) {
        val builder = MirBuilder(target)
        val cloner = FunctionCloner(path.flow, target)
        repeat(body.parameterTypes.size) { cloner[it] = builder.parameter(it) }
        for (block in 0..<path.flow.blockCount) {
            if (block != path.start && !path.direct[block]) continue
            val copy = builder.startBlock()
            cloner.enter(block, copy)
            if (block == path.start) {
                path.joins.forEach(cloner::copy)
                val arguments = (path.arguments + completion).map(cloner::get)
                builder.ret(builder.call(separated, MirType.REF, *arguments.toIntArray()))
            } else {
                path.instructions(block).forEach { if (path.liveness.isNeeded(it)) cloner.copy(it) }
            }
            cloner.leave(block, copy)
        }
        cloner.finish { _, value -> cloner[value] }
    }

    fun separated(name: String): MirFunction {
        val types = (path.arguments + completion).map(body::type)
        val target = MirFunction(name, MirType.REF, types, body.flags)
        val builder = MirBuilder(target)
        val cloner = FunctionCloner(path.flow, target)
        (path.arguments + completion).forEachIndexed { index, value -> cloner[value] = builder.parameter(index) }
        builder.startBlock()
        path.recreated.forEach(cloner::copy)
        val entrance = builder.branch(0)
        for (block in 0..<path.flow.blockCount) {
            if (!path.separated[block]) continue
            val copy = builder.startBlock()
            cloner.enter(block, copy)
            for (instruction in path.instructions(block)) {
                if (path.liveness.isNeeded(instruction) && !(block == path.start && instruction in path.joins)) cloner.copy(instruction)
            }
            cloner.leave(block, copy)
        }
        builder.retarget(entrance, cloner.entry(path.start))
        cloner.finish { _, value -> cloner[value] }
        return target
    }
}
