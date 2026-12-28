package gg.sona.sora.lower

class UnresolvedSymbolException(name: String) : RuntimeException("$name was not found in any library")
