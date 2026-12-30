package naming

inline fun inlined(crossinline block: () -> Unit): Runnable = object : Runnable {
    override fun run() = block()
}

inline fun outer(crossinline block: () -> Unit): Runnable = inlined { block() }

inline fun <T> apply(block: () -> T): T = block()

inline fun kept(noinline block: () -> Int): () -> Int = block

inline fun defaulted(block: () -> Any = { { 1 } }): Any = block()

inline fun local(): Any {
    val value = { object {} }
    return value
}

inline fun twice(block: (Int) -> Any): List<Any> = listOf(block(1), block(2))
