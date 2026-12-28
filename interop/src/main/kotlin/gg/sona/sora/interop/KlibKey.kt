package gg.sona.sora.interop

import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.HexFormat

internal object KlibKey {
    private const val FORMAT_VERSION = 1

    fun of(path: Path): String {
        val root = path.toRealPath()
        val entries = ArrayList<String>()
        Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attributes: BasicFileAttributes): FileVisitResult {
                entries.add("${root.relativize(file)}\u0000${attributes.size()}\u0000${attributes.lastModifiedTime().toMillis()}")
                return FileVisitResult.CONTINUE
            }
        })
        entries.sort()
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("$FORMAT_VERSION\n$root\n".toByteArray())
        for (entry in entries) digest.update("$entry\n".toByteArray())
        return HexFormat.of().formatHex(digest.digest(), 0, KEY_BYTES)
    }

    private const val KEY_BYTES = 16
}
