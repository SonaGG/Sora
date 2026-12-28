package reflection

import kotlin.reflect.KTypeParameter
import kotlin.reflect.typeOf

inline fun <reified T> nullable() = typeOf<T?>()

inline fun <reified T> listed() = nullable<List<T>>()

fun <Element> elements() = listed<Set<Element>>()

fun <Element> elements(first: Element) = if (first == null) typeOf<Set<Element>>() else typeOf<List<Set<Element>>?>()

fun <Bound> bounded(): KTypeParameter where Bound : CharSequence, Bound : Comparable<String> = typeOf<List<Bound>>().arguments.single().type?.classifier as KTypeParameter

inline fun <reified T : Any> definite() = typeOf<T>()

fun main() {
    println(typeOf<Int>())
    println(typeOf<Map<in Number, Array<out String?>>?>())
    println(typeOf<List<*>>())
    println(typeOf<(Int) -> Unit>())
    println(typeOf<Array<IntArray>>())
    println(nullable<String>() == typeOf<String?>())
    println(nullable<String?>() == typeOf<String?>())
    println(listed<Int>())
    println(typeOf<List<Int>>() == typeOf<List<Int?>>())
    println(typeOf<List<Int>>().hashCode() == typeOf<List<Int>>().hashCode())
    println(typeOf<List<Int>>().arguments)
    println(typeOf<List<Int>>().classifier == List::class)
    println(typeOf<Int?>().isMarkedNullable)
    println(elements<Int>())
    println(elements<Int>() == elements<String>())
    println(elements<Int>() == elements(1))
    println(Pair<Int, String>().first())
    println(Pair<Int, String>().second())
    println(definite<Pair<Int, String>>())
    println(bounded<String>().upperBounds)
    println(bounded<String>().variance)
}
