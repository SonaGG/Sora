package gg.sona.sora.interop

import gg.sona.sora.klib.IrComponent
import gg.sona.sora.klib.Klib
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap

class InteropCache(private val directory: Path) {
    private val components = ConcurrentHashMap<String, IrComponent>()

    fun component(klib: Klib): IrComponent? {
        if (klib.manifest.properties["ir_provider"] != PROVIDER) return null
        return components.computeIfAbsent(KlibKey.of(klib.path)) { key -> IrComponent.open(stored(klib, key)) }
    }

    private fun stored(klib: Klib, key: String): Path {
        val target = directory.resolve(key)
        if (Files.isDirectory(target)) return target
        Files.createDirectories(directory)
        val temporary = Files.createTempDirectory(directory, "$key.")
        try {
            InteropTranscoder.transcode(klib, temporary)
            publish(temporary, target)
        } finally {
            remove(temporary)
        }
        return target
    }

    private fun publish(temporary: Path, target: Path) {
        repeat(ATTEMPTS) { attempt ->
            if (Files.isDirectory(target)) return
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE)
                return
            } catch (failure: IOException) {
                if (Files.isDirectory(target)) return
                if (failure !is AccessDeniedException || attempt == ATTEMPTS - 1) throw failure
                Thread.sleep(RETRY_MILLISECONDS * (attempt + 1))
            }
        }
    }

    private fun remove(directory: Path) {
        if (!Files.isDirectory(directory)) return
        Files.newDirectoryStream(directory).use { files -> files.forEach(Files::deleteIfExists) }
        Files.deleteIfExists(directory)
    }

    companion object {
        val defaultDirectory: Path = Path.of(System.getProperty("user.home"), ".sora", "interop")

        private const val PROVIDER = "kotlin.native.cinterop"
        private const val ATTEMPTS = 10
        private const val RETRY_MILLISECONDS = 20L
    }
}
