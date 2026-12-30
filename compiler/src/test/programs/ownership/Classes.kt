package ownership

fun classes() {
    val input = open("input")
    input.write(5)
    val stage: Stage = Counting("counting")
    println(stage.advance(input))
    println(stage.advance(input))
    println(stage.label())
    stage.close()
    Derived(open("log"), open("extra")).use { println(it.text()) }
    val chain = Chain(1, Chain(2, Chain(3, null)))
    println(chain.sum())
    val tail = chain.tail()
    println(tail?.sum())
    tail?.close()
    val cursor = Cursor(input)
    cursor.advance()
    println(cursor.advance())
    println(input.title)
    input.close()
    Square(open("side")).close()
    val slot = Slot(open("slot"))
    slot.value.write(7)
    slot.close()
}
