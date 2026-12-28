package gg.sona.sora.client

import java.io.File
import java.lang.reflect.InvocationTargetException
import java.net.URLClassLoader

class StockCompiler(private val jar: File, private val entryPoint: String) {
    fun run(arguments: Array<String>) {
        val method = loader(jar).loadClass("org.jetbrains.kotlin.cli.utilities.MainKt").getMethod(entryPoint, Array<String>::class.java)
        try {
            method.invoke(null, arguments)
        } catch (failure: InvocationTargetException) {
            throw failure.targetException
        }
    }

    private companion object {
        val loaders = HashMap<File, ClassLoader>()

        fun loader(jar: File): ClassLoader = synchronized(loaders) {
            loaders.getOrPut(jar) { URLClassLoader(arrayOf(jar.toURI().toURL()), ClassLoader.getSystemClassLoader().parent) }
        }
    }
}
