package gg.sona.sora.conformance

import java.util.Base64

object WireFormat {
    private const val PREFIX = "sora:"

    fun encode(fields: List<String>): String =
        fields.joinToString(" ", PREFIX) { "=" + Base64.getEncoder().withoutPadding().encodeToString(it.toByteArray()) }

    fun decode(line: String): List<String>? {
        if (!line.startsWith(PREFIX)) return null
        return line.removePrefix(PREFIX).split(' ').map { Base64.getDecoder().decode(it.removePrefix("=")).decodeToString() }
    }
}
