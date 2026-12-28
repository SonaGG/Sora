package gg.sona.sora.mir

class Relocation(val offset: Int, val target: Int, val kind: RelocationKind = RelocationKind.GLOBAL_64)
