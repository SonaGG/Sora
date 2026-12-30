package gg.sona.sora.lower

class ForbiddenAllocationException(violations: Set<String>) : RejectedProgramException(summary(violations)) {
    private companion object {
        const val SHOWN = 10

        fun summary(violations: Set<String>): String {
            val shown = violations.take(SHOWN).joinToString("\n")
            return if (violations.size <= SHOWN) shown else "$shown\nand ${violations.size - SHOWN} more"
        }
    }
}
