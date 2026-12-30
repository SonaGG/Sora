package gg.sona.sora.lower.survey

import gg.sona.sora.lower.ClassInfo
import gg.sona.sora.lower.Constructions
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.lower.SourceFrames
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import java.lang.management.ManagementFactory
import java.lang.management.MemoryType

class AllocationSurvey(private val separatesCallers: Boolean = false) {
    private val rows = ArrayList<String>()

    val lines: List<String> get() = rows

    internal var finish: () -> Unit = {}
        private set

    private var describe: (MirFunction) -> String = MirFunction::name
    internal val comparisons = ComparedTypes()

    internal fun separate(program: ProgramLowering) {
        if (!separatesCallers) return
        val separation = CallerSeparation(program)
        describe = separation::describe
        measure("separation", separation::run)
        rows += "copies\t${separation.copies}\t${separation.remaining}"
    }

    internal fun <T> measure(name: String, action: () -> T): T {
        val pools = ManagementFactory.getMemoryPoolMXBeans().filter { it.type == MemoryType.HEAP }
        System.gc()
        val before = pools.sumOf { it.usage.used }
        pools.forEach { it.resetPeakUsage() }
        val start = System.nanoTime()
        val result = action()
        val duration = System.nanoTime() - start
        val peak = pools.sumOf { it.peakUsage.used } - before
        System.gc()
        rows += listOf("phase", name, duration / 1_000_000, peak shr 20, pools.sumOf { it.usage.used } - before shr 20).joinToString("\t")
        return result
    }

    internal fun run(program: ProgramLowering, constructions: Constructions, dispatches: Map<Int, Map<Int, Int>>) {
        val module = program.module
        val study = EscapeStudy(program, constructions, dispatches)
        measure("precise flow", study::follow)
        measure("escape", study::place)
        val reach = TypeReach(program, study.values, study.leaks.types)
        val identity = IdentityUse(program, study.values, dispatches, study.leaks.types, comparisons)
        measure("types") {
            reach.run()
            identity.run()
        }
        rows += "exhausted\t${study.solver.exhausted}\t${study.solver.analyzed.size}"
        val instrumentation = SiteInstrumentation(program)
        val sources = SourceFrames(module)
        val classes = program.classes.instantiated.associateBy { it.typeInfo }
        val facts = HashMap<Int, String>()
        for ((index, function) in module.functions.toList().withIndex()) {
            if (function.isDeclaration || index in study.arrays || index in dispatches) continue
            for (instruction in 0..<function.heads.size) {
                if (!study.isAllocation(function, instruction)) continue
                val placement = study.placement(index, instruction) ?: UNREACHED
                val array = study.arrays[function.first[instruction]]
                val type = if (array != null) program.classes.array(array).typeInfo else typeOf(function, instruction) ?: continue
                val description = facts.getOrPut(type) { describe(program, constructions, reach, identity, classes[type], type) }
                val position = sources.at(function, instruction).firstOrNull()?.position.orEmpty()
                val id = instrumentation.count(function, instruction, type, array)
                rows += listOf("site", id, placement.isConfined, placement.isReturned, placement.isCarried, placement.outcomes, description, describe(function), position).joinToString("\t")
            }
        }
        finish = instrumentation::complete
    }

    private fun typeOf(function: MirFunction, call: Int): Int? =
        function.extra[function.second[call]].takeIf { function.op(it) == MirOp.GLOBAL_ADDRESS }?.let { function.first[it] }

    private fun describe(program: ProgramLowering, constructions: Constructions, reach: TypeReach, identity: IdentityUse, info: ClassInfo?, type: Int): String {
        val shape = program.fields.shape(type)
        val name = program.module.globals[type].name.removePrefix("type:")
        val declaration = info?.supertypes?.singleOrNull()
        val kind = when {
            name.startsWith("frame:") -> SiteKind.FRAME
            info?.closure != null -> SiteKind.LAMBDA
            info != null && info.layout.elementSize != 0 -> SiteKind.ARRAY
            declaration != null && (shape == null || program.types.isUnboxed(declaration)) -> SiteKind.BOX
            else -> SiteKind.CLASS
        }
        val hasSubclasses = kind == SiteKind.CLASS && declaration != null && program.dispatch.inheriting(declaration).size > 1
        val isValue = shape != null && shape.all.isNotEmpty() && !hasSubclasses && shape.all.all { constructions.stability(it.number) != Constructions.CHANGING }
        val size = info?.layout?.instanceSize ?: 0
        return listOf(kind, name, size, isValue, type in identity, type in reach.leaked, reach.isAcyclic(type), reach.isShared(type)).joinToString("\t")
    }

    private companion object {
        val UNREACHED = Placement(isConfined = false, isReturned = false, isCarried = false, outcomes = 0)
    }
}
