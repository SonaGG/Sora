package constants

class Partial(flag: Boolean) {
    lateinit var name: String
    var depth = 0
        private set

    init {
        if (flag) depth = 6
    }
}
