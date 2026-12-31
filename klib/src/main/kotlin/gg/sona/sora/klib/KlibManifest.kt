package gg.sona.sora.klib

import java.io.StringReader
import java.util.Properties

class KlibManifest internal constructor(text: String) {
    val properties: Map<String, String> = parse(text)

    val uniqueName: String get() = required("unique_name")

    val abiVersion: AbiVersion get() = AbiVersion.parse(required("abi_version"))

    val compilerVersion: String? get() = properties["compiler_version"]

    val dependencies: List<String> get() = words("depends")

    val nativeTargets: List<String> get() = words("native_targets")

    val isInterop: Boolean get() = properties["interop"] == "true"

    fun enables(feature: String, since: AbiVersion): Boolean {
        val features = words("language_features")
        if ("-$feature" in features) return false
        return "+$feature" in features || properties["metadata_version"]?.let { AbiVersion.parse(it) >= since } == true
    }

    fun wordsFor(key: String, target: String): List<String> {
        val family = target.substringBefore('_').let { if (it == "macos") "osx" else it }
        return listOf(key, "$key.$target", "$key.${target.substringAfter('_')}", "$key.$family").flatMap(::words)
    }

    fun words(key: String): List<String> = properties[key].orEmpty().split(' ').filter { it.isNotEmpty() }

    private fun required(key: String): String = properties[key] ?: throw MalformedKlibException("Manifest has no $key")

    private fun parse(text: String): Map<String, String> {
        val properties = Properties()
        try {
            properties.load(StringReader(text))
        } catch (failure: IllegalArgumentException) {
            throw MalformedKlibException("Manifest is not a valid properties file", failure)
        }
        return properties.entries.associate { it.key.toString() to it.value.toString() }
    }
}
