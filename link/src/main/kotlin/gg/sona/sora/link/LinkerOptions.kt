package gg.sona.sora.link

internal object LinkerOptions {
    private const val PREFIX = "-Wl,"

    fun of(driverOptions: List<String>): List<String> =
        driverOptions.flatMap { if (it.startsWith(PREFIX)) it.removePrefix(PREFIX).split(',') else listOf(it) }
}
