package gg.sona.sora.fuzz.generate

class Literals(private val program: Program) {
    private val choices = program.choices

    fun of(type: Type): String {
        if (type.isNullable && choices.chance(40)) return "none<${type.required.name}>()"
        return when (type.kind) {
            Kind.INT -> choices.pick(INTS)
            Kind.LONG -> choices.pick(LONGS)
            Kind.DOUBLE -> choices.pick(DOUBLES)
            Kind.FLOAT -> choices.pick(FLOATS)
            Kind.BYTE -> choices.pick(BYTES)
            Kind.SHORT -> choices.pick(SHORTS)
            Kind.UINT -> choices.pick(UINTS)
            Kind.ULONG -> choices.pick(ULONGS)
            Kind.UBYTE -> choices.pick(UBYTES)
            Kind.USHORT -> choices.pick(USHORTS)
            Kind.CHAR -> choices.pick(CHARS)
            Kind.BOOLEAN -> choices.pick(BOOLEANS)
            Kind.STRING -> choices.pick(STRINGS)
            Kind.ANY -> of(program.scalar())
            Kind.LIST -> collection("listOf", type)
            Kind.MUTABLE_LIST -> collection("mutableListOf", type)
            Kind.ARRAY -> array(type)
            Kind.MAP -> "mutableMapOf<Int, ${argument(type).name}>()"
            Kind.BOX -> "Box<${argument(type).name}>(${of(argument(type))})"
            Kind.FUNCTION -> "({ _: Int -> ${of(argument(type))} })"
            Kind.CLASS -> instance(checkNotNull(type.declared))
        }
    }

    fun hidden(type: Type): String {
        val value = of(type)
        return if (type.kind.isScalar && !type.isNullable && choices.chance(HIDDEN)) "opaque($value, ${of(type)})" else value
    }

    fun concrete(model: ClassModel): ClassModel {
        var current = model
        while (current.isAbstract) current = choices.pick(current.children)
        return current
    }

    private fun instance(model: ClassModel): String {
        val concrete = concrete(model)
        if (concrete.form == ClassForm.OBJECT) return concrete.name
        if (concrete.form == ClassForm.ENUM) return "${concrete.name}.${choices.pick(concrete.entries)}"
        return "${concrete.name}(${concrete.fields.joinToString { if (it.type.isNullable) "none<${it.type.required.name}>()" else of(it.type) }})"
    }

    private fun collection(function: String, type: Type): String {
        val element = argument(type)
        return List(choices.count(0..4)) { of(element) }.joinToString(prefix = "$function<${element.name}>(", postfix = ")")
    }

    private fun array(type: Type): String {
        val element = argument(type)
        val function = element.name.replaceFirstChar(Char::lowercase) + "ArrayOf"
        return List(choices.count(0..5)) { of(element) }.joinToString(prefix = "$function(", postfix = ")")
    }

    private fun argument(type: Type): Type = checkNotNull(type.argument)

    private companion object {
        const val HIDDEN = 35
        val INTS = listOf("0", "1", "2", "3", "(-1)", "7", "10", "31", "32", "33", "63", "64", "100", "255", "(-128)", "65535", "1000003", "Int.MAX_VALUE", "Int.MIN_VALUE", "(-2)")
        val LONGS = listOf("0L", "1L", "2L", "(-1L)", "5L", "63L", "64L", "255L", "4294967295L", "4294967296L", "(-2147483649L)", "Long.MAX_VALUE", "Long.MIN_VALUE", "1000000007L")
        val DOUBLES = listOf("0.0", "1.0", "(-1.0)", "0.5", "(-0.0)", "3.75", "1e10", "1e-7", "1e300", "Double.NaN", "Double.POSITIVE_INFINITY", "Double.NEGATIVE_INFINITY", "Double.MAX_VALUE", "Double.MIN_VALUE", "2147483648.0", "9007199254740993.0", "0.1")
        val FLOATS = listOf("0f", "1f", "(-1f)", "0.5f", "(-0f)", "3.75f", "1e10f", "1e-7f", "Float.NaN", "Float.POSITIVE_INFINITY", "Float.NEGATIVE_INFINITY", "Float.MAX_VALUE", "Float.MIN_VALUE", "0.1f", "16777217f")
        val BYTES = listOf("0", "1", "-1", "127", "-128", "10").map { "($it).toByte()" }
        val SHORTS = listOf("0", "1", "-1", "32767", "-32768", "300").map { "($it).toShort()" }
        val UINTS = listOf("0u", "1u", "2u", "7u", "255u", "2147483648u", "UInt.MAX_VALUE", "3000000000u")
        val ULONGS = listOf("0uL", "1uL", "3uL", "4294967296uL", "9223372036854775808uL", "ULong.MAX_VALUE", "10000000000uL")
        val UBYTES = listOf("0", "1", "127", "128", "255").map { "$it.toUByte()" }
        val USHORTS = listOf("0", "1", "32768", "65535").map { "$it.toUShort()" }
        val CHARS = listOf("'a'", "'0'", "'Z'", "' '", "'\\u00e9'", "'\\u4e2d'", "'\\u0130'", "'~'")
        val BOOLEANS = listOf("false", "true")
        val STRINGS = listOf("\"\"", "\"a\"", "\"hello\"", "\"0\"", "\"-12\"", "\"caf\\u00e9\"", "\"\\u4e2d\\u6587\"", "\" x y \"", "\"\\ud83d\\ude00\"", "\"ABC\"", "\"1.5\"")
    }
}
