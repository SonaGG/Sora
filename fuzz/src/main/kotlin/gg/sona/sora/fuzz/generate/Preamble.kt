package gg.sona.sora.fuzz.generate

object Preamble {
    private val content = checkNotNull(Preamble::class.java.getResource("/preamble.kt.txt")).readText()

    fun of(packageName: String): String = "package $packageName\n\n$content"
}
