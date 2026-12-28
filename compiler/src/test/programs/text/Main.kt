package text

private fun greet(name: String?): String = "Hello, $name!"

fun main() {
    println(greet("Kotlin"))
    println(greet(null))
    println("Grüße, 世界 🎉")
    println("é" + "世")
    println("")
    println()
    println(null)
    val text: String = "abc"
    println(text == "ab" + "c")
    println(text == "abd")
    println(text.length)
    println(text[1])
    println("lone \uD800 surrogate")
    println("first\nsecond")
}
