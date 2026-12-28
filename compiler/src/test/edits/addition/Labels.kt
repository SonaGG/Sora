package edits

private class Label(val text: String) {
    override fun toString(): String = "<$text>"
}

fun label(): String = Label("added label").toString()
