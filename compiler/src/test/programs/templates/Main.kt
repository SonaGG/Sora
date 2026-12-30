package templates

fun main() {
    val text = "abc"
    val copy = "$text"
    if (copy != "abc") println("wrong")
    val quoted = "$copy"
    println(quoted == "abc")
    println("$quoted" + text.length)
}
