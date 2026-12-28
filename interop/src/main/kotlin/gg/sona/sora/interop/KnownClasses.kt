package gg.sona.sora.interop

internal object KnownClasses {
    val any = kotlin("Any")
    val unit = kotlin("Unit")
    val nothing = kotlin("Nothing")
    val boolean = kotlin("Boolean")
    val char = kotlin("Char")
    val byte = kotlin("Byte")
    val short = kotlin("Short")
    val int = kotlin("Int")
    val long = kotlin("Long")
    val unsignedByte = kotlin("UByte")
    val unsignedShort = kotlin("UShort")
    val unsignedInt = kotlin("UInt")
    val unsignedLong = kotlin("ULong")
    val float = kotlin("Float")
    val double = kotlin("Double")
    val string = kotlin("String")
    val array = kotlin("Array")
    val classReference = ClassName("kotlin.reflect", "KClass")
    val enumEntries = ClassName("kotlin.enums", "EnumEntries")

    val struct = interop("CStructVar")
    val structType = interop("CStructVar.Type")
    val enum = interop("CEnum")
    val enumVariable = interop("CEnumVar")
    val primitiveType = interop("CPrimitiveVar.Type")

    val structLayout = internal("CStruct.VarType")
    val enumSize = internal("CEnumVarTypeSize")
    val enumAlias = internal("CEnumEntryAlias")
    val objectiveClass = interop("ExternalObjCClass")
    val objectiveMethod = interop("ObjCMethod")
    val objectiveConstructor = interop("ObjCConstructor")
    val objectiveFactory = interop("ObjCFactory")

    private val constantPrefix = internal("ConstantValue").relativeName + "."

    fun isConstantValue(name: ClassName): Boolean =
        name.packageName == INTERNAL_PACKAGE && name.relativeName.startsWith(constantPrefix)

    private const val INTERNAL_PACKAGE = "kotlinx.cinterop.internal"

    private fun kotlin(name: String) = ClassName("kotlin", name)

    private fun interop(name: String) = ClassName("kotlinx.cinterop", name)

    private fun internal(name: String) = ClassName(INTERNAL_PACKAGE, name)
}
