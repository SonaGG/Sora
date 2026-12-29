package gg.sona.sora.fuzz.generate

data class Type(val kind: Kind, val argument: Type? = null, val declared: ClassModel? = null, val isNullable: Boolean = false) {
    val name: String
        get() = when (kind) {
            Kind.ARRAY -> "${checkNotNull(argument).name}Array"
            Kind.LIST, Kind.MUTABLE_LIST, Kind.BOX -> "${kind.typeName}<${checkNotNull(argument).name}>"
            Kind.MAP -> "${kind.typeName}<Int, ${checkNotNull(argument).name}>"
            Kind.CLASS -> checkNotNull(declared).name
            Kind.FUNCTION -> "(Int) -> ${checkNotNull(argument).name}"
            else -> kind.typeName
        }.let { if (!isNullable) it else if (kind == Kind.FUNCTION) "($it)?" else "$it?" }

    val required: Type get() = if (isNullable) copy(isNullable = false) else this

    companion object {
        val INT = Type(Kind.INT)
        val BOOLEAN = Type(Kind.BOOLEAN)
        val STRING = Type(Kind.STRING)
    }
}
