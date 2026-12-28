package gg.sona.sora.lower

internal class StaticStorage(
    val global: Int,
    val shape: ClassShape,
    val initializer: LazyInitializer?,
    val accessor: Int = SHARED,
    val isDeferred: Boolean = false,
) {
    val isThreadLocal: Boolean get() = accessor != SHARED

    private companion object {
        const val SHARED = -1
    }
}
