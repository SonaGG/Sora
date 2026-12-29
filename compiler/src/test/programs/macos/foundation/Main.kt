@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
@file:Suppress("CAST_NEVER_SUCCEEDS")
package foundation

import kotlinx.cinterop.*
import platform.Foundation.*
import platform.darwin.NSObject

fun texts() {
    val text = "hello world" as NSString
    println(text.length)
    println(text.uppercaseString)
    println(text.componentsSeparatedByString(" "))
    println(text.rangeOfString("world").useContents { "$location $length" })
    println(NSString.create(string = "gr\u00FC\u00DFe \uD83D\uDE00"))
    println(NSString.stringWithFormat("%d-%@-%.1f", 7, "seven" as NSString, 2.5))
}

fun numbers() {
    val number = NSNumber(int = 42)
    println(number.intValue + 1)
    println(number.stringValue)
    println(NSStringFromRect(NSMakeRect(1.0, 2.0, 3.0, 4.0)))
}

fun links() {
    val link = NSURL.URLWithString("https://example.com/first/second")
    println(link)
    println(link?.lastPathComponent)
    println(link == NSURL.URLWithString("https://example.com/first/second"))
    println(link.hashCode() == NSURL.URLWithString("https://example.com/first/second").hashCode())
}

fun casts(value: Any?) {
    println("${value is NSString} ${value is NSURL} ${value is NSCopyingProtocol}")
}

fun main() {
    autoreleasepool {
        texts()
        numbers()
        links()
        casts(NSURL.URLWithString("https://example.com"))
        casts(NSObject())
    }
}
