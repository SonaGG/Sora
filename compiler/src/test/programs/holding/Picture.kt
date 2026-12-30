package holding

class Picture(address: Long) : Handle(address) {
    fun isKept(): Boolean = isKept(address)
}
