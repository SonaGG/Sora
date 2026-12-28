package gg.sona.sora.interop

import gg.sona.sora.klib.CityHash

internal enum class ExternalFunction(
    val packageName: String,
    val owner: String?,
    val member: String,
    description: String,
    val accessor: String? = null,
) {
    STRUCT_CONSTRUCTOR("kotlinx.cinterop", "CStructVar", "<init>", "<init>(kotlin.native.internal.NativePtr){}"),
    STRUCT_TYPE_CONSTRUCTOR("kotlinx.cinterop", "CStructVar.Type", "<init>", "<init>(kotlin.Long;kotlin.Int){}"),
    ENUM_VARIABLE_CONSTRUCTOR("kotlinx.cinterop", "CEnumVar", "<init>", "<init>(kotlin.native.internal.NativePtr){}"),
    PRIMITIVE_TYPE_CONSTRUCTOR("kotlinx.cinterop", "CPrimitiveVar.Type", "<init>", "<init>(kotlin.Int){}"),
    ENUM_VALUE("kotlinx.cinterop", "CEnum", "value", "{}value", "<get-value>"),
    ENUM_CONSTRUCTOR("kotlin", "Enum", "<init>", "<init>(kotlin.String;kotlin.Int){}"),
    ANY_CONSTRUCTOR("kotlin", "Any", "<init>", "<init>(){}"),
    ARRAY_SIZE("kotlin", "Array", "size", "{}size", "<get-size>"),
    ARRAY_GET("kotlin", "Array", "get", "get(kotlin.Int){}"),
    INT_PLUS("kotlin", "Int", "plus", "plus(kotlin.Int){}"),
    LESS("kotlin.internal.ir", null, "less", "less(kotlin.Int;kotlin.Int){}"),
    EQUALS("kotlin.internal.ir", null, "EQEQ", "EQEQ(kotlin.Any?;kotlin.Any?){}"),
    THROW_NULL_POINTER("kotlin.native.internal", null, "ThrowNullPointerException", "ThrowNullPointerException(){}"),
    ;

    val hash: Long = CityHash.of(description)
    val accessorHash: Long = if (accessor == null) 0 else CityHash.of("$accessor(){}")
}
