package containers

enum class Kind {
    SWEET {
        override fun taste() = "sweet"
    },
    SOUR {
        override fun taste() = "sour"
    },
    ;

    abstract fun taste(): String
}
