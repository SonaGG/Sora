package locals

class Workshop(private val label: String) {
    private val worker = object : Named() {
        override val name get() = label

        fun shout() = greet().uppercase()
    }

    private val texts = ArrayList<String>()

    init {
        texts.also { target ->
            object : Task({ target.add(label) }) {}.run()
        }
    }

    private fun assistant() = object : Named() {
        override val name = "assistant of $label"

        fun whisper() = greet().lowercase()
    }

    fun work() = worker.shout() + assistant().whisper() + texts + worker.greet()
}
