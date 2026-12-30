package closing

import gg.sona.sora.*

fun constructors() {
    for (name in listOf("full", "plain", "full broken", "broken", "late")) attempt {
        val machine = Machine(name)
        println("built ${machine.wheel.name}")
    }
    for (name in listOf("car", "car broken", "car cracked")) attempt {
        val car = Car(name)
        println("built ${car.door.name}")
    }
}
