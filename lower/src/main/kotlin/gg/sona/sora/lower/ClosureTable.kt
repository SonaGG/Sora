package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.FunctionFlag

internal class ClosureTable(private val program: ProgramLowering) {
    private val closures = HashMap<Pair<Declaration, Declaration>, ClassInfo>()
    private val conversions = HashMap<Declaration, ClassInfo>()
    private val instances = HashMap<ClassInfo, Int>()

    fun of(scope: Scope, tree: IrTree, node: Int, method: Declaration, type: Declaration, boundCount: Int): ClassInfo {
        val function = scope.declare(tree, node)
        return closures.getOrPut(function to method) { create(function, method, type, boundCount) }
    }

    fun instance(type: ClassInfo): Int = instances.getOrPut(type) {
        program.statics.instance("closure:${type.name}", type.typeInfo, checkNotNull(type.closure).shape)
    }

    fun conversion(type: Declaration): ClassInfo = conversions.getOrPut(type) {
        val method = program.resolver.abstractFunction(type)
        val signature = program.signature(method)
        val name = "convert:${type.name}"
        val shape = ClassShape(name, null, listOf(method to Representation.REFERENCE))
        val index = program.lowered(name, signature, method.scope, FunctionFlag.MANAGED.mask) { thunks.convert(method, shape.own.single(), signature) }
        program.classes.closure(name, method, type, Closure(method, index, signature, shape, 0, emptyList(), listOf(method)))
    }

    private fun create(function: Declaration, method: Declaration, type: Declaration, boundCount: Int): ClassInfo {
        val name = "${function.source.packageName}.${function.uniqueName}"
        val parameters = program.types.ofParameters(function)
        val captures = program.captures.of(function)
        val fields = List(boundCount) { index -> function.tree[function.parameters[index], Slot.SYMBOL] as Any to parameters[index] } +
            captures.map { it.symbol as Any to it.representation }
        val shape = ClassShape("closure:$name", null, fields)
        val signature = Signature(listOf(Representation.REFERENCE) + parameters.drop(boundCount), program.types.ofReturn(function))
        val index = program.lowered("closure:$name", signature, function.scope, FunctionFlag.MANAGED.mask) {
            lowerClosure(function, signature, shape, boundCount)
        }
        return program.classes.closure(name, function, type, Closure(method, index, signature, shape, boundCount, captures, fields.map { it.first }))
    }
}
