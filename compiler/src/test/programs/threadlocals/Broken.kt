package threadlocals

import kotlin.native.concurrent.ThreadLocal

@ThreadLocal
val broken: String = reject("local")

@ThreadLocal
val unreached: String = describe("unreached")

val sibling: String = describe("sibling")

fun reject(text: String): String = throw IllegalStateException(text)

fun describe(text: String): String = "described $text"
