package naming

import kotlin.properties.Delegates

private val top = { 1 }
private val topObject = object {}
private val topConverted = Runnable { }
private val topLazy by lazy { { 1 } }
private var observed: Any by Delegates.observable({ 1 }) { _, _, _ -> }

fun show(name: String, value: Any) =
    println("$name: ${value.toString().substringBefore('@')} ${value::class.simpleName} ${value::class.qualifiedName} ${value::class.toString().substringBefore('@')}")

fun <T> generic(value: T): () -> T = { value }

private fun conversions() {
    val block = { }
    val order = { first: Int, second: Int -> first - second }
    show("function value", Runnable(block))
    show("function value in class", Task(1).convert(block))
    show("comparator value", Comparator(order))
}

private fun locals() {
    val first = { 1 }
    val second = { { 2 } }
    show("first", first)
    show("second", second)
    show("third", second())
    fun local() = { 3 }
    show("from local", local())
    show("local reference", ::local)
    val delegated by lazy { { 4 } }
    show("delegated", delegated)
    val nested = object {
        val value = object {
            val deep = { 5 }
        }

        fun create() = object {}
    }
    show("nested", nested)
    show("nested value", nested.value)
    show("nested lambda", nested.value.deep)
    show("nested function", nested.create())
}

private fun references() {
    show("reference", ::show)
    show("bound", "abc"::length)
    show("constructor", ::Holder)
    show("suspend", suspend { 1 })
    show("sequence", sequence { yield(1) })
}

fun main() {
    show("linear", Easing.LINEAR)
    show("smooth", Easing.SMOOTH)
    show("named", Easing.NAMED)
    show("invoke", Easing(2f) { it })
    show("both", Easing.both(Easing.LINEAR, Easing.SMOOTH))
    show("comparator", Comparator<Int> { a, b -> a - b })
    val holder = Holder()
    show("lambda", holder.lambda)
    show("lazily", holder.lazily)
    show("anonymous", holder.outer())
    show("inner", holder.inner())
    show("converted", holder.converted)
    show("local", holder.local())
    show("getter", holder.getter)
    show("top", top)
    show("top object", topObject)
    show("top converted", topConverted)
    show("top lazy", topLazy)
    show("observed", observed)
    show("generic", generic(3))
    show("custom", Phase.CUSTOM::class)
    show("custom value", Phase.CUSTOM)
    show("action", Phase.CUSTOM.action)
    show("plain action", Phase.PLAIN.action)
    val task = Task("text")
    show("property", task.changed)
    task.changed = { 1 }
    show("setter", task.changed)
    show("companion", Task.shared)
    show("member delegate", task.delegated)
    show("member reference", task.reference())
    locals()
    references()
    conversions()
    sites()
}
