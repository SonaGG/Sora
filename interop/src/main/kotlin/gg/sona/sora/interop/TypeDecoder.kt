package gg.sona.sora.interop

import gg.sona.sora.klib.MalformedKlibException

internal class TypeDecoder(private val cursor: MetadataCursor, private val names: MetadataNames) {
    fun read(): TypeMetadata {
        var type: ClassName? = null
        var parameter = 0
        var isNullable = false
        var arguments: ArrayList<ArgumentMetadata>? = null
        var annotations: ArrayList<AnnotationMetadata>? = null
        cursor.nested { field ->
            when (field) {
                2 -> arguments = (arguments ?: ArrayList(2)).also { it.add(readArgument()) }
                3 -> isNullable = boolean()
                6 -> type = names.className(int())
                7 -> parameter = int()
                5, 8 -> throw MalformedKlibException("Interop type is flexible")
                9, 12 -> throw MalformedKlibException("Interop type is not expanded")
                100, ANNOTATION -> annotations = (annotations ?: ArrayList(1)).also { it.add(readAnnotation()) }
                else -> skip()
            }
        }
        return TypeMetadata(type, parameter, isNullable, arguments.orEmpty(), annotations.orEmpty())
    }

    fun readParameter(): TypeParameterMetadata {
        var id = 0
        var name = 0
        var isReified = false
        var variance = Projection.INVARIANT.ordinal
        val bounds = ArrayList<TypeMetadata>(1)
        val annotations = ArrayList<AnnotationMetadata>(0)
        cursor.nested { field ->
            when (field) {
                1 -> id = int()
                2 -> name = int()
                3 -> isReified = boolean()
                4 -> variance = int()
                5 -> bounds.add(read())
                6 -> rejectTable()
                100, ANNOTATION -> annotations.add(readAnnotation())
                else -> skip()
            }
        }
        val flags = (if (annotations.isEmpty()) 0 else 1) or (variance shl 1) or (if (isReified) 1 shl 3 else 0)
        return TypeParameterMetadata(id, names.string(name), flags, bounds, annotations)
    }

    fun readAnnotation(): AnnotationMetadata {
        var type = 0
        val argumentNames = ArrayList<String>(1)
        val values = ArrayList<ValueMetadata>(1)
        cursor.nested { field ->
            when (field) {
                1 -> type = int()
                2 -> nested { part ->
                    when (part) {
                        1 -> argumentNames.add(names.string(int()))
                        2 -> values.add(readValue())
                        else -> skip()
                    }
                }
                else -> skip()
            }
        }
        if (values.size != argumentNames.size) throw MalformedKlibException("Annotation ${names.className(type)} has an incomplete argument")
        return AnnotationMetadata(names.className(type), argumentNames, values)
    }

    fun readValue(): ValueMetadata {
        var kind = ValueKind.BYTE
        var isUnsigned = false
        var bits = 0L
        var text: String? = null
        var type: ClassName? = null
        var annotation: AnnotationMetadata? = null
        val elements = ArrayList<ValueMetadata>(0)
        cursor.nested { field ->
            when (field) {
                1 -> kind = select(int())
                2 -> bits = signed()
                3 -> bits = fixed32().toLong()
                4 -> bits = fixed64()
                5, 7 -> text = names.string(int())
                6 -> type = names.className(int())
                8 -> annotation = readAnnotation()
                9 -> elements.add(readValue())
                10 -> isUnsigned = int() and 1 != 0
                11 -> if (int() != 0) throw MalformedKlibException("Interop annotation refers to an array class")
                else -> skip()
            }
        }
        return ValueMetadata(kind, isUnsigned, bits, text, type, annotation, elements)
    }

    fun rejectTable(): Nothing = throw MalformedKlibException("Interop metadata uses a type table")

    private fun readArgument(): ArgumentMetadata {
        var projection = Projection.INVARIANT
        var type: TypeMetadata? = null
        cursor.nested { field ->
            when (field) {
                1 -> projection = Projection.entries[int()]
                2 -> type = read()
                3 -> rejectTable()
                else -> skip()
            }
        }
        if (type == null && projection != Projection.STAR) throw MalformedKlibException("Interop type argument has no type")
        return ArgumentMetadata(projection, type)
    }

    private fun select(kind: Int): ValueKind =
        ValueKind.entries.getOrNull(kind) ?: throw MalformedKlibException("Unknown annotation value kind $kind")

    private companion object {
        const val ANNOTATION = 170
    }
}
