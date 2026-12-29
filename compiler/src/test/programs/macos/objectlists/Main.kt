@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
@file:Suppress("CAST_NEVER_SUCCEEDS", "UNCHECKED_CAST")
package objectlists

import kotlinx.cinterop.*
import platform.Foundation.*

fun lists() {
    val array = NSMutableArray()
    array.addObject("first")
    array.addObject(2)
    array.addObject(null.toString())
    println(array.count)
    val list = array as MutableList<Any?>
    println(list)
    list.add(1, true)
    list.removeAt(0)
    println(list.joinToString("|"))
    println(array.componentsJoinedByString("+"))
    println((listOf("x", "y", "z") as NSArray).componentsJoinedByString(","))
}

fun documents() {
    val source = mapOf("numbers" to listOf(1, 2L, 3.5), "names" to setOf("only").toList())
    val data = NSJSONSerialization.dataWithJSONObject(source, NSJSONWritingSortedKeys, null)
    val text = data?.let { NSString.create(data = it, encoding = NSUTF8StringEncoding) }
    println(text)
    val read = data?.let { NSJSONSerialization.JSONObjectWithData(it, 0u, null) } as Map<String, List<Any>>
    println(read.keys.sorted())
    println(read.getValue("numbers").sumOf { (it as Number).toDouble() })
    println("names" in read)
    println("other" in read)
}

fun failure() {
    memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        val data = ("{" as NSString).dataUsingEncoding(NSUTF8StringEncoding)!!
        println(NSJSONSerialization.JSONObjectWithData(data, 0u, error.ptr))
        println(error.value?.domain)
    }
}

fun main() {
    autoreleasepool {
        lists()
        documents()
        failure()
    }
}
