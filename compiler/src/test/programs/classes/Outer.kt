package classes

class Outer(val name: String) {
    inner class Inner(val id: Int) {
        inner class Deep {
            fun path() = "$name/$id"
        }

        fun rename() = Outer("$name$id")
    }

    class Nested(val value: Int?)
}
