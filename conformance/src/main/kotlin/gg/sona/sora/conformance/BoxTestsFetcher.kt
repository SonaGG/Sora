package gg.sona.sora.conformance

import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries

class BoxTestsFetcher(private val directory: Path, private val tag: String) {
    fun fetch() {
        require(!directory.exists() || directory.listDirectoryEntries().isEmpty()) { "$directory is not empty" }
        directory.createDirectories()
        git("clone", "--depth", "1", "--filter=blob:none", "--no-checkout", "--branch", tag, "-c", "core.longpaths=true", "-c", "core.autocrlf=false", REPOSITORY, ".")
        git("sparse-checkout", "set", "--no-cone", "/$TESTS/")
        git("checkout")
    }

    private fun git(vararg arguments: String) {
        val builder = ProcessBuilder(listOf("git") + arguments).directory(directory.toFile()).inheritIO()
        builder.environment()["GIT_LFS_SKIP_SMUDGE"] = "1"
        check(builder.start().waitFor() == 0) { "git ${arguments.first()} failed" }
    }

    companion object {
        const val TESTS = "compiler/testData/codegen/box"
        private const val REPOSITORY = "https://github.com/JetBrains/kotlin.git"
    }
}
