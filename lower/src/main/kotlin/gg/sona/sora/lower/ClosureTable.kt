package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Slot

internal class ClosureTable(private val program: ProgramLowering) {
    private val closures = HashMap<Pair<Declaration, Declaration>, ClassInfo>()
    private val conversions = HashMap<Triple<Declaration, SourceFile, String>, ClassInfo>()
    private val instances = HashMap<ClassInfo, Int>()

    fun of(scope: Scope, tree: IrTree, node: Int, method: Declaration, type: Declaration, boundCount: Int, reflection: Reflection?): ClassInfo {
        val function = scope.declare(tree, node)
        return closures.getOrPut(function to method) { create(function, method, type, boundCount, reflection) }
    }

    fun instance(type: ClassInfo): Int = instances.getOrPut(type) {
        program.statics.instance(type.layout.name, type.typeInfo, checkNotNull(type.closure).shape)
    }

    fun conversion(scope: Scope, type: Declaration): ClassInfo {
        val source = scope.root.source
        val container = program.classes.names.containerOfConversion(scope, type)
        return conversions.getOrPut(Triple(type, source, container)) { convert(type) { program.classes.names.ofConversion(source, container, type) } }
    }

    private fun convert(type: Declaration, nameOf: () -> TypeName): ClassInfo {
        val method = program.resolver.abstractFunction(type)
        val signature = program.signature(method)
        val name = "convert:${type.name}"
        val shape = ClassShape(name, null, listOf(method to Representation.REFERENCE), program.fields)
        val index = program.lowered(name, signature, method.scope, isSuspend = method.isSuspend, isShared = true) { thunks.convert(method, shape.own.single(), signature) }
        val closure = Closure(listOf(method), index, signature, shape, 1, emptyList(), listOf(method), Reflection(listOf(type), 1))
        return program.classes.closure(name, type, listOf(type), closure, nameOf = nameOf)
    }

    private fun create(function: Declaration, method: Declaration, type: Declaration, boundCount: Int, reflection: Reflection?): ClassInfo {
        val name = "${function.source.packageName}.${function.uniqueName}"
        val parameters = program.types.ofParameters(function)
        val captures = program.captures.of(function)
        val fields = List(boundCount) { index -> function.tree[function.parameters[index], Slot.SYMBOL] as Any to parameters[index] } +
            captures.map { it.symbol as Any to it.representation }
        val shape = ClassShape("closure:${function.scope.unit}:$name", null, fields, program.fields)
        val signature = program.suspending(function, Signature(listOf(Representation.REFERENCE) + parameters.drop(boundCount), program.types.ofReturn(function)))
        val index = program.lowered("closure:$name", signature, function.scope, isSuspend = function.isSuspend) {
            lowerClosure(function, signature, shape, boundCount)
        }
        if (program.manual?.isPermanent(function) == true) program.manualFunctions.keepApart(index)
        val plain = if (method.isSuspend && method.isSynthetic) program.resolver.functionNamed("kotlin/Function${method.regularParameterCount + 1}") else null
        val methods = listOf(method) + plain?.functions.orEmpty()
        val callable = if (reflection == null) null else program.resolver.classNamed("kotlin.reflect", "KFunction")
        val closure = Closure(methods, index, signature, shape, boundCount, captures, fields.map { it.first }, reflection)
        return program.classes.closure(name, function, listOfNotNull(type, plain, callable), closure)
    }
}
