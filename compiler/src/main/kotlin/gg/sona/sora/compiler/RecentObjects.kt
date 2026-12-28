package gg.sona.sora.compiler

internal class RecentObjects(private val limit: Long) {
    private val objects = LinkedHashMap<String, ByteArray>(16, 0.75f, true)
    private var size = 0L

    @Synchronized
    operator fun get(key: String): ByteArray? = objects[key]

    @Synchronized
    operator fun set(key: String, content: ByteArray) {
        objects.put(key, content)?.let { size -= it.size }
        size += content.size
        val eldest = objects.entries.iterator()
        while (size > limit && eldest.hasNext()) {
            size -= eldest.next().value.size
            eldest.remove()
        }
    }
}
