package naming

class Task(private val base: Int) {
    var changed: () -> Int = { base }
        set(value) {
            field = { value() + 1 }
        }

    constructor(text: String) : this(text.length) {
        show("secondary constructor", { text })
    }

    suspend fun work(): () -> Int = { base }

    fun convert(block: () -> Unit): Runnable = Runnable(block)

    val delegated: () -> Int by lazy { { base } }

    fun reference(): Any = ::convert

    companion object {
        val shared = { 1 }

        init {
            show("companion initializer", { 2 })
        }
    }
}
