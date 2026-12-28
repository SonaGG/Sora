package barriers

interface Titled : Named {
    override val name: String get() = "titled"
}
