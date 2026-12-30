package gg.sona.sora.codegen

data class CompileOptions(
    val target: Target,
    val level: OptimizationLevel,
    val output: OutputKind = OutputKind.OBJECT,
    val cpu: String = target.baselineCpu,
    val features: String = "",
    val compressedShift: Int = 3,
    val debuggable: Boolean = false,
    val vectors: VectorLevel = VectorLevel.AVX2,
    val shared: Boolean = false,
    val collects: Boolean = true,
)
