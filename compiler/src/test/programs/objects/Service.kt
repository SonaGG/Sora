package objects

class Service private constructor(val id: Int) {
    init {
        println("service $id")
    }

    companion object {
        private var created = trace("companion", 0)
        const val NAME = "svc"
        fun create() = Service(++created)
    }
}
