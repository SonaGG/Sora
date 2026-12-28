package gg.sona.sora.lower

internal class ForeignMember(val offset: Long, val bitCount: Int, val isArray: Boolean) {
    val isBitField: Boolean get() = bitCount != 0

    companion object {
        private const val STRUCT = "kotlinx.cinterop.internal/CStruct."
        private const val ENUM_VARIABLE = "kotlinx.cinterop/CEnumVar"

        fun of(accessor: Declaration, resolver: Resolver): ForeignMember? {
            if (!accessor.function.isExternal) return null
            Annotations.numbers(accessor, "${STRUCT}MemberAt")?.let { return ForeignMember(it.first(), 0, isArray = false) }
            Annotations.numbers(accessor, "${STRUCT}ArrayMemberAt")?.let { return ForeignMember(it.first(), 0, isArray = true) }
            Annotations.numbers(accessor, "${STRUCT}BitField")?.let { [offset, size] -> return ForeignMember(offset, size.toInt(), isArray = false) }
            val owner = accessor.owner?.takeIf { it.simpleName == "Var" } ?: return null
            return if (resolver.superclass(owner)?.name == ENUM_VARIABLE) ForeignMember(0, 0, isArray = false) else null
        }
    }
}
