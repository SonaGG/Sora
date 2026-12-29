package gg.sona.sora.fuzz

import gg.sona.sora.codegen.OptimizationLevel

enum class Variant(val level: OptimizationLevel, val collectsAlways: Boolean, val splits: Boolean = false) {
    RELEASE(OptimizationLevel.RELEASE, false),
    DEBUG(OptimizationLevel.DEBUG, false),
    STRESS(OptimizationLevel.RELEASE, true),
    DEBUG_STRESS(OptimizationLevel.DEBUG, true),
    SPLIT(OptimizationLevel.RELEASE, false, splits = true),
}
