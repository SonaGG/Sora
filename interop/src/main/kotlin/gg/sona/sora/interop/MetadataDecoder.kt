package gg.sona.sora.interop

import gg.sona.sora.klib.MalformedKlibException

internal class MetadataDecoder(private val cursor: MetadataCursor, private val names: MetadataNames) {
    private val types = TypeDecoder(cursor, names)

    fun readClass(): ClassMetadata {
        var flags = DEFAULT_FLAGS
        var name = 0
        val supertypes = ArrayList<TypeMetadata>()
        val constructors = ArrayList<ConstructorMetadata>()
        val properties = ArrayList<PropertyMetadata>()
        val functions = ArrayList<FunctionMetadata>()
        val entries = ArrayList<EnumEntryMetadata>()
        val nested = ArrayList<String>()
        val annotations = ArrayList<AnnotationMetadata>(1)
        cursor.readMessage { field ->
            when (field) {
                1 -> flags = int()
                3 -> name = int()
                5 -> throw MalformedKlibException("Interop class has type parameters")
                6 -> supertypes.add(types.read())
                7 -> ints { nested.add(names.string(it)) }
                8 -> constructors.add(readConstructor())
                9 -> functions.add(readFunction())
                10 -> properties.add(readProperty())
                13 -> entries.add(readEntry())
                2 -> types.rejectTable()
                25, ANNOTATION -> annotations.add(types.readAnnotation())
                else -> skip()
            }
        }
        if (supertypes.isEmpty()) supertypes.add(TypeMetadata.of(KnownClasses.any))
        return ClassMetadata(
            names.className(name), flags, supertypes, constructors, properties, functions, entries, nested, annotations,
        )
    }

    fun readFunction(): FunctionMetadata {
        var flags = DEFAULT_FLAGS
        var name = 0
        var returnType: TypeMetadata? = null
        var receiver: TypeMetadata? = null
        val typeParameters = ArrayList<TypeParameterMetadata>(0)
        val parameters = ArrayList<ParameterMetadata>(4)
        val annotations = ArrayList<AnnotationMetadata>(1)
        val receiverAnnotations = ArrayList<AnnotationMetadata>(0)
        cursor.nested { field ->
            when (field) {
                2 -> name = int()
                3 -> returnType = types.read()
                4 -> typeParameters.add(types.readParameter())
                5 -> receiver = types.read()
                6 -> parameters.add(readParameter())
                7, 8 -> types.rejectTable()
                9 -> flags = int()
                13 -> rejectContext()
                12, ANNOTATION -> annotations.add(types.readAnnotation())
                34, FUNCTION_RECEIVER_ANNOTATION -> receiverAnnotations.add(types.readAnnotation())
                else -> skip()
            }
        }
        val result = returnType ?: throw MalformedKlibException("Interop function ${names.string(name)} has no return type")
        return FunctionMetadata(
            flags, names.string(name), result, typeParameters, receiver?.let { ReceiverMetadata(it, receiverAnnotations) }, parameters, annotations,
        )
    }

    fun readProperty(): PropertyMetadata {
        var flags = DEFAULT_PROPERTY_FLAGS
        var name = 0
        var type: TypeMetadata? = null
        var receiver: TypeMetadata? = null
        var getterFlags = NO_FLAGS
        var setterFlags = NO_FLAGS
        var value: ValueMetadata? = null
        val annotations = ArrayList<AnnotationMetadata>(0)
        val getterAnnotations = ArrayList<AnnotationMetadata>(1)
        val setterAnnotations = ArrayList<AnnotationMetadata>(1)
        val receiverAnnotations = ArrayList<AnnotationMetadata>(0)
        cursor.nested { field ->
            when (field) {
                2 -> name = int()
                3 -> type = types.read()
                4 -> throw MalformedKlibException("Interop property has type parameters")
                5 -> receiver = types.read()
                7 -> getterFlags = int()
                8 -> setterFlags = int()
                9, 10 -> types.rejectTable()
                11 -> flags = int()
                17 -> rejectContext()
                14, ANNOTATION -> annotations.add(types.readAnnotation())
                15, GETTER_ANNOTATION -> getterAnnotations.add(types.readAnnotation())
                16, SETTER_ANNOTATION -> setterAnnotations.add(types.readAnnotation())
                33, PROPERTY_RECEIVER_ANNOTATION -> receiverAnnotations.add(types.readAnnotation())
                CONSTANT -> value = types.readValue()
                else -> skip()
            }
        }
        val accessorFlags = flags and ACCESSOR_MASK
        val getter = AccessorMetadata(if (getterFlags == NO_FLAGS) accessorFlags else getterFlags, getterAnnotations)
        val setter = AccessorMetadata(if (setterFlags == NO_FLAGS) accessorFlags else setterFlags, setterAnnotations)
        return PropertyMetadata(
            flags, names.string(name), type ?: throw MalformedKlibException("Interop property ${names.string(name)} has no type"),
            receiver?.let { ReceiverMetadata(it, receiverAnnotations) },
            getter, setter.takeIf { flags and HAS_SETTER != 0 }, value, annotations,
        )
    }

    private fun readConstructor(): ConstructorMetadata {
        var flags = DEFAULT_FLAGS
        val parameters = ArrayList<ParameterMetadata>(1)
        val annotations = ArrayList<AnnotationMetadata>(0)
        cursor.nested { field ->
            when (field) {
                1 -> flags = int()
                2 -> parameters.add(readParameter())
                3, ANNOTATION -> annotations.add(types.readAnnotation())
                else -> skip()
            }
        }
        return ConstructorMetadata(flags, parameters, annotations)
    }

    private fun readParameter(): ParameterMetadata {
        var flags = 0
        var name = 0
        var type: TypeMetadata? = null
        var elementType: TypeMetadata? = null
        val annotations = ArrayList<AnnotationMetadata>(0)
        cursor.nested { field ->
            when (field) {
                1 -> flags = int()
                2 -> name = int()
                3 -> type = types.read()
                4 -> elementType = types.read()
                5, 6 -> types.rejectTable()
                7, ANNOTATION -> annotations.add(types.readAnnotation())
                else -> skip()
            }
        }
        val parameterType = type ?: throw MalformedKlibException("Interop parameter ${names.string(name)} has no type")
        return ParameterMetadata(flags, names.string(name), parameterType, elementType, annotations)
    }

    private fun readEntry(): EnumEntryMetadata {
        var name = 0
        val annotations = ArrayList<AnnotationMetadata>(1)
        cursor.nested { field ->
            when (field) {
                1 -> name = int()
                2, ANNOTATION -> annotations.add(types.readAnnotation())
                else -> skip()
            }
        }
        return EnumEntryMetadata(names.string(name), annotations)
    }

    private fun rejectContext(): Nothing = throw MalformedKlibException("Interop declaration has context parameters")

    private companion object {
        const val DEFAULT_FLAGS = 6
        const val DEFAULT_PROPERTY_FLAGS = 518
        const val NO_FLAGS = -1
        const val ACCESSOR_MASK = 0x3F
        const val HAS_SETTER = 1 shl 10
        const val ANNOTATION = 170
        const val FUNCTION_RECEIVER_ANNOTATION = 171
        const val CONSTANT = 173
        const val GETTER_ANNOTATION = 177
        const val SETTER_ANNOTATION = 178
        const val PROPERTY_RECEIVER_ANNOTATION = 183
    }
}
