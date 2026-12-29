package gg.sona.sora.gradle

import org.gradle.api.GradleException
import java.io.File

internal object VisualStudio {
    private const val INSTALLER = "Microsoft Visual Studio/Installer/vswhere.exe"
    private const val TOOLS = "Common7/IDE/CommonExtensions/Microsoft/CMake"

    val environmentScript: String get() = if (HostPlatform.current.name.endsWith("ARM64")) "vcvarsarm64.bat" else "vcvars64.bat"

    fun locate(): String {
        val query = listOf("${System.getenv("ProgramFiles(x86)")}/$INSTALLER", "-latest", "-products", "*", "-property", "installationPath")
        val process = ProcessBuilder(query).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        val path = process.inputReader().readText().trim()
        if (process.waitFor() != 0 || path.isEmpty()) throw GradleException("Visual Studio is missing, set sora.vs.home")
        return path.replace('\\', '/')
    }

    fun cmake(studio: String): String = bundled("$studio/$TOOLS/CMake/bin/cmake.exe", "cmake.exe")

    fun ninja(studio: String): String = bundled("$studio/$TOOLS/Ninja/ninja.exe", "ninja.exe")

    private fun bundled(path: String, name: String): String {
        if (File(path).isFile) return path
        val found = System.getenv("PATH").split(File.pathSeparatorChar).map { File(it, name) }.firstOrNull(File::isFile)
        return found?.invariantSeparatorsPath ?: throw GradleException("$name is missing")
    }
}
