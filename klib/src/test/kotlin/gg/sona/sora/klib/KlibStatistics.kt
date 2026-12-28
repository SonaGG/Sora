package gg.sona.sora.klib

import java.util.EnumSet

internal class KlibStatistics {
    val kinds = LongArray(NodeKind.entries.size)
    val constants = LongArray(ConstKind.entries.size)
    val versions = HashMap<AbiVersion, Int>()
    var klibs = 0
    var klibsWithIr = 0
    var files = 0
    var declarations = 0L
    var nestedDeclarations = 0L
    var bodies = 0L
    var unreferencedBodies = 0L
    var types = 0L
    var signatures = 0L
    var strings = 0L
    var indexed = 0L
    var duplicates = 0L
    var bytes = 0L
    var misplaced = 0L
    var klibsWithInlinableFunctions = 0

    fun missingKinds(): Set<NodeKind> =
        NodeKind.entries.filterTo(EnumSet.noneOf(NodeKind::class.java)) { kinds[it.ordinal] == 0L }

    fun print(title: String) {
        println(
            "$title: $klibs klibs, $klibsWithIr with IR, $klibsWithInlinableFunctions with inlinable functions, " +
                "ABI ${versions.toSortedMap()}, $files files, ${bytes / 1_000_000} MB",
        )
        println("  $declarations top-level and $nestedDeclarations nested declarations, $bodies bodies, $unreferencedBodies unreferenced")
        println("  ${kinds.sum()} nodes, $types types, $signatures signatures, $strings strings, $indexed indexed, $duplicates duplicates")
        println("  $misplaced nodes end before they start")
        println("  kinds never seen: ${missingKinds()}")
        println("  constants never seen: ${ConstKind.entries.filter { constants[it.ordinal] == 0L }}")
    }
}
