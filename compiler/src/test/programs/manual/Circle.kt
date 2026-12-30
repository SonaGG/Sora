package manual

import gg.sona.sora.Owned

@Owned
class Circle(private val radius: Double) : Shape("circle") {
    override val area: Double get() = radius * radius * 3.0
}
