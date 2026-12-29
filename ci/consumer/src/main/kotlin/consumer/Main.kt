package consumer

import gg.sona.sora.codegen.Target
import java.io.File

object Main {
    @JvmStatic
    fun main(arguments: Array<String>) {
        val archives = arguments.drop(1).map(::File)
        check(archives.size == 2 && archives.all { it.length() > 0 })
        println("Resolved Sora ${arguments[0]} for ${Target.entries.size} targets with ${archives.joinToString { it.name }}")
    }
}
