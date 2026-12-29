package constants

class Branching(flag: Boolean) {
    val number: Int
    var changes = 5

    init {
        number = if (flag) 3 else 4
    }
}
