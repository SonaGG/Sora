package gg.sona.sora.compiler

import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.concurrent.ConcurrentHashMap

class ObjectCache(directory: Path = defaultDirectory, limit: Long? = null) {
    private val disk = ObjectStore(directory, limit)
    private val memory = RecentObjects(MEMORY_LIMIT)
    private val active = ConcurrentHashMap<String, CompletableFuture<ByteArray>>()

    fun find(key: String): ByteArray? = memory[key] ?: disk.read(key)?.also { memory[key] = it }

    fun store(key: String, content: ByteArray) {
        memory[key] = content
        disk.write(key, content)
    }

    fun findLarge(key: String): ByteArray? = disk.read(key)

    fun storeLarge(key: String, content: ByteArray) = disk.write(key, content)

    fun obtain(key: String, produce: () -> ByteArray): ByteArray {
        val own = CompletableFuture<ByteArray>()
        val other = active.putIfAbsent(key, own)
        if (other != null) return await(other)
        try {
            val content = find(key) ?: produce().also { store(key, it) }
            own.complete(content)
            return content
        } catch (failure: Throwable) {
            own.completeExceptionally(failure)
            throw failure
        } finally {
            active.remove(key, own)
        }
    }

    fun finish() = disk.finish()

    private fun await(result: CompletableFuture<ByteArray>): ByteArray = try {
        result.join()
    } catch (failure: CompletionException) {
        throw failure.cause ?: failure
    }

    companion object {
        val defaultDirectory: Path = Path.of(System.getProperty("user.home"), ".sora", "cache")

        private const val MEMORY_LIMIT = 256L * 1024 * 1024
    }
}
