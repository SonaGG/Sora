package gg.sona.sora.codegen

class CodegenUnit(
    val name: String,
    internal val functions: IntArray,
    internal val globals: IntArray,
    val weight: Long,
    val usesForeignCode: Boolean,
    internal val copies: IntArray = IntArray(0),
    internal val bodies: IntArray = IntArray(0),
    internal val data: IntArray = IntArray(0),
)
