package gg.sona.sora.fuzz.generate

object Preamble {
    private val content = read("preamble")
    val annotations = read("annotations")

    fun of(packageName: String): String = "package $packageName\n\n$content"

    private fun read(name: String): String = checkNotNull(Preamble::class.java.getResource("/$name.kt.txt")).readText()
}
