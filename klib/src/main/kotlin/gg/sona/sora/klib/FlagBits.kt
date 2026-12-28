package gg.sona.sora.klib

import kotlin.enums.EnumEntries

internal object FlagBits {
    private const val VISIBILITY_OFFSET = 1
    private const val VISIBILITY_MASK = 7
    private const val MODALITY_OFFSET = 4
    private const val MODALITY_MASK = 3

    fun isSet(flags: Int, offset: Int): Boolean = flags ushr offset and 1 != 0

    fun visibility(flags: Int): Visibility = select(Visibility.entries, flags ushr VISIBILITY_OFFSET and VISIBILITY_MASK)

    fun modality(flags: Int): Modality = select(Modality.entries, flags ushr MODALITY_OFFSET and MODALITY_MASK)

    fun <E : Enum<E>> select(entries: EnumEntries<E>, index: Int): E {
        if (index >= entries.size) throw MalformedKlibException("Flags hold ${entries.first().declaringJavaClass.simpleName} $index")
        return entries[index]
    }
}
