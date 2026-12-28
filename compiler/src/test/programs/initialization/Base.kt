package initialization

open class Base {
    init {
        prepare()
    }

    open fun prepare() = Unit
}
