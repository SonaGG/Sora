package initialization

class Derived : Base() {
    var flag = false
    var number = 0
    var byte = 0.toByte()
    var text: String? = null
    var other = 1

    override fun prepare() {
        flag = true
        number = 5
        byte = 6
        text = "prepared"
        other = 9
    }
}
