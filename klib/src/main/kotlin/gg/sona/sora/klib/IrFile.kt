package gg.sona.sora.klib

class IrFile internal constructor(private val component: IrComponent, val index: Int) {
    private val declarations by lazy { component.declarations.declarationRow(index) }
    private val bodies by lazy { component.bodies.row(index) }
    private val types by lazy { component.types.row(index) }
    private val signatures by lazy { component.signatures.row(index) }
    private val strings by lazy { component.strings.row(index) }
    private val debugInfo by lazy { component.debugInfo?.row(index) }
    private val fileEntries by lazy { component.fileEntries?.row(index) }
    private val wrappers by lazy { ReferenceWrappers(bodyCount, signatureCount) }

    val declarationCount: Int get() = declarations.size

    val bodyCount: Int get() = bodies.size

    val typeCount: Int get() = types.size

    val signatureCount: Int get() = signatures.size

    val stringCount: Int get() = strings.size

    fun declarationId(position: Int): Int = declarations.id(position)

    fun declarationPosition(id: Int): Int = declarations.positionOf(id)

    fun header(decoder: IrDecoder): Int {
        val files = component.files
        return decoder.decode(Message.FILE, files.segment, files.start(index), files.end(index), FILE_START)
    }

    fun declaration(position: Int, decoder: IrDecoder): Int = declarations.let {
        decoder.decode(Message.DECLARATION, it.segment, it.start(position), it.end(position), FILE_START)
    }

    fun statementBody(body: Int, parentStart: Int, decoder: IrDecoder): Int =
        body(Message.STATEMENT, body, parentStart, decoder)

    fun expressionBody(body: Int, parentStart: Int, decoder: IrDecoder): Int =
        body(Message.EXPRESSION, body, parentStart, decoder)

    fun type(type: Int, decoder: IrDecoder): Int = decode(Message.TYPE, types, type, IrDecoder.NO_PARENT, decoder)

    fun signature(signature: Int, decoder: IrDecoder): Int =
        if (signature >= signatureCount) decoder.tree.allocate(Schemas[Message.SCOPE_LOCAL_SIGNATURE].template)
        else decode(Message.SIGNATURE, signatures, signature, IrDecoder.NO_PARENT, decoder)

    fun fileEntry(entry: Int, decoder: IrDecoder): Int {
        val table = fileEntries ?: throw MalformedKlibException("File entry $entry is referenced but the table is absent")
        return decode(Message.FILE_ENTRY, table, entry, IrDecoder.NO_PARENT, decoder)
    }

    fun wrapperName(signature: Int): String = wrappers.name(signature)

    fun string(string: Int): String = StringDecoder.decode(strings.segment, strings.start(string), strings.end(string))

    fun mentions(words: Set<String>): Boolean = strings.containsAny(words.map(String::encodeToByteArray))

    fun signatureDescription(debugInfoIndex: Int): String? =
        debugInfo?.takeIf { debugInfoIndex != IrTree.NONE }?.let { StringDecoder.decode(it.segment, it.start(debugInfoIndex), it.end(debugInfoIndex)) }

    fun qualifiedName(tree: IrTree, block: Int): String {
        val name = StringBuilder()
        tree.forEachElement(block) {
            if (name.isNotEmpty()) name.append('.')
            name.append(string(it))
        }
        return name.toString()
    }

    internal fun stringTable(): ByteTable = strings

    private fun body(message: Message, body: Int, parentStart: Int, decoder: IrDecoder): Int {
        if (body >= bodyCount) return wrappers.ofBody(body).body(decoder.tree, parentStart)
        val node = decode(message, bodies, body, parentStart, decoder)
        return if (decoder.hasOldReferences) ReferenceUpgrade(this, wrappers, decoder.tree, body).upgrade(node) else node
    }

    private fun decode(message: Message, table: ByteTable, element: Int, parentStart: Int, decoder: IrDecoder): Int =
        decoder.decode(message, table.segment, table.start(element), table.end(element), parentStart)

    private companion object {
        const val FILE_START = 0
    }
}
