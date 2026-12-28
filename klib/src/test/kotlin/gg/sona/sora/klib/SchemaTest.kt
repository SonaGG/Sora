package gg.sona.sora.klib

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SchemaTest {
    private val decoder = IrDecoder()
    private val roots = listOf(
        Message.EXPRESSION, Message.LEGACY_OPERATION, Message.NULLABLE_EXPRESSION, Message.STATEMENT, Message.VARARG_ELEMENT,
        Message.DECLARATION, Message.TYPE, Message.SIGNATURE, Message.FILE, Message.FILE_ENTRY, Message.ANNOTATION,
    )

    @Test
    fun decodesEveryKindWithEveryField() {
        val decoded = HashSet<NodeKind>()
        for (root in roots) {
            for (bytes in MessageSynthesizer.covering(root)) {
                decoder.tree.clear()
                decoded += decoder.tree.kind(decode(root, bytes))
            }
        }
        assertEquals(emptySet(), NodeKind.entries.toSet() - decoded)
    }

    @Test
    fun slotsOfOneNodeDoNotOverlap() {
        for (message in Message.entries.filter { it.kind != null }) {
            val owners = HashMap<Int, Int>()
            for (rule in rules(Schemas[message])) {
                for (offset in 0..<width(rule)) {
                    val previous = owners.put(Rule.slot(rule) + offset, Rule.slot(rule))
                    assertTrue(previous == null || previous == Rule.slot(rule), "$message slot ${Rule.slot(rule) + offset}")
                }
            }
            assertTrue(owners.keys.all { it < Schemas[message].template.size }, "$message")
        }
    }

    @Test
    fun corruptInputOnlyFailsAsMalformed() {
        val random = Random(42)
        var failures = 0
        for (root in roots) {
            for (bytes in MessageSynthesizer.covering(root)) {
                repeat(400) {
                    val corrupt = bytes.copyOf(random.nextInt(bytes.size + 1))
                    if (corrupt.isNotEmpty()) repeat(random.nextInt(4)) {
                        corrupt[random.nextInt(corrupt.size)] = random.nextInt().toByte()
                    }
                    decoder.tree.clear()
                    try {
                        decode(root, corrupt)
                    } catch (_: MalformedKlibException) {
                        assertEquals(0, decoder.tree.size)
                        failures++
                    }
                }
            }
        }
        assertTrue(failures > 10_000, "$failures")
    }

    private fun decode(message: Message, bytes: ByteArray): Int =
        decoder.decode(message, WireWriter.segment(bytes), 0, bytes.size, 100)

    private fun rules(schema: Schema): List<Int> = (1..<Long.SIZE_BITS).map(schema::rule).flatMap {
        when (Rule.action(it)) {
            Action.UNKNOWN, Action.LOCAL_COORDINATES, Action.GLOBAL_COORDINATES -> emptyList()
            Action.MERGE -> rules(Schemas[Rule.target(it)])
            else -> listOf(it)
        }
    }

    private fun width(rule: Int): Int = when (Rule.action(rule)) {
        Action.CHILDREN, Action.OPTIONAL_CHILDREN -> 2
        Action.HASH, Action.FIXED_HASH, Action.CONST -> 3
        else -> 1
    }
}
