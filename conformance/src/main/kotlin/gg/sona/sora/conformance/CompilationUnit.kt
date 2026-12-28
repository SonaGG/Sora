package gg.sona.sora.conformance

data class CompilationUnit(val name: String, val fragments: List<TestModule>, val dependencies: List<String>, val friends: List<String>)
