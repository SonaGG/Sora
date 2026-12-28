package gg.sona.sora.codegen

class CodegenUnit(
    val name: String,
    internal val functions: IntArray,
    internal val globals: IntArray,
    val weight: Long,
    val usesForeignCode: Boolean,
)
