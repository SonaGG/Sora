@file:OptIn(ExperimentalAtomicApi::class)

package containers

import kotlin.concurrent.atomics.AtomicArray
import kotlin.concurrent.atomics.ExperimentalAtomicApi

fun gather(vararg items: Item): Array<out Item> = items

fun spreading() {
    val others = arrayOf<Item>(Berry("blue"))
    println(gather(Apple(), *others)[1].name)
    println(arrayOf(Apple(2), *others, Apple(3))[1].name)
    println(gather(*others)[0].name)
}

fun copying() {
    val target = arrayOf<Item>(Apple(), Apple(2))
    arrayOf<Item>(Berry("dark")).copyInto(target, 1)
    println(target[1].name)
    println(arrayOf<Item>(Berry("pale"), Apple()).copyOf()[0].name)
    println(arrayOf<Item>(Apple(), Berry("tiny")).copyOfRange(1, 2)[0].name)
    println(arrayOf<Item>(Apple()).copyOf(2)[1]?.name)
    println((arrayOf<Item>(Apple()) + Berry("late"))[1].name)
    println((emptyArray<Item>() + Berry("only"))[0].name)
}

fun filling() {
    val filled = arrayOf<Item>(Apple(), Apple(2))
    filled.fill(Berry("full"), 1)
    println(filled[1].name)
    val generated = Array<Item>(3) { if (it == 1) Berry("made") else Apple(it) }
    println(generated.joinToString { it.name })
}

fun absence() {
    val sparse = arrayOfNulls<Item>(2)
    sparse[0] = Apple()
    println("${sparse[0] == null} ${sparse[1] == null}")
    val cleared = arrayOf<Item?>(Apple())
    cleared[0] = null
    println(cleared[0] == null)
}

fun exchanging() {
    val exchanged = AtomicArray<Item>(arrayOf(Apple()))
    exchanged.exchangeAt(0, Berry("swapped"))
    println(exchanged.loadAt(0).name)
    val compared = AtomicArray<Item>(arrayOf(Apple()))
    println(compared.compareAndSetAt(0, compared.loadAt(0), Berry("compared")))
    println(compared.loadAt(0).name)
    val stored = AtomicArray<Item>(arrayOf(Apple()))
    stored.storeAt(0, Berry("stored"))
    println(stored.loadAt(0).name)
}

fun viewing() {
    val array = arrayOf<Item>(Apple(), Apple(2))
    val view = array.asList()
    array[0] = Berry("behind")
    println(view[0].name)
    println(listOf(*array).first().name)
    for (item in array) println(item.name)
}

fun entries() {
    println(Kind.values().joinToString { it.taste() })
    println(Kind.values()[1].taste())
    val copies: Array<out Kind?> = Kind.values()
    println(copies[1] == null)
    println(Kind.entries.last().taste())
}
