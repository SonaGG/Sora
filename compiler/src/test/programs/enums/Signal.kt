package enums

enum class Signal(level: Int) {
    LOW(1),
    HIGH(2);

    init {
        println("signal $level")
    }

    object Tower {
        init {
            println("tower")
        }

        fun locate() = "hill"
    }

    companion object {
        init {
            println("signals")
        }

        fun count() = entries.size
    }
}
