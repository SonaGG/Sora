package gg.sona.sora.fuzz.generate

class ClassWriter(private val program: Program, private val expressions: Expressions, private val lines: Lines, private val statements: Statements, private val functions: FunctionWriter) {
    private val statics = StaticWriter(program, expressions, lines, statements)
    private val choices = program.choices
    private var constants = emptyList<Variable>()

    fun hierarchy(parent: ClassModel?) {
        val forms = when (parent?.form) {
            null -> ClassForm.entries - ClassForm.OBJECT
            ClassForm.INTERFACE -> CONCRETE + ClassForm.VALUE + ClassForm.ENUM
            else -> CONCRETE
        }
        val model = ClassModel(program.name("C"), choices.pick(forms), parent)
        if (model.form != ClassForm.INTERFACE && model.form != ClassForm.OBJECT) {
            val count = if (model.form == ClassForm.VALUE) 1..1 else 1..4
            repeat(choices.count(count)) { model.fields.add(field(model.form)) }
        }
        if (model.form == ClassForm.ENUM) repeat(choices.count(1..4)) { model.entries.add("E$it") }
        write(model)
        program.globals.addAll(constants)
        constants = emptyList()
        if (parent != null) parent.children.add(model)
        val children = if (model.isAbstract) 1..3 else 0..2
        if (model.isAbstract || model.form == ClassForm.PLAIN) repeat(choices.count(children)) { hierarchy(model) }
        program.classes.add(model)
    }

    private fun field(form: ClassForm): Variable {
        val isMutable = form != ClassForm.VALUE && form != ClassForm.ENUM && choices.chance(60)
        val type = program.field(isMutable)
        val isPrinted = form == ClassForm.DATA || form == ClassForm.VALUE
        return Variable(program.name("f"), if (isPrinted && type.kind == Kind.ARRAY) type.copy(kind = Kind.LIST) else type, isMutable)
    }

    private fun write(model: ClassModel) {
        lines.block("${header(model)} {") {
            if (model.form == ClassForm.ENUM) {
                lines.add(model.entries.joinToString(postfix = ";") { entry -> "$entry(${model.fields.joinToString { expressions.literals.of(it.type) }})" })
            }
            val scope = { limit: Int -> Scope(null, isSuspending = false, weight = 1, limit, variables = program.globals + model.allFields + Variable(RECEIVER, Type(Kind.CLASS, declared = model))) }
            if (model.form in EXTENSIBLE) extras(model, scope)
            inherited(model).filter { it.isAbstract && !model.isAbstract || choices.chance(40) }.forEach { method(it, "override ", scope(it.order)) }
            repeat(choices.count(0..3)) {
                val function = FunctionModel(program.name("method"), List(choices.count(0..2)) { program.type(1) }, program.type(1), program.order())
                function.cost = METHOD_COST
                function.isAbstract = model.isAbstract && choices.chance(60)
                val isOpen = model.form == ClassForm.PLAIN || model.form == ClassForm.ABSTRACT
                if (function.isAbstract) lines.add("${if (model.form == ClassForm.INTERFACE) "" else "abstract "}${signature(function, parameters(function))}")
                else method(function, if (isOpen) "open " else "", scope(function.order))
                model.methods.add(function)
            }
            if (model.form != ClassForm.OBJECT && choices.chance(35)) {
                lines.block("companion object {") { constants = statics.members("${model.name}.", Type(Kind.CLASS, declared = model).takeUnless { model.isAbstract }) }
            }
            if (model.form == ClassForm.PLAIN) {
                lines.add("override fun toString(): String = \"${model.name}(\" + ${model.allFields.joinToString(" + \",\" + ") { "text(${it.name})" }} + \")\"")
            }
        }
    }

    private fun inherited(model: ClassModel): List<FunctionModel> {
        val parent = model.parent ?: return emptyList()
        return parent.allMethods
    }

    private fun extras(model: ClassModel, scope: (Int) -> Scope) {
        repeat(choices.count(0..2)) {
            val type = program.scalar()
            val variable = Variable(program.name("g"), type, isMutable = true)
            lines.add("var ${variable.name}: ${type.name} = ${expressions.of(type, scope(0).withoutReceiver(), 2)}")
            model.extras.add(variable)
        }
        if (choices.chance(20)) lines.add("init { trace(\"${model.name} \"${model.fields.joinToString("") { " + text(${it.name})" }}) }")
    }

    private fun header(model: ClassModel): String {
        val keyword = when (model.form) {
            ClassForm.INTERFACE -> "interface"
            ClassForm.ABSTRACT -> "abstract class"
            ClassForm.PLAIN -> "open class"
            ClassForm.DATA -> "data class"
            ClassForm.VALUE -> "value class"
            ClassForm.ENUM -> "enum class"
            ClassForm.OBJECT -> "data object"
        }
        val fields = model.fields.joinToString { "${if (it.isMutable) "var" else "val"} ${it.name}: ${it.type.name}" }
        val constructor = if (model.form == ClassForm.INTERFACE || model.form == ClassForm.OBJECT) "" else "($fields)"
        val parent = model.parent ?: return "$keyword ${model.name}$constructor"
        val arguments = if (parent.form == ClassForm.INTERFACE) "" else "(${parent.fields.joinToString { expressions.literals.of(it.type) }})"
        return "$keyword ${model.name}$constructor : ${parent.name}$arguments"
    }

    private fun method(function: FunctionModel, modifiers: String, scope: Scope) {
        val parameters = parameters(function)
        lines.block("${functions.request()}$modifiers${signature(function, parameters)} {") {
            lines.add("val $RECEIVER = this")
            program.measured(METHOD_COST) {
                val inner = Scope(function.result, isSuspending = false, weight = 1, scope.order, variables = scope.variables + parameters)
                statements.block(inner, 0..3, 1)
                lines.add("return ${expressions.of(function.result, inner, 3)}")
            }
        }
    }

    private fun parameters(function: FunctionModel): List<Variable> = function.parameters.mapIndexed { index, type -> Variable("a$index", type) }

    private fun signature(function: FunctionModel, parameters: List<Variable>): String =
        "fun ${function.name}(${parameters.joinToString { "${it.name}: ${it.type.name}" }}): ${function.result.name}"

    private companion object {
        const val RECEIVER = "self"
        const val METHOD_COST = 200
        val CONCRETE = listOf(ClassForm.PLAIN, ClassForm.DATA, ClassForm.OBJECT)
        val EXTENSIBLE = setOf(ClassForm.PLAIN, ClassForm.ABSTRACT, ClassForm.ENUM, ClassForm.OBJECT)
    }
}
