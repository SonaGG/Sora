package gg.sona.sora.lower

class ExportedFunction(val name: String, val result: String, val parameters: List<String>) {
    override fun toString(): String = "$result $name(${parameters.joinToString().ifEmpty { "void" }});"
}
