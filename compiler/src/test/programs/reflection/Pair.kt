package reflection

import kotlin.reflect.typeOf

class Pair<First, out Second : CharSequence> {
    fun first() = typeOf<Set<First>>()

    fun second() = typeOf<List<Second?>?>()
}
