package gg.sona.sora.lower

internal class TypeTest(val function: Int, val name: String, val matchesAll: Boolean, find: () -> List<ClassInfo>) {
    val matches by lazy(find)

    val needsNumbers: Boolean get() = !matchesAll && matches.size > 1
}
