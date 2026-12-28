package gg.sona.sora.interop

internal class StringTable {
    val elements = ElementTable()
    private val indexes = HashMap<String, Int>()

    fun of(text: String): Int = indexes.getOrPut(text) {
        elements.writer.raw(text.encodeToByteArray())
        elements.commit()
    }
}
