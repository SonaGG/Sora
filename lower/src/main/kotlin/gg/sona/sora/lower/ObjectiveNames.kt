package gg.sona.sora.lower

internal object ObjectiveNames {
    const val OBJECT = "kotlinx.cinterop/ObjCObject"
    const val EXTERNAL_CLASS = "kotlinx.cinterop/ExternalObjCClass"
    const val METHOD = "kotlinx.cinterop/ObjCMethod"
    const val FACTORY = "kotlinx.cinterop/ObjCFactory"
    const val CONSTRUCTOR = "kotlinx.cinterop/ObjCConstructor"
    const val ACTION = "kotlinx.cinterop/ObjCAction"
    const val OUTLET = "kotlinx.cinterop/ObjCOutlet"
    const val EXPORTED_CLASS = "kotlinx.cinterop/ExportObjCClass"
    const val OVERRIDES_INITIALIZER = "kotlinx.cinterop/ObjCObjectBase.OverrideInit"
    const val CONSUMED = "kotlinx.cinterop.internal/CCall.Consumed"
    const val CONSUMES_RECEIVER = "kotlinx.cinterop.internal/CCall.ConsumesReceiver"
    const val RETURNS_RETAINED = "kotlinx.cinterop.internal/CCall.ReturnsRetained"
    const val META = "Meta"
    const val PROTOCOL = "Protocol"
    private const val FORWARD_PACKAGE = "objcnames."

    private val roots = listOf("ObjCObject", "ObjCClass", "ObjCClassOf", "ObjCProtocol", "ObjCObjectBase", "ObjCObjectBaseMeta")
        .mapTo(HashSet()) { "kotlinx.cinterop/$it" }

    fun isOpaque(name: String): Boolean = name in roots || name.startsWith(FORWARD_PACKAGE)
}
