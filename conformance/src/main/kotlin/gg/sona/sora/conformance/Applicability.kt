package gg.sona.sora.conformance

class Applicability(private val conditions: NativeConditions, private val includesReflect: Boolean) {
    fun skipReason(test: BoxTest): String? {
        val directives = test.directives
        val targets = directives.words("TARGET_BACKEND")
        val incompatible = INCOMPATIBLE.firstOrNull { it in directives }
        return when {
            test.id.startsWith("multiplatform/k1/") -> "K1-only multiplatform test"
            NATIVE in directives.words("DONT_TARGET_EXACT_BACKEND") -> "DONT_TARGET_EXACT_BACKEND names Native"
            targets.isNotEmpty() && targets.none(NATIVE_OR_ANY::contains) -> "TARGET_BACKEND excludes Native"
            conditions.matches(directives, "DISABLE_NATIVE") -> "DISABLE_NATIVE"
            isIgnored(directives) -> "IGNORE_BACKEND names Native: stock is expected to fail"
            conditions.matches(directives, "IGNORE_NATIVE") -> "IGNORE_NATIVE: stock is expected to fail"
            incompatible != null -> "$incompatible: not run by the Kotlin/Native test runner"
            directives.words("API_VERSION").any("1.4"::equals) -> "API_VERSION is too old for Native"
            directives.words("LANGUAGE_VERSION").any(OLD_LANGUAGES::contains) -> "LANGUAGE_VERSION is too old for Native"
            test.modules.any { module -> module.files.any { !it.name.endsWith(".kt") } } -> "Contains files that are not Kotlin"
            !includesReflect && "WITH_REFLECT" in directives -> "WITH_REFLECT: needs kotlin-reflect"
            BoxFunction.find(test) == null -> "No box function"
            else -> null
        }
    }

    private fun isIgnored(directives: Directives): Boolean =
        listOf("IGNORE_BACKEND", "IGNORE_BACKEND_K2").any { name -> directives.words(name).any(NATIVE_OR_ANY::contains) }

    private companion object {
        const val NATIVE = "NATIVE"
        val NATIVE_OR_ANY = setOf(NATIVE, "ANY")
        val INCOMPATIBLE = listOf("FULL_JDK", "JVM_TARGET", "DIAGNOSTICS")
        val OLD_LANGUAGES = setOf("1.3", "1.4")
    }
}
