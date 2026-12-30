package naming

enum class Phase(val action: () -> Int) {
    PLAIN({ 1 }),
    CUSTOM({ 2 }) {
        override fun toString(): String = "custom"
    },
}
