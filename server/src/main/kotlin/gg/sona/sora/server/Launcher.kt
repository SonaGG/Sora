package gg.sona.sora.server

import java.nio.file.Path
import kotlin.system.exitProcess
import gg.sona.sora.compiler.Main as CompilerMain

object Launcher {
    @JvmStatic
    fun main(arguments: Array<String>) {
        val home = Path.of(System.getProperty("sora.home")).toAbsolutePath().normalize()
        if (arguments.firstOrNull() == "install") return install(home, arguments.drop(1))
        System.setProperty("sora.native.dir", home.resolve("native").toString())
        System.setProperty("sora.runtime.dir", home.resolve("runtime").toString())
        if (System.getProperty("sora.dependencies") == null) System.setProperty("sora.dependencies", Installer.dataDirectory.resolve("dependencies").toString())
        CompilerMain.main(arguments)
    }

    private fun install(home: Path, options: List<String>) {
        if (options.size > 1) {
            System.err.println("Usage: sora install [<Kotlin/Native home>]")
            exitProcess(2)
        }
        val stock = options.firstOrNull()?.let(Path::of) ?: Installer.defaultStock
        try {
            val installed = Installer(home, stock.toAbsolutePath().normalize()).install()
            println("Installed Sora. Add this line to gradle.properties:\nkotlin.native.home=${installed.toString().replace('\\', '/')}")
        } catch (failure: IllegalStateException) {
            System.err.println(failure.message)
            exitProcess(1)
        }
    }
}
