package overloads

abstract class Store<T> {
    var uses = 0
        private set

    fun describe(value: T): String {
        uses++
        return "value $value"
    }

    fun describe(number: Int): String {
        uses++
        return "number $number"
    }
}
