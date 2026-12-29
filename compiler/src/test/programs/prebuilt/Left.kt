package prebuilt

class Left(val number: Int) {
    companion object {
        val OTHER = Right(1)
        val OWN = Left(2)
    }
}
