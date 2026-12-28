package typetests

import kotlin.reflect.KClass

fun main() {
    val function = { it: Int -> it + 1 }
    val values = listOf(Cat(), Dog(), Fish(), Pet(), "text", 1, 2L, 'c', intArrayOf(1), arrayOf("a"), function, null, Any())
    val types = listOf<KClass<*>>(
        Animal::class, Pet::class, Quiet::class, Cat::class, Unused::class, String::class, Int::class, Number::class,
        Comparable::class, CharSequence::class, IntArray::class, Array::class, Function1::class, Any::class, function::class,
    )
    for (type in types) println(values.joinToString("") { if (type.isInstance(it)) "x" else "." })
    println(Cat()::class.isInstance(Cat()))
    println(Pet()::class.isInstance(Cat()))
    println(Cat()::class.isInstance(Pet()))
}
