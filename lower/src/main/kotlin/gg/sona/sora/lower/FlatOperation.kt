package gg.sona.sora.lower

internal enum class FlatOperation(val function: String, private vararg val parameters: Representation?) {
    CREATE("createFlatArray", Representation.INT),
    SIZE("sizeOfFlatArray", Representation.REFERENCE),
    GET("getFlatElement", Representation.REFERENCE, Representation.INT),
    SET("setFlatElement", Representation.REFERENCE, Representation.INT, null),
    CLEAR("clearFlatElements", Representation.REFERENCE, Representation.INT, Representation.INT),
    COPY("copyFlatElements", Representation.REFERENCE, Representation.INT, Representation.REFERENCE, Representation.INT, Representation.INT),
    ;

    val signature: Signature get() = Signature(parameters.map { it ?: Representation.REFERENCE }, Representation.UNIT)

    fun parameter(index: Int, element: Representation): Representation = parameters[index] ?: element
}
