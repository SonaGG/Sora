@file:OptIn(ExperimentalAssociatedObjects::class)

package associations

import kotlin.reflect.ExperimentalAssociatedObjects
import kotlin.reflect.KClass
import kotlin.reflect.findAssociatedObject

fun handler(type: KClass<*>): Any? = type.findAssociatedObject<Handler>()

fun main() {
    println("start")
    println(handler(Document()::class))
    println(handler(Document::class) === Printer)
    println(handler(Image::class))
    println(handler(String::class))
    println(handler(Printer::class))
}
