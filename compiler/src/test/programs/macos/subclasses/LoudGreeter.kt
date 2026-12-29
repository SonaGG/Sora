package subclasses

class LoudGreeter(name: String) : Greeter(name) {
    override fun description(): String = super.description().uppercase() + "!"
}
