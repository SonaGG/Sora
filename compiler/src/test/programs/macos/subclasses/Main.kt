@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class, NativeRuntimeApi::class, ExperimentalNativeApi::class)
@file:Suppress("CAST_NEVER_SUCCEEDS")
package subclasses

import kotlinx.cinterop.*
import platform.Foundation.*
import platform.darwin.NSObject
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi

fun greeters() {
    val greeters = listOf(Greeter("Ada"), LoudGreeter("Bob"))
    println(greeters)
    println((greeters as NSArray).componentsJoinedByString("; "))
    println(Greeter("Ada") == greeters[0])
    println((greeters as NSArray).containsObject(greeters[1]))
    println(greeters[1].hashCode())
    val described: NSObject = greeters[1]
    println(described.description)
}

fun outline() {
    val data = ("<a><b key='1'/><c><d/></c></a>" as NSString).dataUsingEncoding(NSUTF8StringEncoding)!!
    val outline = Outline()
    val parser = NSXMLParser(data = data)
    parser.delegate = outline
    println(parser.parse())
    outline.lines.forEach(::println)
}

fun notifications() {
    val center = NSNotificationCenter.defaultCenter
    val listener = Listener()
    center.addObserver(listener, NSSelectorFromString("received:"), "ping", null)
    repeat(2) { center.postNotificationName("ping", null) }
    center.removeObserver(listener)
    center.postNotificationName("ping", null)
    println(listener.count)
}

fun many() {
    val array = NSMutableArray()
    repeat(20_000) { index ->
        autoreleasepool {
            val greeter = Greeter("$index")
            if (index % 100 == 0) array.addObject(greeter)
        }
    }
    GC.collect()
    println(array.count)
    println((array.objectAtIndex(150u) as Greeter).name)
}

fun weakly(): WeakReference<Greeter> {
    val reference = WeakReference(Greeter("gone"))
    println(reference.get()?.name)
    return reference
}

fun main() {
    autoreleasepool {
        greeters()
        outline()
        notifications()
        many()
        println(Panels().describe())
    }
    val reference = autoreleasepool { weakly() }
    GC.collect()
    println(reference.get())
}
