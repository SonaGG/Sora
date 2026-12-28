package gg.sona.sora.klib

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class IrDecoderTest {
    private val decoder = IrDecoder()
    private val tree = decoder.tree

    @Test
    fun resolvesLocalCoordinatesAgainstTheParent() {
        val bytes = WireWriter.message {
            field(4) { field(1) { field(3) { getValue(this, -3, 7, 1) } } }
            field(8, WireWriter.localCoordinates(10, 40))
        }
        val body = decode(Message.STATEMENT, bytes, parentStart = 100)
        assertRange(110, 150, body)
        assertRange(107, 114, tree[body, Slot.STATEMENTS])
    }

    @Test
    fun globalCoordinatesIgnoreTheParent() {
        val bytes = WireWriter.message {
            field(1) { field(16) { field(1, WireWriter.symbol(SymbolKind.VARIABLE, 9)) } }
            field(2, 4)
            field(3, WireWriter.coordinates(25, 5))
        }
        val node = decode(Message.EXPRESSION, bytes, parentStart = 100)
        assertEquals(NodeKind.GET_VALUE, tree.kind(node))
        assertRange(25, 30, node)
        assertEquals(4, tree[node, Slot.TYPE])
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        assertEquals(SymbolKind.VARIABLE to 9, symbol.kind to symbol.signature)
    }

    @Test
    fun unifiesEveryArgumentEncoding() {
        val value: WireWriter.() -> Unit = { getValue(this, 0, 1, 7) }
        val current = WireWriter.message { field(8) { symbol(1).field(5, value).field(5) { field(44) {} }.packed(6, 3, -1) } }
        val wrapped = WireWriter.message {
            field(8) { symbol(1).field(2) { packed(4, 3, -1).field(6) { field(1, value) }.field(6) {} } }
        }
        val split = WireWriter.message { field(8) { symbol(1).field(2) { field(1, value).field(3) {}.packed(4, 3, -1) } } }
        for (bytes in listOf(current, wrapped, split)) {
            tree.clear()
            val call = decode(Message.EXPRESSION, bytes + WireWriter.message { field(2, 0) }, parentStart = 0)
            val kinds = mutableListOf<NodeKind>()
            tree.forEachChild(call, Slot.ARGUMENTS) { kinds += tree.kind(it) }
            assertEquals(listOf(NodeKind.GET_VALUE, NodeKind.MISSING), kinds)
            val types = tree[call, Slot.TYPE_ARGUMENTS]
            assertEquals(listOf(3, -1), List(tree.count(types)) { tree.element(types, it) })
        }
    }

    @Test
    fun readsEveryConstant() {
        val values = mapOf<ConstKind, Pair<Long, WireWriter.() -> Unit>>(
            ConstKind.NULL to (1L to { field(1, 1) }),
            ConstKind.BYTE to (-1L to { field(4, -1) }),
            ConstKind.LONG to (Long.MIN_VALUE to { field(7, Long.MIN_VALUE) }),
            ConstKind.FLOAT to ((-1.5f).toRawBits().toLong() to { fixed32(8, (-1.5f).toRawBits()) }),
            ConstKind.DOUBLE to (Double.MIN_VALUE.toRawBits() to { fixed64(9, Double.MIN_VALUE.toRawBits()) }),
            ConstKind.STRING to (12L to { field(10, 12) }),
        )
        for ((kind, value) in values) {
            val node = decode(Message.EXPRESSION, WireWriter.message { field(5, value.second).field(2, 0) }, 0)
            assertEquals(kind.ordinal, tree[node, Slot.CONST_KIND])
            assertEquals(value.first, tree.long(node, Slot.CONST_LOW))
        }
    }

    @Test
    fun legacyTypesMatchCurrentTypes() {
        val classifier = WireWriter.symbol(SymbolKind.CLASS, 3)
        val current = WireWriter.message { field(5) { field(2, classifier).field(3, 0).packed(4, 0, 21) } }
        val legacy = WireWriter.message { field(1) { field(2, classifier).field(3, 1).field(4, 0).field(4, 21) } }
        val expected = decode(Message.TYPE, current, IrDecoder.NO_PARENT)
        val expectedWords = tree.words.copyOf(tree.size)
        tree.clear()
        assertEquals(expected, decode(Message.TYPE, legacy, IrDecoder.NO_PARENT))
        assertContentEquals(expectedWords, tree.words.copyOf(tree.size))
        val projection = TypeProjection(tree.element(tree[expected, Slot.TYPE_PROJECTIONS], 1))
        assertEquals(5 to Variance.INVARIANT, projection.type to projection.variance)
    }

    @Test
    fun normalizesFileEntries() {
        val old = decode(Message.FILE_ENTRY, WireWriter.message { field(1, "a/Б.kt".encodeToByteArray()).packed(2, 0, 4, 9) }, 0)
        assertEquals("a/Б.kt", tree.text(tree[old, Slot.FILE_NAME_TEXT]))
        assertEquals(listOf(0, 4, 9), elements(tree[old, Slot.LINE_STARTS]))
        val new = decode(Message.FILE_ENTRY, WireWriter.message { field(3, 2).field(4, 8).packed(5, 0, 4, 5) }, 0)
        assertEquals(8 to 2, tree[new, Slot.FILE_NAME] to tree[new, Slot.FIRST_RELEVANT_LINE])
        assertEquals(listOf(0, 4, 9), elements(tree[new, Slot.LINE_STARTS]))
    }

    @Test
    fun growsWithLongLists() {
        val lines = LongArray(5000) { it.toLong() }
        val entry = decode(Message.FILE_ENTRY, WireWriter.message { packed(2, *lines).packed(2, 7) }, 0)
        assertEquals(lines.map { it.toInt() } + 7, elements(tree[entry, Slot.LINE_STARTS]))
    }

    @Test
    fun skipsUnknownFields() {
        val known = WireWriter.message { getValue(this, 1, 2, 3) }
        val unknown = WireWriter.message { field(63, 1).field(64, ByteArray(9)).fixed32(1000, 1).fixed64(1 shl 28, 1) }
        val node = decode(Message.EXPRESSION, unknown + known + unknown, 0)
        assertRange(1, 3, node)
    }

    @Test
    fun rejectsInvalidMessages() {
        assertMalformed("no known kind") { field(2, 1) }
        assertMalformed("no type") { field(6) { field(1, 0) } }
        assertMalformed("lacks required field 1") { field(6) {}.field(2, 1) }
        assertMalformed("Wire type") { field(6) { field(1) {} }.field(2, 1) }
        assertMalformed("Invalid symbol") { field(6) { field(1, 200) }.field(2, 1) }
        assertMalformed("no known value") { field(5) {}.field(2, 1) }
        assertMalformed("Required expression is missing") { field(18) { field(1) { field(44) {} } }.field(2, 1) }
        assertMalformed("Unknown enumeration value 12") { field(14) { field(1, 12) }.field(2, 1) }
    }

    @Test
    fun deepNestingNeedsADeepStack() {
        val bytes = nested(4000)
        val failure = runWithStack(256L shl 10) { decode(Message.EXPRESSION, bytes, 0) }.exceptionOrNull()
        assertEquals(true, failure is MalformedKlibException, "$failure")
        assertEquals(0, tree.size)
        val node = runWithStack(64L shl 20) { decode(Message.EXPRESSION, bytes, 0) }.getOrThrow()
        assertEquals(NodeKind.GET_CLASS, tree.kind(node))
    }

    private fun <T> runWithStack(size: Long, action: () -> T): Result<T> {
        var result: Result<T>? = null
        Thread(null, { result = runCatching(action) }, "decoder", size).apply { start() }.join()
        return checkNotNull(result)
    }

    private fun nested(levels: Int): ByteArray {
        var bytes = WireWriter.message { getValue(this, 0, 0, 1) }
        repeat(levels) {
            val inner = bytes
            bytes = WireWriter.message { field(18) { field(1, inner) }.field(2, 0) }
        }
        return bytes
    }

    private fun elements(block: Int): List<Int> = List(tree.count(block)) { tree.element(block, it) }

    private fun assertRange(start: Int, end: Int, node: Int) =
        assertEquals(start to end, tree[node, Slot.START_OFFSET] to tree[node, Slot.END_OFFSET])

    private fun assertMalformed(reason: String, define: WireWriter.() -> Unit) {
        val failure = assertFailsWith<MalformedKlibException> { decode(Message.EXPRESSION, WireWriter.message(define), 0) }
        assertEquals(true, reason in failure.message.orEmpty(), failure.message)
    }

    private fun getValue(writer: WireWriter, start: Int, length: Int, signature: Int) {
        writer.field(2, 0).field(4, WireWriter.localCoordinates(start, length))
        writer.field(6) { field(1, WireWriter.symbol(SymbolKind.VARIABLE, signature)) }
    }

    private fun WireWriter.symbol(signature: Int) = field(1, WireWriter.symbol(SymbolKind.FUNCTION, signature))

    private fun decode(message: Message, bytes: ByteArray, parentStart: Int): Int =
        decoder.decode(message, WireWriter.segment(bytes), 0, bytes.size, parentStart)
}
