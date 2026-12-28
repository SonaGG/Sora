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

internal class Resolver(private val libraries: List<Library>) {
    private val hasher = SignatureHasher()
    private val superclasses = HashMap<Declaration, List<Declaration>>()
    private val ancestors = HashMap<Declaration, Set<Declaration>>()
    private val inherited = HashMap<Fingerprint, Declaration>()
    private val inheritedLocally = HashMap<Pair<Scope, SymbolReference>, Declaration>()
    private val mangler = Mangler(this)
    private val functionInterfaces = FunctionInterfaces(this)

    fun resolve(scope: Scope, symbol: SymbolReference): Declaration {
        scope[symbol]?.let { return it }
        inheritedLocally[scope to symbol]?.let { return it }
        val source = scope.source
        val signature = fingerprint(source, symbol)
        (inherited[signature] ?: declared(source, symbol, signature))?.let { return it }
        if (symbol.kind == SymbolKind.CLASS || symbol.kind == SymbolKind.FUNCTION) functionInterfaces.find(source.name(symbol))?.let { return it }
        val member = if (symbol.kind == SymbolKind.FUNCTION) inheritedMember(source, symbol) ?: localMember(scope, symbol) else null
        return member?.also { inherited[signature] = it } ?: throw UnresolvedSymbolException(source.name(symbol))
    }

    fun declared(scope: Scope, symbol: SymbolReference): Declaration? =
        scope[symbol] ?: declared(scope.source, symbol, fingerprint(scope.source, symbol))

    fun find(scope: Scope, symbol: SymbolReference): Declaration? =
        try {
            resolve(scope, symbol)
        } catch (_: UnresolvedSymbolException) {
            null
        }

    fun classNamed(packageName: String, name: String): Declaration {
        functionInterfaces.find("$packageName/$name")?.let { return it }
        val topLevel = fingerprint(packageName, name.substringBefore('.'))
        val signature = fingerprint(packageName, name)
        return libraries.firstNotNullOfOrNull { it.declarations[signature] } ?: find(libraries, topLevel, signature)
            ?: throw UnresolvedSymbolException("$packageName/$name")
    }

    fun functionNamed(name: String): Declaration? = functionInterfaces.find(name)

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
        fun signature(function: Declaration) = mangler.substitute(mangler.signature(function), arguments[function.owner].orEmpty())
        val expected = signature(base)
        return candidates.firstOrNull { signature(it) == expected }?.takeUnless { it.isAbstract }
    }

    private fun overriding(type: Declaration, base: Declaration): Declaration? {
        val own = type.functions.firstOrNull { overrides(it, base) }
        if (own != null && !own.isAbstract) return own
        val (interfaces, classes) = supertypes(type).partition { it.classFlags.kind == ClassKind.INTERFACE }
        classes.firstNotNullOfOrNull { overriding(it, base) }?.let { return it }
        val defaults = interfaces.mapNotNull { overriding(it, base) }.distinct()
        return defaults.firstOrNull { candidate -> defaults.all { overrides(candidate, it) } }
    }

    fun superclass(type: Declaration): Declaration? =
        supertypes(type).firstOrNull { it.classFlags.kind != ClassKind.INTERFACE && it.name != ANY }

    fun isSubclass(type: Declaration, base: Declaration): Boolean = base.name == ANY || base in ancestors(type)

    fun withDefaults(function: Declaration, isMissing: BooleanArray): Declaration = findDefaults(function, isMissing)
        ?: throw UnsupportedFeatureException("Omitted argument in a call to ${function.name}")

    fun abstractFunction(type: Declaration): Declaration {
        val candidates = ancestors(type).flatMap { it.functions }.filter(Declaration::isAbstract)
        return candidates.first { candidate -> candidates.none { it !== candidate && overrides(it, candidate) } && implementation(type, candidate) == null }
    }

    fun overrides(function: Declaration, base: Declaration): Boolean =
        function === base || overridden(function).any { overrides(it, base) }

    fun ancestors(type: Declaration): Set<Declaration> =
        ancestors[type] ?: supertypes(type).flatMapTo(hashSetOf(type), ::ancestors).also { ancestors[type] = it }

    private fun findDefaults(function: Declaration, isMissing: BooleanArray): Declaration? {
        val providesAll = isMissing.indices.all { !isMissing[it] || function.tree[function.parameters[it], Slot.INITIALIZER] != IrTree.NONE }
        if (providesAll) return function
        if (function.kind != NodeKind.FUNCTION) return null
        return overridden(function).firstNotNullOfOrNull { findDefaults(it, isMissing) }
    }

    private fun localMember(scope: Scope, symbol: SymbolReference): Declaration? {
        val member = LocalMemberSignature.read(scope.source, symbol.signature) ?: return null
        val owner = member.owners.firstNotNullOfOrNull { scope[it] } ?: return null
        val prefix = mangler.prefix(scope, owner.symbol.signature)
        val arguments = mangler.typeArguments(owner)
        val inherited = ancestors(owner).flatMap { it.functions } + classNamed("kotlin", "Any").functions
        val matches = inherited.filter {
            CityHash.of(prefix + mangler.substitute(mangler.signature(it), arguments[it.owner].orEmpty())) == member.hash
        }
        val specific = matches.filter { candidate -> matches.none { it !== candidate && overrides(it, candidate) } }
        val result = specific.firstOrNull { !it.isAbstract } ?: specific.firstOrNull()
            ?: throw UnsupportedFeatureException("Inherited member of local class ${owner.name}")
        inheritedLocally[scope to symbol] = result
        return result
    }

    private fun inheritedMember(source: SourceFile, symbol: SymbolReference): Declaration? {
        val member = MemberSignature.read(source, symbol.signature) ?: return null
        val owner = functionInterfaces.find("${member.packageName}/${member.owner}") ?: classNamed(member.packageName, member.owner)
        return inheritedMember(owner, member) ?: substitutedMember(owner, member)
    }

    private fun inheritedMember(type: Declaration, member: MemberSignature): Declaration? {
        for (supertype in supertypes(type)) {
            val (packageName, name) = supertype.name.split('/')
            hasher.hash(packageName, "$name.${member.member}", member.hash, member.flags)
            supertype.source.library.declarations[hasher.fingerprint()]?.let { return it }
            inheritedMember(supertype, member)?.let { return it }
        }
        return null
    }

    private fun substitutedMember(owner: Declaration, member: MemberSignature): Declaration? {
        val named = (ancestors(owner) + classNamed("kotlin", "Any")).flatMap { it.functions }.filter { it.memberPath == member.member }
        val candidates = named.filter { member.parameterCount == null || it.regularParameterCount == member.parameterCount }
        val specific = candidates.filter { candidate -> candidates.none { it !== candidate && overrides(it, candidate) } }
        if (specific.size > 1 && specific.any { !it.isAbstract }) throw UnsupportedFeatureException("Choosing between inherited overloads of ${specific.first().name}")
        return specific.firstOrNull()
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

    private fun overridden(function: Declaration): List<Declaration> {
        val block = function[Slot.OVERRIDDEN]
        return List(function.tree.count(block)) { resolve(function.scope, SymbolReference(function.tree.element(block, it))) }
    }

    private fun declared(source: SourceFile, symbol: SymbolReference, signature: Fingerprint): Declaration? {
        val candidates = if (hasher.isPublic) libraries else listOf(source.library)
        candidates.firstNotNullOfOrNull { it.declarations[signature] }?.let { return it }
        return if (hasher.hashTopLevel(source.file, symbol.signature)) find(candidates, hasher.fingerprint(), signature) else null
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
    }
}
