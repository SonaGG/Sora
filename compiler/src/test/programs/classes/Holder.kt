package classes

class Holder<T>(var item: T) {
    fun swap(other: T): T {
        val old = item
        item = other
        return old
    }
}
