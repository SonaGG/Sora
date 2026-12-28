package gg.sona.sora.compiler

import gg.sona.sora.interop.InteropCache
import gg.sona.sora.interop.KlibKey
import gg.sona.sora.klib.Klib
import java.lang.ref.SoftReference
import java.nio.file.Path

internal class KlibPool(private val interop: InteropCache) {
    private val opened = object : LinkedHashMap<String, SoftReference<OpenKlib>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, SoftReference<OpenKlib>>): Boolean = size > CAPACITY
    }

    fun open(path: Path): OpenKlib {
        val key = KlibKey.of(path)
        find(key)?.let { return it }
        val klib = Klib.load(path)
        return OpenKlib(klib, klib.ir ?: interop.component(klib)).also { store(key, it) }
    }

    @Synchronized
    private fun find(key: String): OpenKlib? = opened[key]?.get()

    @Synchronized
    private fun store(key: String, klib: OpenKlib) {
        opened[key] = SoftReference(klib)
    }

    private companion object {
        const val CAPACITY = 256
    }
}
