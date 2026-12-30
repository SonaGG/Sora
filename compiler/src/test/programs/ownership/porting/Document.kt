package ownership.porting

import gg.sona.sora.Borrowed
import gg.sona.sora.Exclusive
import gg.sona.sora.NativeBuffer
import gg.sona.sora.Owned
import gg.sona.sora.Slice
import gg.sona.sora.forEach
import gg.sona.sora.indices
import gg.sona.sora.parallelFill
import gg.sona.sora.parallelSlices
import gg.sona.sora.set

@Owned
class Document(name: String, size: Int) : AutoCloseable {
    private val title = Resource(name)
    private val cells = NativeBuffer(size) { it }
    private val log = ArrayList<String>()
    private var cache: Resource? = null

    val name: String get() = title.name

    @Borrowed
    @Exclusive
    fun cached(): Resource {
        if (cache == null) cache = Resource("cache")
        return checkNotNull(cache)
    }

    @Exclusive
    fun takeCache(): Resource? {
        val taken = cache
        cache = null
        return taken
    }

    @Exclusive
    fun dropCache() {
        cache?.close()
        cache = null
    }

    @Exclusive
    fun note(text: String) {
        log.add(text)
    }

    @Exclusive
    fun double() = cells.parallelFill { it * 2 }

    @Exclusive
    fun shift() = cells.parallelSlices { start, slice ->
        for (index in slice.indices) slice[index] = start + index + 1
    }

    @Borrowed
    fun cells(): Slice<Int> = cells.slice()

    fun sum(): Int {
        var total = 0
        cells.forEach { total += it }
        return total
    }

    override fun close() {
        println("close $name ${log.size}")
        cache?.close()
        cells.close()
        title.close()
    }
}
