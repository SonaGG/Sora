package naming

fun sites() {
    show("inlined", inlined { println() })
    show("inlined again", inlined { println() })
    show("nested", outer { println() })
    show("applied", apply { { 1 } })
    show("applied object", apply { object {} })
    show("applied twice", apply { apply { { 1 } } })
    show("kept", kept { 1 })
    show("defaulted", defaulted())
    show("local", local())
    twice { value -> { value } }.forEach { show("twice", it) }
    val result = apply {
        class Within

        Within()
    }
    show("within", result)
    show("compared", compareBy<Int> { -it })
    show("run", run { { 1 } })
    show("with", with("text") { { length } })
    show("in argument", listOf({ 1 }, { 2 })[1])
    for (index in 0..<1) show("loop", { index })
    val text = "abc".let { value -> { value } }
    show("let", text)
}
