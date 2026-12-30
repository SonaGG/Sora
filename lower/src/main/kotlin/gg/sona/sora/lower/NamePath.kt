package gg.sona.sora.lower

internal class NamePath private constructor(
    private val outer: NamePath?,
    private val part: String,
    private val isVariable: Boolean,
    val isLocal: Boolean,
    val isInlined: Boolean,
) {
    val text: String by lazy(LazyThreadSafetyMode.NONE) {
        generateSequence(this) { it.outer }.filter { it.outer != null && !(isInlined && it.isVariable) }.toList().asReversed().joinToString("$") { it.part }
    }

    fun append(part: String, isVariable: Boolean = false): NamePath = NamePath(this, part, isVariable, isLocal, isInlined)

    fun local(): NamePath = if (isLocal) this else NamePath(outer, part, isVariable, isLocal = true, isInlined)

    fun inlined(function: String): NamePath = NamePath(this, "\$inlined$$function", isVariable = false, isLocal = true, isInlined = true)

    companion object {
        val ROOT = NamePath(null, "", isVariable = false, isLocal = false, isInlined = false)
    }
}
