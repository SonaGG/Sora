package fields

class Late {
    lateinit var value: String

    fun isReady() = ::value.isInitialized
}
