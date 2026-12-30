package overloads

fun main() {
    val store = TextStore()
    println(store.describe("text"))
    println(store.describe(4))
    println(store.uses)
}
