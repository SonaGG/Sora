package annotations

import kotlin.reflect.KClass

annotation class Sheet(
    val mark: Mark,
    val level: Level,
    val numbers: IntArray,
    val names: Array<String>,
    val marks: Array<Mark>,
    val sizes: UByteArray,
    val count: UInt,
    val type: KClass<*>,
)
