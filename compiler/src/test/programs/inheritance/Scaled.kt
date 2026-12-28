package inheritance

interface Scaled {
    val scale: Int get() = 1
    fun scaled() = scale * 100
}
