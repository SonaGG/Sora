package subclasses

import platform.darwin.NSObject

open class Greeter(val name: String) : NSObject() {
    private val greeting = "Hello, $name"

    override fun description(): String = greeting

    override fun isEqual(`object`: Any?): Boolean = `object` is Greeter && `object`.name == name

    override fun hash(): ULong = name.length.toULong()
}
