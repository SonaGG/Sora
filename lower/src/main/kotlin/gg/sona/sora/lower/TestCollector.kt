package gg.sona.sora.lower

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.klib.Modality
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Visibility
import java.util.Locale

internal class TestCollector(private val program: ProgramLowering, private val source: SourceFile, private val refuse: (String) -> Unit) {
    private val resolver = program.resolver
    private val suites = LinkedHashMap<Declaration, TestSuite>()
    private val topLevel = TestSuite(listOf(source.packageName, facadeName()).filter(String::isNotEmpty).joinToString("."), isIgnored = false)

    var hasTests = false
        private set

    fun collect(): List<TestSuite> {
        for (position in 0..<source.file.declarationCount) visit(source.declaration(position), null)
        return suites.values.filter { it.all(TestRole.TEST).isNotEmpty() } + listOf(topLevel).filterNot(TestSuite::isEmpty)
    }

    private fun visit(declaration: Declaration, owner: Declaration?) {
        when (declaration.kind) {
            NodeKind.FUNCTION -> register(declaration, owner, isInherited = false)
            NodeKind.CLASS -> {
                declaration.members.forEach { visit(it, declaration) }
                inherited(declaration).forEach { register(it, declaration, isInherited = true) }
            }
            else -> Unit
        }
    }

    private fun inherited(type: Declaration): List<Declaration> {
        if (type.classFlags.kind == ClassKind.INTERFACE) return emptyList()
        return generateSequence(resolver.superclass(type), resolver::superclass).flatMap { it.functions }
            .filter { it.function.visibility != Visibility.PRIVATE }
            .filter { function -> TestRole.entries.any { annotated(function, it) != null } && resolver.implementation(type, function) === function }
            .toList()
    }

    private fun register(function: Declaration, owner: Declaration?, isInherited: Boolean) {
        for (role in TestRole.entries) {
            val annotated = annotated(function, role) ?: continue
            hasTests = hasTests || role == TestRole.TEST
            if (function.isSuspend || program.types.ofReturn(function) != Representation.UNIT || function.parameters.size > if (owner == null) 0 else 1) {
                throw UnsupportedFeatureException("Signature of the test function ${function.name}")
            }
            val isIgnored = role == TestRole.TEST && Annotations.has(annotated, IGNORE)
            if (owner == null) topLevel.add(TestFunction(function, role, null, isIgnored, isInherited))
            else suiteOf(owner, role, function)?.add(TestFunction(function, role, owner, isIgnored, isInherited))
        }
    }

    private fun annotated(function: Declaration, role: TestRole): Declaration? = when {
        function.owner?.classFlags?.kind == ClassKind.INTERFACE -> null
        Annotations.has(function, role.annotation) -> function
        else -> resolver.overridden(function).firstNotNullOfOrNull { annotated(it, role) }
    }

    private fun suiteOf(type: Declaration, role: TestRole, function: Declaration): TestSuite? {
        val flags = type.classFlags
        val obstacle = when {
            role.hook != null -> when (flags.kind) {
                ClassKind.COMPANION_OBJECT -> return suite(checkNotNull(type.owner))
                ClassKind.OBJECT -> return suite(type)
                else -> "is neither in an object nor at the top level"
            }
            flags.isInner -> "is in an inner class"
            flags.modality == Modality.ABSTRACT || flags.modality == Modality.SEALED -> return null
            flags.kind == ClassKind.COMPANION_OBJECT -> "is in a companion object"
            type.members.none { it.kind == NodeKind.CONSTRUCTOR && it.parameters.isEmpty() } -> "is in a class without a constructor that takes no arguments"
            else -> return suite(type)
        }
        refuse("${function.dottedName} is marked with ${role.annotation.replace('/', '.')} but never runs because it $obstacle")
        return null
    }

    private fun suite(type: Declaration): TestSuite = suites.getOrPut(type) { TestSuite(type.dottedName, Annotations.has(type, IGNORE)) }

    private fun facadeName(): String {
        val file = source.lines.path.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').replace(UNNAMEABLE, "_")
        val isStart = file.firstOrNull()?.let(Character::isJavaIdentifierStart) == true
        return if (isStart) "${file.replaceFirstChar { it.toString().uppercase(Locale.ENGLISH) }}Kt" else "_${file}Kt"
    }

    private companion object {
        const val IGNORE = "kotlin.test/Ignore"
        val UNNAMEABLE = Regex("[^\\p{L}\\p{Digit}]")
    }
}
