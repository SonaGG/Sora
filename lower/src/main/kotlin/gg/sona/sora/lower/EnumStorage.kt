package gg.sona.sora.lower

internal class EnumStorage(
    private val instances: Map<Declaration, Int>,
    val values: Int,
    val initializer: LazyInitializer?,
    createEntries: (Int) -> Int,
) {
    val size: Int get() = instances.size

    val entries: Int by lazy { createEntries(values) }

    fun instance(entry: Declaration): Int = instances.getValue(entry)
}
