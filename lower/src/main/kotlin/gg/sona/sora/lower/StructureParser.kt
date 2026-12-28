package gg.sona.sora.lower

internal class StructureParser(text: String) {
    private val tokens = TOKEN.findAll(text).map { it.value }.toList()
    private var position = 0

    fun parse(): StructureShape? = try {
        type().takeIf { position == tokens.size }
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun type(): StructureShape {
        if (tokens.getOrNull(position) == "struct" || tokens.getOrNull(position) == "union") return aggregate(tokens[position++] == "union")
        val words = ArrayList<String>()
        while (tokens.getOrNull(position) in WORDS) words.add(tokens[position++])
        if (take("*")) return StructureShape.scalar(Long.SIZE_BYTES)
        val name = words.filterNot(SIGNS::contains).joinToString(" ")
        return requireNotNull(SCALARS[name]?.takeIf { words.isNotEmpty() })
    }

    private fun aggregate(isUnion: Boolean): StructureShape {
        require(take("{"))
        val members = ArrayList<StructureShape>()
        while (!take("}")) members.add(member())
        val attributes = attributes()
        val isPacked = "packed" in attributes
        val fields = ArrayList<StructureField>()
        var size = 0
        var alignment = attributes.firstNotNullOfOrNull { ALIGNED.matchEntire(it)?.groupValues?.get(1)?.toInt() } ?: 1
        for (member in members) {
            val offset = if (isUnion) 0 else if (isPacked) size else align(size, member.alignment)
            fields.addAll(member.movedTo(offset))
            size = maxOf(size, offset + member.size)
            if (!isPacked) alignment = maxOf(alignment, member.alignment)
        }
        return StructureShape(align(size, alignment), alignment, fields)
    }

    private fun member(): StructureShape {
        val element = type()
        if (tokens.getOrNull(position)?.first()?.let { it.isLetter() || it == '_' } == true && !isAttribute()) position++
        var count = 1
        while (take("[")) {
            count = Math.multiplyExact(count, tokens[position++].toInt())
            require(take("]"))
        }
        require(take(";"))
        return element.repeated(count)
    }

    private fun attributes(): List<String> = buildList {
        while (isAttribute()) {
            val attribute = tokens[position++].removePrefix(ATTRIBUTE).removeSuffix("))")
            require(attribute == "packed" || ALIGNED.matches(attribute))
            add(attribute)
        }
    }

    private fun isAttribute(): Boolean = tokens.getOrNull(position)?.startsWith(ATTRIBUTE) == true

    private fun take(token: String): Boolean = (tokens.getOrNull(position) == token).also { if (it) position++ }

    private fun align(offset: Int, alignment: Int): Int = (offset + alignment - 1) / alignment * alignment

    private companion object {
        const val ATTRIBUTE = "__attribute__(("
        val TOKEN = Regex("""__attribute__\(\([^()]*(?:\([^()]*\))?\)\)|\w+|\S""")
        val ALIGNED = Regex("""aligned\((\d+)\)""")
        val SIGNS = setOf("signed", "unsigned")
        val WORDS = SIGNS + setOf("_Bool", "bool", "char", "short", "int", "long", "float", "double", "void", "__int128")
        val SCALARS = mapOf(
            "_Bool" to 1, "bool" to 1, "char" to 1, "short" to 2, "" to 4, "int" to 4, "long" to 8, "long long" to 8,
        ).mapValues { StructureShape.scalar(it.value) } + mapOf(
            "float" to StructureShape.scalar(Float.SIZE_BYTES, isFloating = true),
            "double" to StructureShape.scalar(Double.SIZE_BYTES, isFloating = true),
        )
    }
}
