package smoke

fun words(text: String): Map<String, Int> = text.split(' ').groupingBy { it }.eachCount()

fun main() = println(words("sora compiles kotlin and sora runs kotlin"))
