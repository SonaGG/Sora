package gg.sona.sora.lower

internal class ForwardDeclarations(private val resolver: Resolver) {
    fun find(name: String): Declaration? = when (name.substringBefore('/')) {
        "objcnames.classes", "objcnames.protocols" -> resolver.classNamed("kotlinx.cinterop", "ObjCObject")
        "cnames.structs" -> resolver.classNamed("kotlinx.cinterop", "COpaque")
        else -> null
    }
}
