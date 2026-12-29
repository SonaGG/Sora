package prebuilt

class Loud(val number: Int) {
    companion object {
        val QUIET = Loud(1)
        val NOISY = Loud(2.also { println("loud companion") })
    }
}
