package gg.sona.sora.interop

internal class Mangler {
    private val text = StringBuilder()

    fun constructor(constructor: ConstructorMetadata, owner: ClassMetadata): String = describe {
        val selector = constructor.annotations.firstOrNull { it.type == KnownClasses.objectiveConstructor }?.text("initSelector")
        if (selector != null) {
            text.append(OBJECTIVE).append(selector).append("#Constructor")
            return@describe
        }
        text.append("<init>")
        parameters(constructor.parameters, owner.isObjective, null)
        text.append("{}")
    }

    fun function(function: FunctionMetadata, owner: ClassMetadata?, parameters: TypeParameters?): String = describe {
        if (objective(function.annotations, function.receiver)) return@describe
        text.append(function.name)
        receiver(function.receiver, parameters)
        val isFactory = function.annotations.any { it.type == KnownClasses.objectiveFactory }
        parameters(function.parameters, isFactory || owner?.isObjective == true, parameters)
        typeParameters(parameters)
    }

    fun property(property: PropertyMetadata): String = describe {
        receiver(property.receiver, null)
        text.append("{}").append(property.name)
    }

    fun getter(property: PropertyMetadata): String = describe {
        if (objective(property.getter.annotations, property.receiver)) {
            text.append("#Accessor")
            return@describe
        }
        text.append(getterName(property.name))
        receiver(property.receiver, null)
        text.append("(){}")
    }

    fun setter(property: PropertyMetadata, owner: ClassMetadata?): String = describe {
        if (objective(checkNotNull(property.setter).annotations, property.receiver)) {
            text.append("#Accessor")
            return@describe
        }
        text.append(setterName(property.name))
        receiver(property.receiver, null)
        text.append('(')
        if (owner?.isObjective == true) text.append("value:")
        type(property.type, null)
        text.append("){}")
    }

    private inline fun describe(build: () -> Unit): String {
        text.setLength(0)
        build()
        return text.toString()
    }

    private fun objective(annotations: List<AnnotationMetadata>, receiver: ReceiverMetadata?): Boolean {
        val selector = annotations.firstOrNull { it.type == KnownClasses.objectiveMethod }?.text("selector") ?: return false
        if (receiver?.type?.type != null) text.append(receiver.type.type.simpleName).append('.')
        text.append(OBJECTIVE).append(selector)
        return true
    }

    private fun receiver(receiver: ReceiverMetadata?, parameters: TypeParameters?) {
        if (receiver == null) return
        text.append('@')
        type(receiver.type, parameters)
    }

    private fun parameters(list: List<ParameterMetadata>, isNamed: Boolean, parameters: TypeParameters?) {
        text.append('(')
        list.forEachIndexed { index, parameter ->
            if (index > 0) text.append(';')
            if (isNamed) text.append(parameter.name).append(':')
            type(parameter.type, parameters)
            if (parameter.elementType != null) text.append("...")
        }
        text.append(')')
    }

    private fun typeParameters(parameters: TypeParameters?) {
        text.append('{')
        parameters?.list?.forEachIndexed { index, parameter ->
            if (index > 0) text.append(';')
            text.append(index).append("§<")
            parameter.bounds.forEachIndexed { position, bound ->
                if (position > 0) text.append('&')
                type(bound, parameters)
            }
            text.append('>')
        }
        text.append('}')
    }

    private fun type(type: TypeMetadata, parameters: TypeParameters?) {
        if (type.type != null) text.append(type.type.qualifiedName)
        else text.append("0:").append(TypeParameters.index(parameters, type.parameter))
        if (type.arguments.isNotEmpty()) {
            text.append('<')
            type.arguments.forEachIndexed { index, argument ->
                if (index > 0) text.append(',')
                text.append(argument.projection.prefix)
                if (argument.type != null && argument.projection != Projection.STAR) type(argument.type, parameters)
            }
            text.append('>')
        }
        if (type.isNullable) text.append('?')
    }

    companion object {
        private const val OBJECTIVE = "objc:"

        fun getterName(property: String): String = "<get-$property>"

        fun setterName(property: String): String = "<set-$property>"
    }
}
