package gg.sona.sora.lower

import gg.sona.sora.klib.CityHash
import gg.sona.sora.klib.ClassKind
import gg.sona.sora.klib.Fingerprint
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.SignatureHasher
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.Visibility

internal class Resolver(private val libraries: List<Library>) {
    private val hasher = SignatureHasher()
    private val superclasses = HashMap<Declaration, List<Declaration>>()
    private val ancestors = HashMap<Declaration, Set<Declaration>>()
    private val overridden = HashMap<Declaration, List<Declaration>>()
    private val published = HashMap<Fingerprint, Declaration>()
    private val absent = HashSet<Fingerprint>()
    private val inherited = HashMap<Fingerprint, Declaration>()
    private val inheritedLocally = HashMap<Pair<Scope, SymbolReference>, Declaration>()
    private val mangler = Mangler(this)
    private val escaping = EscapingDeclarations(this)
    private val functionInterfaces = FunctionInterfaces(this)
    private val forwardDeclarations = ForwardDeclarations(this)

    fun priority(library: Library): Int = -libraries.indexOf(library)

    fun resolve(scope: Scope, symbol: SymbolReference): Declaration {
        scope[symbol]?.let { return it }
        if (inheritedLocally.isNotEmpty()) inheritedLocally[scope to symbol]?.let { return it }
        val source = scope.source
        source.resolved[symbol]?.let { return it }
        val signature = fingerprint(source, symbol)
        (inherited[signature] ?: declared(source, symbol, signature))?.let { return it.also { source.resolved[symbol] = it } }
        if (symbol.kind == SymbolKind.CLASS || symbol.kind == SymbolKind.FUNCTION) functionInterfaces.find(source.name(symbol))?.let { return it }
        if (symbol.kind == SymbolKind.CLASS) forwardDeclarations.find(source.name(symbol))?.let { return it.also { source.resolved[symbol] = it } }
        if (symbol.kind == SymbolKind.FUNCTION) {
            inheritedMember(source, symbol)?.let { return it.also { inherited[signature] = it } }
            localMember(scope, symbol)?.let { return it }
        }
        escaping.scopeOf(scope, symbol)?.let { return resolve(it, symbol) }
        throw UnresolvedSymbolException(source.name(symbol))
    }

    fun identity(scope: Scope, symbol: SymbolReference): Any {
        if (scope[symbol] != null) return scope.source to symbol
        val signature = fingerprint(scope.source, symbol)
        return if (hasher.isPublic) signature else scope.source.library to signature
    }

    fun declared(scope: Scope, symbol: SymbolReference): Declaration? =
        scope[symbol] ?: scope.source.declared[symbol]
            ?: declared(scope.source, symbol, fingerprint(scope.source, symbol))?.also { scope.source.declared[symbol] = it }

    fun classNamed(packageName: String, name: String): Declaration {
        functionInterfaces.find("$packageName/$name")?.let { return it }
        val topLevel = fingerprint(packageName, name.substringBefore('.'))
        val signature = fingerprint(packageName, name)
        return libraries.firstNotNullOfOrNull { it.declarations[signature] } ?: find(libraries, topLevel, signature)
            ?: throw UnresolvedSymbolException("$packageName/$name")
    }

    fun topLevelFunction(packageName: String, description: String): Declaration =
        topLevelFunctionOrNull(packageName, description) ?: throw UnresolvedSymbolException("$packageName/$description")

    fun topLevelFunctionOrNull(packageName: String, description: String): Declaration? {
        hasher.hash(packageName, description.takeWhile(Char::isLetterOrDigit), CityHash.of(description))
        val signature = hasher.fingerprint()
        return libraries.firstNotNullOfOrNull { it.declarations[signature] } ?: find(libraries, signature, signature)
    }

    fun functionNamed(name: String): Declaration? = functionInterfaces.find(name)

    fun withoutSuspension(type: Declaration): Declaration? {
        if (!type.isSynthetic || !type.name.startsWith(SUSPENDING)) return null
        return functionNamed("kotlin/Function${type.name.removePrefix(SUSPENDING).toInt() + 1}")
    }

    fun define(type: Declaration, supertypes: List<Declaration>) {
        superclasses[type] = supertypes
    }

    fun implementation(type: Declaration, base: Declaration): Declaration? = overriding(type, base) ?: matching(type, base)

    private fun matching(type: Declaration, base: Declaration): Declaration? {
        val owner = base.owner ?: return null
        if (type.classFlags.kind == ClassKind.INTERFACE || owner !in ancestors(type)) return null
        val classes = generateSequence(type, ::superclass)
        val candidates = classes.flatMap { it.functions }.filter { it.simpleName == base.simpleName && it.parameters.size == base.parameters.size }.toList()
        if (candidates.isEmpty()) return null
        val arguments = mangler.typeArguments(type)
        fun signature(function: Declaration) = mangler.substitute(function, arguments)
        val expected = signature(base)
        return candidates.firstOrNull { signature(it) == expected }?.takeUnless { it.isAbstract }
    }

    private fun overriding(type: Declaration, base: Declaration): Declaration? {
        val own = type.functions.firstOrNull { overrides(it, base) }
        if (own != null && !own.isAbstract) return own
        val (interfaces, classes) = supertypes(type).partition { it.classFlags.kind == ClassKind.INTERFACE }
        val defaults = interfaces.mapNotNull { overriding(it, base) }.distinct()
        classes.firstNotNullOfOrNull { overriding(it, base) }?.let { inherited ->
            return defaults.firstOrNull { it !== inherited && overrides(it, inherited) } ?: inherited
        }
        return defaults.firstOrNull { candidate -> defaults.all { overrides(candidate, it) } }
    }

    fun superclass(type: Declaration): Declaration? =
        supertypes(type).firstOrNull { it.classFlags.kind != ClassKind.INTERFACE && it.name != ANY }

    fun isSubclass(type: Declaration, base: Declaration): Boolean = base.name == ANY || base in ancestors(type)

    fun withDefaults(scope: Scope, symbol: SymbolReference, function: Declaration, isMissing: BooleanArray): Declaration =
        findDefaults(function, isMissing)
            ?: inheritedMembers(scope, symbol).firstNotNullOfOrNull { findDefaults(it, isMissing) }
            ?: throw UnsupportedFeatureException("Omitted argument in a call to ${function.name}")

    private fun inheritedMembers(scope: Scope, symbol: SymbolReference): List<Declaration> {
        localMembers(scope, symbol)?.let { return it }
        val member = MemberSignature.read(scope.source, symbol.signature) ?: return emptyList()
        return exactMembers(owner(scope.source, symbol, member), member)
    }

    fun abstractFunction(type: Declaration): Declaration {
        functionInterfaces.invocation(type)?.let { return it }
        val candidates = ancestors(type).flatMap { it.functions }.filter(Declaration::isAbstract)
        return candidates.first { candidate -> candidates.none { it !== candidate && overrides(it, candidate) } && implementation(type, candidate) == null }
    }

    fun overrides(function: Declaration, base: Declaration): Boolean =
        function === base || overridden(function).any { overrides(it, base) }

    fun ancestors(type: Declaration): Set<Declaration> =
        ancestors[type] ?: supertypes(type).flatMapTo(linkedSetOf(type), ::ancestors).also { ancestors[type] = it }

    private fun findDefaults(function: Declaration, isMissing: BooleanArray): Declaration? {
        val providesAll = isMissing.indices.all { !isMissing[it] || function.tree[function.parameters[it], Slot.INITIALIZER] != IrTree.NONE }
        if (providesAll) return function
        if (function.kind != NodeKind.FUNCTION) return null
        return overridden(function).firstNotNullOfOrNull { findDefaults(it, isMissing) }
    }

    private fun localMember(scope: Scope, symbol: SymbolReference): Declaration? {
        val specific = localMembers(scope, symbol) ?: return null
        val result = specific.firstOrNull { !it.isAbstract } ?: specific.firstOrNull()
            ?: throw UnsupportedFeatureException("Inherited member of a local class in ${scope.source.name(symbol)}")
        inheritedLocally[scope to symbol] = result
        return result
    }

    private fun localMembers(scope: Scope, symbol: SymbolReference): List<Declaration>? {
        val member = LocalMemberSignature.read(scope.source, symbol.signature) ?: return null
        val owner = member.owners.firstNotNullOfOrNull { owner -> declared(scope, owner)?.takeIf { it.kind == NodeKind.CLASS } } ?: return null
        val prefix = mangler.prefix(owner)
        val arguments = mangler.typeArguments(owner)
        return mostSpecific(membersOf(owner).filter { CityHash.of(prefix + mangler.substitute(it, arguments)) == member.hash })
    }

    private fun membersOf(type: Declaration): List<Declaration> = (ancestors(type) + classNamed("kotlin", "Any")).flatMap { it.functions }

    private fun mostSpecific(functions: List<Declaration>): List<Declaration> =
        functions.filter { candidate -> functions.none { it !== candidate && overrides(it, candidate) } }

    private fun inheritedMember(source: SourceFile, symbol: SymbolReference): Declaration? {
        val member = MemberSignature.read(source, symbol.signature) ?: return null
        val owner = owner(source, symbol, member)
        return inheritedMember(owner, member) ?: substitutedMember(owner, member)
    }

    private fun owner(source: SourceFile, symbol: SymbolReference, member: MemberSignature): Declaration {
        if (member.isPrivate) return privateOwner(source, symbol, member)
        return functionInterfaces.find("${member.packageName}/${member.owner}") ?: classNamed(member.packageName, member.owner)
    }

    private fun privateOwner(source: SourceFile, symbol: SymbolReference, member: MemberSignature): Declaration {
        check(hasher.hashTopLevel(source.file, symbol.signature)) { "${source.name(symbol)} has no file" }
        val topLevel = hasher.fingerprint()
        source.library.load(topLevel)
        val nested = member.owner.split('.').drop(1)
        return nested.fold(source.library.declarations.getValue(topLevel)) { owner, name ->
            owner.members.first { it.kind == NodeKind.CLASS && it.simpleName == name }
        }
    }

    private fun inheritedMember(type: Declaration, member: MemberSignature): Declaration? {
        for (supertype in supertypes(type)) {
            val (packageName, name) = supertype.name.split('/')
            hasher.hash(packageName, "$name.${member.member}", member.hash, member.flags)
            supertype.source.library.declarations[hasher.fingerprint()]?.takeUnless { it.function.visibility == Visibility.PRIVATE }?.let { return it }
            inheritedMember(supertype, member)?.let { return it }
        }
        return null
    }

    private fun substitutedMember(owner: Declaration, member: MemberSignature): Declaration? {
        val named = membersOf(owner).filter { it.memberPath == member.member }
        val exact = exactMembers(owner, member, named)
        if (exact.isNotEmpty()) return exact.firstOrNull { !it.isAbstract } ?: exact.first()
        val specific = mostSpecific(named.filter { member.parameterCount == null || it.regularParameterCount == member.parameterCount })
        if (specific.size > 1 && specific.any { !it.isAbstract }) {
            throw UnsupportedFeatureException("Choosing between inherited overloads of ${specific.first().name}")
        }
        return specific.firstOrNull()
    }

    private fun exactMembers(owner: Declaration, member: MemberSignature, candidates: List<Declaration> = membersOf(owner)): List<Declaration> {
        val arguments = mangler.typeArguments(owner)
        return mostSpecific(candidates.filter { it.memberPath == member.member && member.describes(mangler.substitute(it, arguments)) })
    }

    fun supertypes(type: Declaration): List<Declaration> = superclasses[type] ?: run {
        val block = type[Slot.SUPER_TYPES]
        val tree = IrTree(64)
        val decoder = IrDecoder(tree)
        val result = List(type.tree.count(block)) { index ->
            val node = type.source.file.type(type.tree.element(block, index), decoder)
            check(tree.kind(node) == NodeKind.SIMPLE_TYPE) { "Supertype of ${type.name} is not a class" }
            resolve(type.scope, SymbolReference(tree[node, Slot.SYMBOL]))
        }
        superclasses[type] = result
        result
    }

    fun overridden(function: Declaration): List<Declaration> = overridden[function] ?: run {
        val block = function[Slot.OVERRIDDEN]
        val symbols = List(function.tree.count(block)) { SymbolReference(function.tree.element(block, it)) }
        symbols.flatMap { overridden(function.scope, it) }.distinct().also { overridden[function] = it }
    }

    private fun overridden(scope: Scope, symbol: SymbolReference): List<Declaration> {
        declared(scope, symbol)?.let { return listOf(it) }
        return inheritedMembers(scope, symbol).ifEmpty { listOf(resolve(scope, symbol)) }
    }

    private fun declared(source: SourceFile, symbol: SymbolReference, signature: Fingerprint): Declaration? {
        if (!hasher.isPublic) return declaredPrivately(source, symbol, signature)
        published[signature]?.let { return it }
        if (signature in absent) return null
        val declaration = libraries.firstNotNullOfOrNull { it.declarations[signature] } ?: run {
            if (!hasher.hashTopLevel(source.file, symbol.signature)) return null
            find(libraries, hasher.fingerprint(), signature)
        }
        if (declaration == null) absent.add(signature) else published[signature] = declaration
        return declaration
    }

    private fun declaredPrivately(source: SourceFile, symbol: SymbolReference, signature: Fingerprint): Declaration? {
        source.library.declarations[signature]?.let { return it }
        return if (hasher.hashTopLevel(source.file, symbol.signature)) find(listOf(source.library), hasher.fingerprint(), signature) else null
    }

    private fun fingerprint(source: SourceFile, symbol: SymbolReference): Fingerprint {
        hasher.hash(source.file, symbol.signature)
        return hasher.fingerprint()
    }

    private fun fingerprint(packageName: String, name: String): Fingerprint {
        hasher.hash(packageName, name, null)
        return hasher.fingerprint()
    }

    private fun find(libraries: List<Library>, topLevel: Fingerprint, signature: Fingerprint): Declaration? {
        for (library in libraries) {
            if (library.load(topLevel)) library.declarations[signature]?.let { return it }
        }
        return null
    }

    private companion object {
        const val ANY = "kotlin/Any"
        const val SUSPENDING = "kotlin.coroutines/SuspendFunction"
    }
}
