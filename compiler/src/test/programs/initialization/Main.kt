package initialization

fun fail(text: String): String = throw IllegalStateException(text)

fun attempt(label: String, action: () -> Any?) {
    repeat(2) {
        try {
            println("$label: ${action()}")
        } catch (error: Throwable) {
            println("$label: ${error is Error} ${error.message}, ${error.cause?.message}")
        }
    }
}

fun main() {
    println("$isStarted $isResumed")
    attempt("file") { broken }
    attempt("same file") { unbroken }
    attempt("function") { compute() }
    attempt("error") { rejected }
    attempt("object") { BrokenObject.value }
    attempt("enum") { BrokenColor.RED.code }
    attempt("companion") { BrokenCompanion.value }
    println("after: ${Observed.first} ${Observed.second}")
    val derived = Derived()
    println("${derived.flag} ${derived.number} ${derived.byte} ${derived.text} ${derived.other}")
    println("$eager $lazy $isResumed")
}
