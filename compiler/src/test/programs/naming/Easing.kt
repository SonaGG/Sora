package naming

fun interface Easing {
    operator fun invoke(value: Float): Float

    companion object {
        val LINEAR = Easing { it }
        val SMOOTH = Easing { it * it }
        val NAMED = object : Easing {
            override fun invoke(value: Float): Float = value
        }

        operator fun invoke(scale: Float, block: (Float) -> Float): Easing = object : Easing {
            override fun invoke(value: Float): Float = block(value) * scale
        }

        fun both(first: Easing, second: Easing): Easing = Easing { first(second(it)) }
    }
}
