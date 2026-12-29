package gg.sona.sora.lower

internal class TestSuite(val name: String, val isIgnored: Boolean) {
    private val functions = ArrayList<TestFunction>()

    val isEmpty: Boolean get() = functions.isEmpty()

    fun add(function: TestFunction) {
        functions.add(function)
    }

    fun all(role: TestRole): List<TestFunction> {
        val (inherited, own) = functions.filter { it.role == role }.partition(TestFunction::isInherited)
        return own + inherited.sortedBy { it.function.simpleName }
    }
}
