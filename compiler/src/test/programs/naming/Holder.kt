package naming

class Holder {
    val lambda = { value: Int -> value + 1 }
    val lazily by lazy { { value: Int -> value * 2 } }
    private val anonymous = object {
        val inner = object : Runnable {
            override fun run() = Unit
        }
    }
    val converted = Runnable { }

    init {
        class Setup
        show("in initializer", Setup())
        show("initializer lambda", { 1 })
    }

    fun outer(): Any = anonymous

    fun inner(): Any = anonymous.inner

    fun local(): Any {
        class Local {
            inner class Deep

            val deep = Deep()
            val lambda = { this }
        }
        show("deep", Local().deep)
        show("lambda in local", Local().lambda)
        return Local()
    }

    val getter: Any get() = { 5 }
}
