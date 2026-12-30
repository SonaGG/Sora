package gg.sona.sora.mir

enum class FunctionFlag {
    EXPORTED,
    MANAGED,
    NO_SAFEPOINT,
    COLD,
    NO_INLINE,
    ALWAYS_INLINE,
    NO_RETURN,
    PURE,
    FOREIGN,
    CALLBACK,
    SHARED,
    BACKWARD,
    AVAILABLE,
    CONTEXT,
    ALLOCATION_FREE,
    ;

    val mask: Int get() = 1 shl ordinal
}
