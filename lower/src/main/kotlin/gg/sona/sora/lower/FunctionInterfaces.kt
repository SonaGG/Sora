package gg.sona.sora.lower

import gg.sona.sora.klib.FunctionInterfaceBuilder

internal class FunctionInterfaces(private val resolver: Resolver) {
    private val interfaces = HashMap<String, Declaration>()

    fun find(name: String): Declaration? {
        if (!name.startsWith(PREFIX)) return null
        val match = PATTERN.matchEntire(name) ?: return null
        val (packageName, prefix, arity, member) = match.destructured
        val type = interfaces.getOrPut(match.groupValues[0].removeSuffix(INVOKE)) { create(packageName, prefix, arity.toInt()) }
        if (member.isEmpty()) return type
        return if (prefix.startsWith('K')) find("${base(prefix)}$arity$INVOKE") else type.members.single()
    }

    fun invocation(type: Declaration): Declaration? = if (type.isSynthetic) find("${type.name}$INVOKE") else null

    private fun create(packageName: String, prefix: String, arity: Int): Declaration {
        val isSuspend = prefix.endsWith("SuspendFunction")
        val builder = FunctionInterfaceBuilder().build(arity, isSuspend)
        val common = resolver.classNamed("kotlin", "Function")
        val type = Declaration(common.scope, builder.tree, builder.type, null, syntheticName = "$packageName/$prefix$arity")
        val supertypes = if (!prefix.startsWith('K')) {
            listOf(common)
        } else {
            listOf(checkNotNull(find("${base(prefix)}$arity")), resolver.classNamed("kotlin.reflect", "KFunction"))
        }
        resolver.define(type, supertypes)
        return type
    }

    private fun base(prefix: String): String = if (prefix == "KFunction") "kotlin/Function" else "kotlin.coroutines/SuspendFunction"

    companion object {
        private const val PREFIX = "kotlin"
        private const val INVOKE = ".invoke"
        private val PATTERN = Regex("""(kotlin|kotlin\.coroutines|kotlin\.reflect)/(K?(?:Suspend)?Function)(\d+)((?:\.invoke)?)""")

        fun isInterface(name: String): Boolean = name.startsWith(PREFIX) && PATTERN.matches(name)
    }
}
