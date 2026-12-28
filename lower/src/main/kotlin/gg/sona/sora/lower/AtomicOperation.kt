package gg.sona.sora.lower

internal enum class AtomicOperation(private val key: String) {
    GET("ATOMIC_GET"),
    SET("ATOMIC_SET"),
    COMPARE_AND_SET("COMPARE_AND_SET"),
    COMPARE_AND_EXCHANGE("COMPARE_AND_EXCHANGE"),
    GET_AND_SET("GET_AND_SET"),
    GET_AND_ADD("GET_AND_ADD"),
    ;

    companion object {
        private val fields = entries.associateBy { "${it.key}_FIELD" }
        private val elements = entries.associateBy { "${it.key}_ARRAY_ELEMENT" }

        fun onField(intrinsic: String?): AtomicOperation? = fields[intrinsic]

        fun onElement(intrinsic: String?): AtomicOperation? = elements[intrinsic]
    }
}
