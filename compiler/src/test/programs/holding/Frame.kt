package holding

class Frame(address: Long) {
    var picture: Picture? = Picture(address)

    fun isKept(): Boolean {
        val address = checkNotNull(picture).address
        picture = null
        return isKept(address)
    }
}
