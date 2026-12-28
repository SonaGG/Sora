package gg.sona.sora.interop

internal class ClassName(val packageName: String, val relativeName: String) {
    val qualifiedName: String = if (packageName.isEmpty()) relativeName else "$packageName.$relativeName"

    val simpleName: String = relativeName.substringAfterLast('.')

    val isNested: Boolean get() = '.' in relativeName

    val isForeign: Boolean = !isWithin("kotlin") && !isWithin("kotlinx.cinterop") && packageName !in FORWARD_DECLARATIONS

    fun nested(name: String): ClassName = ClassName(packageName, "$relativeName.$name")

    override fun equals(other: Any?): Boolean =
        this === other || other is ClassName && qualifiedName == other.qualifiedName && packageName == other.packageName

    override fun hashCode(): Int = qualifiedName.hashCode()

    override fun toString(): String = "$packageName/$relativeName"

    private fun isWithin(parent: String): Boolean = packageName == parent || packageName.startsWith("$parent.")

    private companion object {
        val FORWARD_DECLARATIONS = setOf("cnames.structs", "objcnames.classes", "objcnames.protocols")
    }
}
