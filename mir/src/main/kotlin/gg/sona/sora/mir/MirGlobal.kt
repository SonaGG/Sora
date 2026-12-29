package gg.sona.sora.mir

class MirGlobal(
    val name: String,
    val bytes: ByteArray,
    val alignment: Int,
    val isConstant: Boolean,
    val isExported: Boolean,
    val relocations: List<Relocation> = emptyList(),
    val isObject: Boolean = false,
    val hasIdentity: Boolean = false,
)
