package locals

open class Task(private val action: () -> Unit) {
    fun run() = action()
}
