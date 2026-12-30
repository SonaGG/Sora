package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.lower.Declaration

internal class Closer(val function: Declaration, val isNullable: Boolean, val isExact: Boolean = false)
