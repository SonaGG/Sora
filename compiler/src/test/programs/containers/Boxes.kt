@file:OptIn(ExperimentalForeignApi::class)

package containers

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.asStableRef

fun boxing() {
    val box = Box<Item>(Apple())
    box::value.set(Berry("boxed"))
    println(box.value.name)
    val open = Box<Item>(Apple())
    reopen(open)
    println(open.value.name)
    val empty = Box<Item?>(null)
    println(empty.value == null)
}

@Suppress("UNCHECKED_CAST")
private fun reopen(box: Box<*>) {
    (box as Box<Any>).value = Berry("open")
}

fun crowding(index: Int) {
    val crates = arrayOf(
        Crate<Item>(Berry("oldest")), Crate<Item>(Apple(2)), Crate<Item>(Apple(3)), Crate<Item>(Apple(4)), Crate<Item>(Apple(5)), Crate<Item>(Apple(6)),
    )
    crates[index + 1].value = Apple(9)
    println(crates[index].value.name)
    val first = Slot<Item>()
    val last = Slot<Item>()
    val slots = arrayOf(first, Slot(), Slot(), Slot(), Slot(), last)
    slots[index].value = Berry("slotted")
    slots[index + 5].value = Berry("last")
    println("${first.value?.name} ${last.value?.name}")
}

fun <T> Cup<T>?.orElse(other: T): T = if (this == null) other else content

fun missing(flag: Boolean) {
    val cup = Cup<Item>(Apple())
    println((if (flag) cup else null).orElse(Berry("other")).name)
}

fun hidden() {
    val cup = Cup<Item>(Apple())
    val reference = StableRef.create(cup)
    @Suppress("UNCHECKED_CAST")
    (reference.asCPointer().asStableRef<Any>().get() as Cup<Any>).content = Berry("hidden")
    println(cup.content.name)
    reference.dispose()
}

fun signing() {
    println(Sign.text.toString())
    Sign.text = 5
    println(Sign.text.toString())
}
