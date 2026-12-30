package ownership

class Derived(log: Handle, private val extra: Handle) : Base(log) {
    override fun text(): String = extra.name

    override fun close() {
        extra.close()
        super.close()
    }
}
