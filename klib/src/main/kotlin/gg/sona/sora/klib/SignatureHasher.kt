package gg.sona.sora.klib

class SignatureHasher {
    private val tree = IrTree(256)
    private val decoder = IrDecoder(tree)
    private val state = FingerprintState()

    var isPublic = false
        private set

    val low: Long get() = state.low

    val high: Long get() = state.high

    fun hash(file: IrFile, signature: Int) {
        start()
        mix(file, signature, 0)
        state.finish()
    }

    fun hashTopLevel(file: IrFile, signature: Int): Boolean {
        start()
        val found = mixTopLevel(file, signature, 0)
        state.finish()
        return found
    }

    fun hash(packageName: String, declarationName: String, hash: Long?, flags: Int = 0) {
        start()
        state.byte(PUBLIC)
        packageName.encodeToByteArray().forEach { state.byte(it.toInt()) }
        state.byte(SEPARATOR)
        declarationName.encodeToByteArray().forEach { state.byte(it.toInt()) }
        mixIdentity(hash != null, hash ?: 0, flags)
        state.finish()
    }

    fun fingerprint(): Fingerprint = Fingerprint(low, high)

    private fun start() {
        tree.clear()
        state.reset()
        isPublic = true
    }

    private fun mix(file: IrFile, signature: Int, depth: Int) {
        val node = decode(file, signature, depth)
        when (tree.kind(node)) {
            NodeKind.COMMON_SIGNATURE -> mixCommon(file, node)
            NodeKind.ACCESSOR_SIGNATURE -> mixAccessor(file, node, depth)
            NodeKind.COMPOSITE_SIGNATURE -> {
                state.byte(COMPOSITE)
                mix(file, tree[node, Slot.CONTAINER], depth + 1)
                mix(file, tree[node, Slot.INNER], depth + 1)
            }
            NodeKind.FILE_LOCAL_SIGNATURE -> mixFileLocal(file, node, depth)
            NodeKind.LOCAL_SIGNATURE -> {
                state.byte(LOCAL)
                mixName(file, tree[node, Slot.DECLARATION_NAME])
                mixHash(node)
            }
            else -> {
                mixFile(file)
                mixHash(node)
            }
        }
    }

    private fun mixTopLevel(file: IrFile, signature: Int, depth: Int): Boolean {
        val node = decode(file, signature, depth)
        return when (tree.kind(node)) {
            NodeKind.COMMON_SIGNATURE -> mixTopLevelCommon(file, node)
            NodeKind.ACCESSOR_SIGNATURE -> mixTopLevel(file, tree[node, Slot.CONTAINER], depth + 1)
            NodeKind.COMPOSITE_SIGNATURE -> mixTopLevelComposite(file, node, depth)
            NodeKind.FILE_LOCAL_SIGNATURE -> {
                val container = decode(file, tree[node, Slot.CONTAINER], depth + 1)
                val isTopLevel = tree.kind(container) == NodeKind.COMMON_SIGNATURE && nameLength(file, container) == 0
                if (isTopLevel) mixFileLocal(file, node, depth)
                isTopLevel || mixTopLevel(file, tree[node, Slot.CONTAINER], depth + 1)
            }
            else -> false
        }
    }

    private fun mixTopLevelComposite(file: IrFile, node: Int, depth: Int): Boolean {
        val container = tree[node, Slot.CONTAINER]
        if (tree.kind(decode(file, container, depth + 1)) != NodeKind.FILE_SIGNATURE) return mixTopLevel(file, container, depth + 1)
        state.byte(COMPOSITE)
        mix(file, container, depth + 1)
        return mixTopLevel(file, tree[node, Slot.INNER], depth + 1)
    }

    private fun mixTopLevelCommon(file: IrFile, node: Int): Boolean {
        val flags = tree[node, Slot.FLAGS]
        val inherited = flags and INHERITED_FLAGS
        val length = nameLength(file, node)
        val topLevelLength = firstSegmentLength(file, node)
        if (length == 0) return false
        if (length == topLevelLength && flags == inherited) {
            mixCommon(file, node)
        } else {
            state.byte(PUBLIC)
            mixName(file, tree[node, Slot.PACKAGE_NAME])
            state.byte(SEPARATOR)
            mixName(file, tree[node, Slot.DECLARATION_NAME], topLevelLength)
            mixIdentity(false, 0, inherited)
        }
        return true
    }

    private fun mixCommon(file: IrFile, node: Int) {
        state.byte(PUBLIC)
        mixName(file, tree[node, Slot.PACKAGE_NAME])
        state.byte(SEPARATOR)
        mixName(file, tree[node, Slot.DECLARATION_NAME])
        mixHash(node)
    }

    private fun mixAccessor(file: IrFile, node: Int, depth: Int) {
        val property = decode(file, tree[node, Slot.CONTAINER], depth + 1)
        if (tree.kind(property) != NodeKind.COMMON_SIGNATURE) throw MalformedKlibException("Accessor signature has no property")
        state.byte(PUBLIC)
        mixName(file, tree[property, Slot.PACKAGE_NAME])
        state.byte(SEPARATOR)
        mixName(file, tree[property, Slot.DECLARATION_NAME])
        state.byte(DOT)
        val strings = file.stringTable()
        val name = tree[node, Slot.ACCESSOR_NAME]
        state.bytes(strings.segment, strings.start(name), strings.end(name))
        mixHash(node)
    }

    private fun mixFileLocal(file: IrFile, node: Int, depth: Int) {
        mixFile(file)
        mix(file, tree[node, Slot.CONTAINER], depth + 1)
        mixHash(node)
    }

    private fun mixFile(file: IrFile) {
        isPublic = false
        state.byte(FILE)
        state.long(file.index.toLong())
    }

    private fun mixHash(node: Int) {
        if (tree.kind(node) == NodeKind.FILE_SIGNATURE) return
        val hasHash = tree[node, Slot.HAS_HASH] != 0
        val isNamed = tree.kind(node) == NodeKind.COMMON_SIGNATURE || tree.kind(node) == NodeKind.ACCESSOR_SIGNATURE
        mixIdentity(hasHash, if (hasHash) tree.long(node, Slot.HASH_LOW) else 0, if (isNamed) tree[node, Slot.FLAGS] else 0)
    }

    private fun mixIdentity(hasHash: Boolean, hash: Long, flags: Int) {
        state.byte(if (hasHash) HASHED else UNHASHED)
        state.long(hash)
        state.long((flags and INTEROP_FLAG.inv()).toLong())
    }

    private fun mixName(file: IrFile, block: Int, limit: Int = Int.MAX_VALUE) {
        val strings = file.stringTable()
        var remaining = limit
        for (index in 0..<tree.count(block)) {
            if (index > 0) {
                if (remaining == 0) return
                state.byte(DOT)
                remaining--
            }
            val string = tree.element(block, index)
            val start = strings.start(string)
            val length = minOf(strings.end(string) - start, remaining)
            state.bytes(strings.segment, start, start + length)
            remaining -= length
        }
    }

    private fun nameLength(file: IrFile, node: Int): Int {
        val strings = file.stringTable()
        val block = tree[node, Slot.DECLARATION_NAME]
        var length = maxOf(tree.count(block) - 1, 0)
        tree.forEachElement(block) { length += strings.end(it) - strings.start(it) }
        return length
    }

    private fun firstSegmentLength(file: IrFile, node: Int): Int {
        val block = tree[node, Slot.DECLARATION_NAME]
        if (tree.count(block) == 0) return 0
        val strings = file.stringTable()
        val string = tree.element(block, 0)
        val start = strings.start(string)
        val length = strings.end(string) - start
        for (offset in 0..<length) if (SegmentReader.byte(strings.segment, start + offset) == DOT) return offset
        return length
    }

    private fun decode(file: IrFile, signature: Int, depth: Int): Int {
        if (depth > MAX_DEPTH) throw MalformedKlibException("Signature $signature is nested too deeply")
        return file.signature(signature, decoder)
    }

    private companion object {
        const val MAX_DEPTH = 256
        const val PUBLIC = 1
        const val COMPOSITE = 2
        const val LOCAL = 3
        const val FILE = 4
        const val UNHASHED = 5
        const val HASHED = 6
        const val SEPARATOR = '/'.code
        const val DOT = '.'.code
        const val INHERITED_FLAGS = 0b0101
        const val INTEROP_FLAG = 0b0100
    }
}
