package gg.sona.sora.conformance

data class KlibUnit(val name: String, val fragments: List<KlibFragment>, val dependencies: List<Int>, val friends: List<Int>)
