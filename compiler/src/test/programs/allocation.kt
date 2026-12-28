package allocation

fun main() {
    var text = ""
    var total = 0
    var round = 0
    while (round < 3000) {
        text = "$text$round,"
        total += text.length
        round++
    }
    println(total)
    println(text.length)
    println(text[text.length - 2])
}
