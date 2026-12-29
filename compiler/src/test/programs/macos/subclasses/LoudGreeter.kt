package subclasses

import platform.darwin.NSObject

class LoudGreeter(val name: String) : NSObject() {
    override fun description(): String = "Hello, $name".uppercase() + "!"

    override fun isEqual(`object`: Any?): Boolean = super.isEqual(`object`) || `object` is Greeter && `object`.name == name

    override fun hash(): ULong = name.length.toULong()
}
