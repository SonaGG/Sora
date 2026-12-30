package setup

enum class Color(val label: String) : Painted {
    RED("red"),
    BLUE("blue");

    init {
        note(label)
    }

    companion {
        val count = note("count")
    }

    companion object {
        val all = note("all")
    }
}
