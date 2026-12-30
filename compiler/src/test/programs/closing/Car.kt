package closing

import gg.sona.sora.*

@Owned
class Car(name: String) : Machine(name) {
    val door = Part("$name door")
    val window = Part(if (name.endsWith("cracked")) "window ${fail("car $name")}" else "$name window")

    override fun close() {
        println("close car")
        door.close()
        window.close()
        super.close()
    }
}
