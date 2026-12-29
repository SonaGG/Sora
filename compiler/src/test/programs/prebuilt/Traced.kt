package prebuilt

class Traced(val number: Int) {
    init {
        println("traced $number")
    }

    companion object {
        val FIRST = Traced(1)
    }
}
