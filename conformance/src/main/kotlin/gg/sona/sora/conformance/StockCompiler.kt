package gg.sona.sora.conformance

import gg.sona.sora.codegen.Target
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.net.URLClassLoader
import java.nio.file.Path

class StockCompiler(home: Path) {
    private val compilerClass by lazy {
        if (Target.host == Target.LINUX_ARM64 || Target.host == Target.WINDOWS_ARM64) System.setProperty("os.arch", "amd64")
        System.setProperty("konan.home", home.toString())
        System.setProperty("kotlinc.test.allow.testonly.language.features", "true")
        val jar = home.resolve("konan/lib/kotlin-native-compiler-embeddable.jar")
        val loader = URLClassLoader("stock-compiler", arrayOf(jar.toUri().toURL()), ClassLoader.getPlatformClassLoader())
        loader.loadClass("org.jetbrains.kotlin.cli.bc.K2Native")
    }
    private val execute by lazy { compilerClass.getMethod("exec", PrintStream::class.java, Array<String>::class.java) }

    fun compile(arguments: List<String>): String? {
        val output = ByteArrayOutputStream()
        val compiler = compilerClass.getConstructor().newInstance()
        val code = PrintStream(output, true, Charsets.UTF_8).use { execute.invoke(compiler, it, arguments.toTypedArray()) }
        return if (code.toString() == "OK") null else "$code\n${output.toString(Charsets.UTF_8)}"
    }
}
