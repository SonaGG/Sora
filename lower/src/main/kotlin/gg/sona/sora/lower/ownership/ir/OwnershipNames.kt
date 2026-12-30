package gg.sona.sora.lower.ownership.ir

internal object OwnershipNames {
    const val PACKAGE = "gg.sona.sora"
    const val OWNED = "$PACKAGE/Owned"
    const val BORROWED = "$PACKAGE/Borrowed"
    const val EXCLUSIVE = "$PACKAGE/Exclusive"
    const val CONSUMES = "$PACKAGE/Consumes"
    const val TRUSTED = "$PACKAGE/Trusted"
    const val SEND = "$PACKAGE/Send"
    const val SYNC = "$PACKAGE/Sync"
    const val GUARD = "$PACKAGE/Guard"

    val ALL = listOf(OWNED, BORROWED, EXCLUSIVE, CONSUMES, TRUSTED, SEND, SYNC, GUARD)
    val WORDS: Set<String> = ALL.map { it.substringAfter('/') }.toSet()
}
