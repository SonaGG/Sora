package gg.sona.sora.compiler

import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime
import java.security.MessageDigest
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.Phaser
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

internal class ObjectStore(private val directory: Path, private val limit: Long?) {
    private val writtenSinceTrim = AtomicLong(TRIM_INTERVAL)
    private val pending = Phaser(1)
    private val writers = ThreadPoolExecutor(WRITERS, WRITERS, IDLE_SECONDS, TimeUnit.SECONDS, LinkedBlockingQueue()) { task ->
        Thread.ofPlatform().daemon().name("sora-cache").unstarted(task)
    }.apply { allowCoreThreadTimeOut(true) }

    fun read(key: String): ByteArray? {
        val file = file(key)
        val stored = try {
            Files.readAllBytes(file)
        } catch (_: IOException) {
            return null
        }
        val content = if (stored.size < CHECKSUM_SIZE) null else stored.copyOfRange(CHECKSUM_SIZE, stored.size)
        if (content == null || !MessageDigest.isEqual(checksum(key, content), stored.copyOf(CHECKSUM_SIZE))) {
            attempt { Files.deleteIfExists(file) }
            return null
        }
        attempt { Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis())) }
        return content
    }

    fun write(key: String, content: ByteArray) {
        pending.register()
        writers.execute {
            try {
                save(key, content)
                trim()
            } finally {
                pending.arriveAndDeregister()
            }
        }
    }

    fun finish() {
        pending.arriveAndAwaitAdvance()
    }

    private fun save(key: String, content: ByteArray) = attempt {
        val file = file(key)
        Files.createDirectories(file.parent)
        val temporary = Files.createTempFile(file.parent, "", TEMPORARY)
        try {
            Files.newOutputStream(temporary).use {
                it.write(checksum(key, content))
                it.write(content)
            }
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            writtenSinceTrim.addAndGet(content.size.toLong())
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun trim() {
        val written = writtenSinceTrim.get()
        if (written < TRIM_INTERVAL || !writtenSinceTrim.compareAndSet(written, 0)) return
        attempt {
            if (!Files.isDirectory(directory)) return@attempt
            val entries = entries().sortedBy { it.second.lastModifiedTime() }
            removeAbandoned(entries)
            var excess = entries.sumOf { it.second.size() } - (limit ?: defaultLimit())
            for ((file, attributes) in entries) {
                if (excess <= 0) break
                attempt { Files.deleteIfExists(file) }
                excess -= attributes.size()
            }
        }
    }

    private fun removeAbandoned(entries: List<Pair<Path, BasicFileAttributes>>) {
        val oldest = System.currentTimeMillis() - ABANDONED_MILLISECONDS
        for ((file, attributes) in entries) {
            if (file.toString().endsWith(TEMPORARY) && attributes.lastModifiedTime().toMillis() < oldest) attempt { Files.deleteIfExists(file) }
        }
    }

    private fun entries(): List<Pair<Path, BasicFileAttributes>> = buildList {
        Files.walkFileTree(directory, object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attributes: BasicFileAttributes): FileVisitResult {
                if (attributes.isRegularFile) add(file to attributes)
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, failure: IOException): FileVisitResult = FileVisitResult.CONTINUE

            override fun postVisitDirectory(directory: Path, failure: IOException?): FileVisitResult = FileVisitResult.CONTINUE
        })
    }

    private fun defaultLimit(): Long = minOf(MAXIMUM_SIZE, Files.getFileStore(directory).usableSpace / FREE_SPACE_SHARE)

    private fun checksum(key: String, content: ByteArray): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(key.encodeToByteArray())
        return digest.digest(content)
    }

    private fun file(key: String): Path = directory.resolve(key.take(PREFIX_LENGTH)).resolve(key)

    private inline fun attempt(action: () -> Unit) {
        try {
            action()
        } catch (_: IOException) {
        }
    }

    private companion object {
        const val CHECKSUM_SIZE = 32
        const val WRITERS = 4
        const val IDLE_SECONDS = 10L
        const val PREFIX_LENGTH = 2
        const val TEMPORARY = ".tmp"
        const val TRIM_INTERVAL = 256L * 1024 * 1024
        const val MAXIMUM_SIZE = 10L * 1024 * 1024 * 1024
        const val FREE_SPACE_SHARE = 10
        const val ABANDONED_MILLISECONDS = 60L * 60 * 1000
    }
}
