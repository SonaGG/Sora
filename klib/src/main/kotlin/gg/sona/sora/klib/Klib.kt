package gg.sona.sora.klib

import java.lang.foreign.MemorySegment
import java.nio.file.Files
import java.nio.file.Path

class Klib private constructor(val path: Path, private val storage: KlibStorage) : AutoCloseable {
    private val root = when {
        storage.contains("default/manifest") -> "default/"
        storage.contains("manifest") -> ""
        else -> throw MalformedKlibException("$path has no manifest")
    }

    val manifest: KlibManifest = storage.find("${root}manifest").let {
        checkNotNull(it)
        KlibManifest(StringDecoder.decode(it, 0, SegmentSize.of(it, "manifest")))
    }

    val ir: IrComponent? = component("ir")

    val inlinableFunctions: IrComponent? = component("ir_inlinable_functions")

    val targets: List<KlibTarget> by lazy(::readTargets)

    fun content(name: String): MemorySegment? = storage.find("$root$name")

    fun list(directory: String): List<String> = storage.list("$root$directory")

    override fun close() = storage.close()

    override fun toString(): String = path.toString()

    private fun component(name: String): IrComponent? =
        if (storage.contains("$root$name/files.knf")) IrComponent(storage, "$root$name") else null

    private fun readTargets(): List<KlibTarget> =
        list("targets").groupBy { it.substringBefore('/') }.map { (target, files) ->
            KlibTarget(target, resources(target, "included", files), resources(target, "native", files))
        }

    private fun resources(target: String, kind: String, files: List<String>): List<KlibResource> {
        val prefix = "$target/$kind/"
        return files.filter { it.startsWith(prefix) }.map { file ->
            KlibResource(file.removePrefix(prefix)) { checkNotNull(content("targets/$file")) }
        }
    }

    companion object {
        fun open(path: Path): Klib = open(path, isDetached = false)

        fun load(path: Path): Klib = open(path, isDetached = true)

        private fun open(path: Path, isDetached: Boolean): Klib {
            val storage = if (Files.isDirectory(path)) DirectoryStorage(path, isDetached) else ZipStorage(path, isDetached)
            try {
                return Klib(path, storage)
            } catch (failure: Throwable) {
                storage.close()
                throw failure
            }
        }
    }
}
